#nullable enable
using System;
using System.Threading;

namespace Launcher.Engine;

public enum GameProcessState
{
    Stopped,
    Preparing,
    Starting,
    Running,
    Stopping,
    Crashed,
    Recovering
}

public sealed record GameLifecycleSnapshot(
    string? SessionId,
    GameProcessState State,
    long StateEnteredAtMs,
    int? GamePid,
    string? LastError
);

public sealed record LifecycleTransitionResult(
    bool Accepted,
    string Reason,
    GameLifecycleSnapshot Snapshot
);

/// <summary>
/// Thread-safe finite state machine for the isolated :game process lifecycle.
/// Enforces per-launch SessionId &amp; PID isolation, strict legal state transitions,
/// startup and recovery timeouts, and unexpected-exit detection.
/// </summary>
public sealed class GameLifecycleStateMachine
{
    private readonly object _gate = new();
    private readonly Func<long> _clockMs;
    private readonly long _startupTimeoutMs;
    private readonly long _recoveryTimeoutMs;
    private string? _sessionId;
    private GameProcessState _state = GameProcessState.Stopped;
    private long _stateEnteredAtMs;
    private int? _gamePid;
    private string? _lastError;

    public event Action<GameLifecycleSnapshot>? StateChanged;

    public GameLifecycleStateMachine(
        Func<long>? clockMs = null,
        long startupTimeoutMs = 35_000L,
        long recoveryTimeoutMs = 15_000L)
    {
        _clockMs = clockMs ?? (() => DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());
        _startupTimeoutMs = startupTimeoutMs;
        _recoveryTimeoutMs = recoveryTimeoutMs;
        _stateEnteredAtMs = _clockMs();
    }

    public GameLifecycleSnapshot Snapshot
    {
        get
        {
            lock (_gate)
            {
                return BuildSnapshotLocked();
            }
        }
    }

    public static bool IsValidTransition(GameProcessState from, GameProcessState to)
    {
        if (from == to) return false;
        return from switch
        {
            GameProcessState.Stopped => to == GameProcessState.Preparing,
            GameProcessState.Preparing => to is GameProcessState.Starting or GameProcessState.Crashed or GameProcessState.Stopped,
            GameProcessState.Starting => to is GameProcessState.Running or GameProcessState.Stopping or GameProcessState.Crashed or GameProcessState.Stopped,
            GameProcessState.Running => to is GameProcessState.Stopping or GameProcessState.Crashed or GameProcessState.Stopped,
            GameProcessState.Stopping => to is GameProcessState.Stopped or GameProcessState.Crashed,
            GameProcessState.Crashed => to is GameProcessState.Recovering or GameProcessState.Preparing or GameProcessState.Stopped,
            GameProcessState.Recovering => to is GameProcessState.Starting or GameProcessState.Stopped or GameProcessState.Preparing or GameProcessState.Crashed,
            _ => false
        };
    }

    public bool TryBeginLaunch(out string? rejectionReason) =>
        TryBeginLaunch(out _, out rejectionReason);

    public bool TryBeginLaunch(out string? sessionId, out string? rejectionReason)
    {
        GameLifecycleSnapshot? notify = null;
        lock (_gate)
        {
            EvaluateTimeoutsLocked(out notify);
            if (_state is GameProcessState.Preparing or GameProcessState.Starting or GameProcessState.Running)
            {
                sessionId = null;
                rejectionReason = $"游戏当前处于 {_state} 状态，已拦截重复启动。";
                return false;
            }
            if (_state == GameProcessState.Stopping)
            {
                sessionId = null;
                rejectionReason = "游戏正在退出清理中，请稍候再启动。";
                return false;
            }
            if (!IsValidTransition(_state, GameProcessState.Preparing))
            {
                sessionId = null;
                rejectionReason = $"当前状态 {_state} 不允许启动新会话。";
                return false;
            }

            _sessionId = Guid.NewGuid().ToString("N")[..12];
            TransitionLocked(GameProcessState.Preparing, pid: null, error: null);
            sessionId = _sessionId;
            rejectionReason = null;
            notify = BuildSnapshotLocked();
        }
        if (notify is not null) StateChanged?.Invoke(notify);
        return true;
    }

