#nullable enable
using Android.App;
using Android.Content;
using Launcher.Tool;
using Launcher.UI;
using System;
using System.IO;

namespace Launcher.Engine;

/// <summary>
/// Unified Android SMAPI Engine Manager facade.
/// Coordinates compatibility checks, runtime validation, repair, and :game process lifecycle
/// without rewriting proven upstream GameCloner / SMAPIActivity mechanics.
/// </summary>
public sealed class EngineManager
{
    public const string ActionGameLifecycleEvent = "com.sdvsync.plus.ACTION_GAME_LIFECYCLE_EVENT";
    public const string ExtraLifecycleState = "extra_lifecycle_state";
    public const string ExtraLifecyclePid = "extra_lifecycle_pid";
    public const string ExtraLifecycleError = "extra_lifecycle_error";

    public static EngineManager Shared { get; } = new();

    public GameCompatibilityChecker CompatibilityChecker { get; } = new();
    public RuntimeValidator RuntimeValidator { get; } = new();
    public GameLifecycleStateMachine Lifecycle { get; } = new(startupTimeoutMs: 35_000L);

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
        GameProcessState state,
        int? pid = null,
        string? error = null)
    {
        try
        {
            var intent = new Intent(ActionGameLifecycleEvent);
            intent.SetPackage(context.PackageName);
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

    public void ApplyRemoteLifecycleEvent(string? stateRaw, int pid, string? error)
    {
        if (!Enum.TryParse<GameProcessState>(stateRaw, ignoreCase: true, out var parsed))
            return;

        switch (parsed)
        {
            case GameProcessState.Starting:
                Lifecycle.MarkStarting(pid > 0 ? pid : null);
                break;
            case GameProcessState.Running:
                Lifecycle.MarkRunning(pid > 0 ? pid : null);
                break;
            case GameProcessState.Stopping:
                Lifecycle.MarkStopping();
                break;
            case GameProcessState.Stopped:
                Lifecycle.MarkStopped();
                break;
            case GameProcessState.Crashed:
                Lifecycle.MarkCrashed(error ?? "游戏进程异常退出");
                break;
            case GameProcessState.Recovering:
                Lifecycle.MarkRecovering(error);
                break;
        }
    }
}
