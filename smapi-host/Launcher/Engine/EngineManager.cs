#nullable enable
using Android.App;
using Android.Content;
using Launcher.Tool;
using Launcher.UI;
using System;
using System.IO;
using System.Linq;

namespace Launcher.Engine;

/// <summary>
/// Unified Android SMAPI Engine Manager facade.
/// Coordinates compatibility checks, runtime validation, per-session :game lifecycle
/// with automatic timeout and process-liveness monitoring.
/// </summary>
public sealed class EngineManager
{
    public const string ActionGameLifecycleEvent = "com.sdvsync.plus.ACTION_GAME_LIFECYCLE_EVENT";
    public const string ExtraLifecycleSessionId = "extra_lifecycle_session_id";
    public const string ExtraLifecycleState = "extra_lifecycle_state";
    public const string ExtraLifecyclePid = "extra_lifecycle_pid";
    public const string ExtraLifecycleError = "extra_lifecycle_error";

    public static EngineManager Shared { get; } = new();

    public GameCompatibilityChecker CompatibilityChecker { get; } = new();
    public RuntimeValidator RuntimeValidator { get; } = new();
    public GameLifecycleStateMachine Lifecycle { get; } = new(startupTimeoutMs: 35_000L, recoveryTimeoutMs: 15_000L);

    private GameLifecycleMonitor? _monitor;
    private readonly object _monitorLock = new();

    public void EnsureAutoMonitorStarted(Context appContext, Action<GameLifecycleSnapshot>? onStateChanged = null)
    {
        lock (_monitorLock)
        {
            if (_monitor is not null) return;
            if (onStateChanged is not null)
            {
                Lifecycle.StateChanged += onStateChanged;
            }
            _monitor = new GameLifecycleMonitor(
                Lifecycle,
                isPidAlive: pid => IsGameProcessAlive(appContext, pid),
                pollIntervalMs: 2500
            );
        }
    }

    public void StopAutoMonitor()
    {
        lock (_monitorLock)
        {
            _monitor?.Dispose();
            _monitor = null;
        }
    }

    private static bool IsGameProcessAlive(Context context, int pid)
    {
        try
        {
            var am = context.GetSystemService(Context.ActivityService) as ActivityManager;
            var procs = am?.RunningAppProcesses;
            if (procs is null) return true; // Unable to verify -> do not falsely report crash
            return procs.Any(p => p.Pid == pid);
        }
        catch
        {
            return true;
        }
    }

    public CompatibilityReport CheckCompatibility()
    {
        GameApkTool.RefreshPackageInfo();
        string? gameVer = GameApkTool.CurrentGameVersion?.ToString();
        string? smapiVer = SMAPIInstaller.GetCurrentVersionDisplay();
        return CompatibilityChecker.Evaluate(
            gameInstalled: GameApkTool.IsInstalled,
            gameVersionRaw: gameVer,
            smapiInstalled: SMAPIInstaller.IsInstalled,
            smapiVersionRaw: smapiVer
        );
    }

    public RuntimeValidationResult ValidateRuntime(Context context)
    {
        string? nativeDir = context.ApplicationInfo?.NativeLibraryDir;
        var nativeCheck = RuntimeValidator.ValidateNativeLibrary(nativeDir);
        if (!nativeCheck.IsValid)
            return nativeCheck;

        string? smapiDir = context.GetExternalFilesDir(null)?.AbsolutePath;
        if (!string.IsNullOrWhiteSpace(smapiDir))
        {
            string internalDir = Path.Combine(smapiDir, "smapi-internal");
            if (Directory.Exists(internalDir))
            {
                return RuntimeValidator.ValidateSmapiDirectory(internalDir);
            }
        }
        return nativeCheck;
    }

    public static void BroadcastLifecycleEvent(
        Context context,
        string? sessionId,
        GameProcessState state,
        int? pid = null,
        string? error = null)
    {
        try
        {
            var intent = new Intent(ActionGameLifecycleEvent);
            intent.SetPackage(context.PackageName);
            if (!string.IsNullOrEmpty(sessionId))
            {
                intent.PutExtra(ExtraLifecycleSessionId, sessionId);
            }
            intent.PutExtra(ExtraLifecycleState, state.ToString());
            if (pid.HasValue)
            {
                intent.PutExtra(ExtraLifecyclePid, pid.Value);
            }
            if (!string.IsNullOrEmpty(error))
            {
                intent.PutExtra(ExtraLifecycleError, error);
            }
            context.SendBroadcast(intent);
        }
        catch (Exception ex)
        {
            Console.WriteLine("EngineManager.BroadcastLifecycleEvent note: " + ex.Message);
        }
    }

    public LifecycleTransitionResult ApplyRemoteLifecycleEvent(
        string? sessionId,
        string? stateRaw,
        int pid,
        string? error)
    {
        if (!Enum.TryParse<GameProcessState>(stateRaw, ignoreCase: true, out var parsed))
        {
            return new LifecycleTransitionResult(false, $"Unknown state '{stateRaw}'", Lifecycle.Snapshot);
        }

        var result = Lifecycle.ApplySessionEvent(
            eventSessionId: sessionId,
            nextState: parsed,
            pid: pid > 0 ? pid : null,
            error: string.IsNullOrWhiteSpace(error) ? null : error
        );
        if (!result.Accepted)
        {
            Console.WriteLine($"EngineManager lifecycle event rejected: {result.Reason}");
        }
        return result;
    }
}