    public LifecycleTransitionResult ApplySessionEvent(
        string? eventSessionId,
        GameProcessState nextState,
        int? pid = null,
        string? error = null)
    {
        GameLifecycleSnapshot? notify = null;
        LifecycleTransitionResult result;
        lock (_gate)
        {
            // Strict session isolation: when a session exists or is active, missing/empty/mismatched SessionId is ALWAYS rejected
            if (string.IsNullOrWhiteSpace(eventSessionId))
            {
                return new LifecycleTransitionResult(
                    Accepted: false,
                    Reason: "Rejected lifecycle event with missing or empty SessionId",
                    Snapshot: BuildSnapshotLocked()
                );
            }

            if (string.IsNullOrEmpty(_sessionId) || _state == GameProcessState.Stopped)
            {
                return new LifecycleTransitionResult(
                    Accepted: false,
                    Reason: $"Rejected event for ended/inactive session '{eventSessionId}'",
                    Snapshot: BuildSnapshotLocked()
                );
            }

            if (!string.Equals(_sessionId, eventSessionId, StringComparison.Ordinal))
            {
                return new LifecycleTransitionResult(
                    Accepted: false,
                    Reason: $"Ignored stale event from session '{eventSessionId}' (active='{_sessionId}')",
                    Snapshot: BuildSnapshotLocked()
                );
            }

            // Strict PID isolation: once active session has bound a PID, events from a different PID are rejected
            if (_gamePid is int activePid && activePid > 0 && pid is int eventPid && eventPid > 0 && eventPid != activePid)
            {
                return new LifecycleTransitionResult(
                    Accepted: false,
                    Reason: $"Rejected lifecycle event with mismatched PID {eventPid} (active PID={activePid})",
                    Snapshot: BuildSnapshotLocked()
                );
            }

            // Duplicate stop/stopped idempotency without corrupting state
            if (_state == nextState && nextState is GameProcessState.Stopping or GameProcessState.Stopped)
            {
                return new LifecycleTransitionResult(
                    Accepted: false,
                    Reason: $"Duplicate {nextState} ignored",
                    Snapshot: BuildSnapshotLocked()
                );
            }

            if (!IsValidTransition(_state, nextState))
            {
                return new LifecycleTransitionResult(
                    Accepted: false,
                    Reason: $"Illegal lifecycle transition: {_state} -> {nextState}",
                    Snapshot: BuildSnapshotLocked()
                );
            }

            int? effectivePid = nextState is GameProcessState.Stopped or GameProcessState.Crashed or GameProcessState.Recovering
                ? null
                : (pid ?? _gamePid);

            TransitionLocked(nextState, effectivePid, error);
            notify = BuildSnapshotLocked();
            result = new LifecycleTransitionResult(true, $"Transitioned to {nextState}", notify);
        }
        if (notify is not null) StateChanged?.Invoke(notify);
        return result;
    }

    public bool MarkStarting(int? pid = null) =>
        ApplySessionEvent(_sessionId, GameProcessState.Starting, pid).Accepted;

    public bool MarkRunning(int? pid = null) =>
        ApplySessionEvent(_sessionId, GameProcessState.Running, pid).Accepted;

    public bool MarkStopping() =>
        ApplySessionEvent(_sessionId, GameProcessState.Stopping).Accepted;

    public bool MarkStopped() =>
        ApplySessionEvent(_sessionId, GameProcessState.Stopped).Accepted;

    public bool MarkCrashed(string reason) =>
        ApplySessionEvent(_sessionId, GameProcessState.Crashed, error: reason).Accepted;

