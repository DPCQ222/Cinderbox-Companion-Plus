#nullable enable
using System;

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
    GameProcessState State,
    long StateEnteredAtMs,
    int? GamePid,
    string? LastError
);

/// <summary>
/// Thread-safe finite state machine for the isolated :game process lifecycle.
/// Prevents duplicate launches, detects startup timeouts, and models crash recovery cleanly.
/// </summary>
public sealed class GameLifecycleStateMachine
{
    private readonly object _gate = new();
    private readonly Func<long> _clockMs;
    private readonly long _startupTimeoutMs;
    private GameProcessState _state = GameProcessState.Stopped;
    private long _stateEnteredAtMs;
    private int? _gamePid;
    private string? _lastError;

    public GameLifecycleStateMachine(Func<long>? clockMs = null, long startupTimeoutMs = 30_000L)
    {
        _clockMs = clockMs ?? (() => DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());
        _startupTimeoutMs = startupTimeoutMs;
        _stateEnteredAtMs = _clockMs();
    }

    public GameLifecycleSnapshot Snapshot
    {
        get
        {
            lock (_gate)
            {
                return new GameLifecycleSnapshot(_state, _stateEnteredAtMs, _gamePid, _lastError);
            }
        }
    }

    public bool TryBeginLaunch(out string? rejectionReason)
    {
        lock (_gate)
        {
            CheckStartupTimeoutLocked();
            if (_state is GameProcessState.Preparing or GameProcessState.Starting or GameProcessState.Running)
            {
                rejectionReason = $"游戏当前处于 {_state} 状态，已拦截重复启动。";
                return false;
            }
            if (_state == GameProcessState.Stopping)
            {
                rejectionReason = "游戏正在退出清理中，请稍候再启动。";
                return false;
            }

            TransitionLocked(GameProcessState.Preparing, pid: null, error: null);
            rejectionReason = null;
            return true;
        }
    }

    public void MarkStarting(int? pid = null)
    {
        lock (_gate)
        {
            TransitionLocked(GameProcessState.Starting, pid: pid ?? _gamePid, error: null);
        }
    }

    public void MarkRunning(int? pid = null)
    {
        lock (_gate)
        {
            TransitionLocked(GameProcessState.Running, pid: pid ?? _gamePid, error: null);
        }
    }

    public void MarkStopping()
    {
        lock (_gate)
        {
            TransitionLocked(GameProcessState.Stopping, pid: _gamePid, error: null);
        }
    }

    public void MarkStopped()
    {
        lock (_gate)
        {
            TransitionLocked(GameProcessState.Stopped, pid: null, error: null);
        }
    }

    public void MarkCrashed(string reason)
    {
        lock (_gate)
        {
            TransitionLocked(GameProcessState.Crashed, pid: null, error: reason);
        }
    }

    public void MarkRecovering(string? reason = null)
    {
        lock (_gate)
        {
            TransitionLocked(GameProcessState.Recovering, pid: null, error: reason);
        }
    }

    public bool EvaluateTimeout()
    {
        lock (_gate)
        {
            return CheckStartupTimeoutLocked();
        }
    }

    private bool CheckStartupTimeoutLocked()
    {
        if (_state is GameProcessState.Preparing or GameProcessState.Starting)
        {
            long elapsed = _clockMs() - _stateEnteredAtMs;
            if (elapsed >= _startupTimeoutMs)
            {
                TransitionLocked(
                    GameProcessState.Crashed,
                    pid: null,
                    error: $"游戏启动超时（超过 {_startupTimeoutMs / 1000} 秒未就绪）"
                );
                return true;
            }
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
}