    public bool MarkRecovering(string? reason = null) =>
        ApplySessionEvent(_sessionId, GameProcessState.Recovering, error: reason).Accepted;

    public bool EvaluateTimeout()
    {
        GameLifecycleSnapshot? notify;
        bool timedOut;
        lock (_gate)
        {
            timedOut = EvaluateTimeoutsLocked(out notify);
        }
        if (notify is not null) StateChanged?.Invoke(notify);
        return timedOut;
    }

    /// <summary>
    /// Probe whether the tracked :game PID is still alive; if it died unexpectedly
    /// while Starting/Running, transition immediately to Crashed.
    /// </summary>
    public bool CheckProcessHealth(Func<int, bool> isPidAlive)
    {
        GameLifecycleSnapshot? notify = null;
        bool detectedCrash = false;
        lock (_gate)
        {
            if (_state is GameProcessState.Starting or GameProcessState.Running && _gamePid is int pid && pid > 0)
            {
                if (!isPidAlive(pid))
                {
                    TransitionLocked(
                        GameProcessState.Crashed,
                        pid: null,
                        error: $"游戏进程 (PID={pid}) 意外退出"
                    );
                    notify = BuildSnapshotLocked();
                    detectedCrash = true;
                }
            }
        }
        if (notify is not null) StateChanged?.Invoke(notify);
        return detectedCrash;
    }

    private bool EvaluateTimeoutsLocked(out GameLifecycleSnapshot? notify)
    {
        notify = null;
        long elapsed = _clockMs() - _stateEnteredAtMs;
        if (_state is GameProcessState.Preparing or GameProcessState.Starting && elapsed >= _startupTimeoutMs)
        {
            TransitionLocked(
                GameProcessState.Crashed,
                pid: null,
                error: $"游戏启动超时（超过 {_startupTimeoutMs / 1000} 秒未就绪）"
            );
            notify = BuildSnapshotLocked();
            return true;
        }
        if (_state == GameProcessState.Recovering && elapsed >= _recoveryTimeoutMs)
        {
            TransitionLocked(
                GameProcessState.Crashed,
                pid: null,
                error: $"游戏恢复超时（超过 {_recoveryTimeoutMs / 1000} 秒）"
            );
            notify = BuildSnapshotLocked();
            return true;
        }
        return false;
    }

    private void TransitionLocked(GameProcessState next, int? pid, string? error)
    {
        _state = next;
        _stateEnteredAtMs = _clockMs();
        _gamePid = pid;
        _lastError = error;
    }

    private GameLifecycleSnapshot BuildSnapshotLocked() =>
        new(_sessionId, _state, _stateEnteredAtMs, _gamePid, _lastError);
}

/// <summary>
/// Automatic periodic lifecycle monitor that checks startup/recovery timeouts
/// and unexpected :game process termination without relying on manual polling.
/// </summary>
public sealed class GameLifecycleMonitor : IDisposable
{
    private readonly GameLifecycleStateMachine _fsm;
    private readonly Func<int, bool>? _isPidAlive;
    private readonly Timer _timer;
    private int _disposed;

    public GameLifecycleMonitor(
        GameLifecycleStateMachine fsm,
        Func<int, bool>? isPidAlive = null,
        int pollIntervalMs = 2000)
    {
        _fsm = fsm;
        _isPidAlive = isPidAlive;
        _timer = new Timer(OnTick, null, pollIntervalMs, pollIntervalMs);
    }

    private void OnTick(object? state)
    {
        if (Volatile.Read(ref _disposed) != 0) return;
        try
        {
            _fsm.EvaluateTimeout();
            if (_isPidAlive is not null)
            {
                _fsm.CheckProcessHealth(_isPidAlive);
            }
        }
        catch
        {
            // Monitor ticks must never crash the host process
        }
    }

    public void Dispose()
    {
        if (Interlocked.Exchange(ref _disposed, 1) == 0)
        {
            _timer.Dispose();
        }
    }
}
