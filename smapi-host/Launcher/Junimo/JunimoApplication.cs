using Android.App;
using Android.Content;
using Android.OS;
using Android.Runtime;
using Launcher.Game;
using Launcher.Tool;
using Launcher.UI;
using System;
using System.Threading.Tasks;

namespace Launcher.Junimo;

/// <summary>
/// Unified Application entry point for Junimo Box (祝尼魔工坊) v3.0.0.
/// Initializes the Kotlin Compose companion bootstrap (`SdvSyncBootstrap`)
/// and registers this embedded .NET 9 SMAPI host with `JunimoHostBridge`.
/// </summary>
[Application(
    Label = "@string/app_name",
    Icon = "@mipmap/ic_launcher",
    RoundIcon = "@mipmap/ic_launcher_round",
    AllowBackup = true,
    LargeHeap = true,
    SupportsRtl = true,
    NetworkSecurityConfig = "@xml/network_security_config",
    Theme = "@style/Theme.SDVSync"
)]
public sealed class JunimoApplication : Application
{
    public JunimoApplication(IntPtr handle, JniHandleOwnership ownership)
        : base(handle, ownership)
    {
    }

    private JunimoHostCommandReceiver _commandReceiver;

    public static bool IsGameProcess()
    {
        try
        {
            string? procName = Build.VERSION.SdkInt >= BuildVersionCodes.P
                ? Application.ProcessName
                : null;
            return !string.IsNullOrEmpty(procName) && procName.EndsWith(":game", StringComparison.Ordinal);
        }
        catch
        {
            return false;
        }
    }

    public override void OnCreate()
    {
        base.OnCreate();
        if (IsGameProcess())
        {
            // Isolated :game process: skip heavy Kotlin/Koin UI bootstrap and preload MonoGame
            // before Android instantiates SMAPIActivity (: AndroidGameActivity).
            try
            {
                GameAssemblyManager.LoadAssembly(GameAssemblyManager.MonoGameDLLFileName);
                Console.WriteLine("JunimoApplication (:game): MonoGame.Framework preloaded.");
            }
            catch (Exception ex)
            {
                Console.WriteLine("JunimoApplication (:game) preload note: " + ex.Message);
            }
            return;
        }

        try
        {
            InitKotlinBootstrap();
            RegisterHostCommandReceiver();
            Launcher.Engine.EngineManager.Shared.EnsureAutoMonitorStarted(
                this,
                snapshot => PushGameLifecycleToKotlin(
                    snapshot.State.ToString(),
                    snapshot.GamePid ?? -1,
                    snapshot.LastError ?? ""
                )
            );
            PushHostStateToKotlin(this);
        }
        catch (Exception ex)
        {
            Console.WriteLine("JunimoApplication.OnCreate bridge init error: " + ex);
        }
    }

    void RegisterHostCommandReceiver()
    {
        _commandReceiver = new JunimoHostCommandReceiver();
        var filter = new IntentFilter();
        filter.AddAction(JunimoSmapiBridgeActivity.ActionRefreshHostState);
        filter.AddAction(JunimoSmapiBridgeActivity.ActionInstallSmapiZip);
        filter.AddAction(JunimoSmapiBridgeActivity.ActionUninstallSmapi);
        filter.AddAction(Launcher.Engine.EngineManager.ActionGameLifecycleEvent);
        if (Build.VERSION.SdkInt >= BuildVersionCodes.Tiramisu)
        {
            RegisterReceiver(_commandReceiver, filter, ReceiverFlags.NotExported);
        }
        else
        {
            RegisterReceiver(_commandReceiver, filter);
        }
    }

    sealed class JunimoHostCommandReceiver : BroadcastReceiver
    {
        public override void OnReceive(Context context, Intent intent)
        {
            string action = intent?.Action ?? "";
            if (action == Launcher.Engine.EngineManager.ActionGameLifecycleEvent)
            {
                string sessionId = intent?.GetStringExtra(Launcher.Engine.EngineManager.ExtraLifecycleSessionId) ?? "";
                string stateRaw = intent?.GetStringExtra(Launcher.Engine.EngineManager.ExtraLifecycleState) ?? "Stopped";
                int pid = intent?.GetIntExtra(Launcher.Engine.EngineManager.ExtraLifecyclePid, -1) ?? -1;
                string err = intent?.GetStringExtra(Launcher.Engine.EngineManager.ExtraLifecycleError) ?? "";
                var res = Launcher.Engine.EngineManager.Shared.ApplyRemoteLifecycleEvent(sessionId, stateRaw, pid, err);
                if (res.Accepted)
                {
                    PushGameLifecycleToKotlin(res.Snapshot.State.ToString(), res.Snapshot.GamePid ?? -1, res.Snapshot.LastError ?? "");
                }
                return;
            }
            if (action == JunimoSmapiBridgeActivity.ActionRefreshHostState)
            {
                GameApkTool.RefreshPackageInfo();
                PushHostStateToKotlin(context);
                return;
            }

            if (action == JunimoSmapiBridgeActivity.ActionUninstallSmapi)
            {
                Task.Run(() =>
                {
                    try
                    {
                        SMAPIInstaller.UninstallSMAPI();
                        GameApkTool.RefreshPackageInfo();
                        PushHostStateToKotlin(context);
                        NotifyEngineOperationResult(true, "SMAPI 核心已卸载");
                    }
                    catch (Exception ex)
                    {
                        NotifyEngineOperationResult(false, "卸载失败：" + ex.Message);
                    }
                });
                return;
            }

            if (action == JunimoSmapiBridgeActivity.ActionInstallSmapiZip)
            {
                string zipPath = intent?.GetStringExtra(JunimoSmapiBridgeActivity.ExtraZipPath) ?? "";
                Task.Run(() =>
                {
                    try
                    {
                        if (SMAPIInstaller.TryInstallFromZipPath(zipPath, out string error))
                        {
                            GameApkTool.RefreshPackageInfo();
                            PushHostStateToKotlin(context);
                            NotifyEngineOperationResult(
                                true,
                                "SMAPI " + SMAPIInstaller.GetCurrentVersionDisplay() + " 安装成功！"
                            );
                        }
                        else
                        {
                            NotifyEngineOperationResult(false, error ?? "SMAPI 安装包校验失败");
                        }
                    }
                    catch (Exception ex)
                    {
                        NotifyEngineOperationResult(false, "安装异常：" + ex.Message);
                    }
                });
            }
        }
    }

    void InitKotlinBootstrap()
    {
        // Note: In .NET for Android, JNIEnv.FindClass returns a cached global reference; never call DeleteLocalRef on it.
        IntPtr cls = JNIEnv.FindClass("com/sdvsync/SdvSyncBootstrap");
        if (cls == IntPtr.Zero)
        {
            Console.WriteLine("JunimoApplication: com.sdvsync.SdvSyncBootstrap not found");
            return;
        }
        IntPtr method = JNIEnv.GetStaticMethodID(cls, "init", "(Landroid/app/Application;)V");
        if (method != IntPtr.Zero)
        {
            JNIEnv.CallStaticVoidMethod(cls, method, new JValue(this));
        }
    }

    public static void PushHostStateToKotlin(Android.Content.Context context)
    {
        IntPtr cls = JNIEnv.FindClass("com/sdvsync/runtime/JunimoHostBridge");
        if (cls == IntPtr.Zero)
        {
            Console.WriteLine("JunimoApplication: com.sdvsync.runtime.JunimoHostBridge not found");
            return;
        }

        bool smapiInstalled = false;
        bool smapiSupported = false;
        string smapiVer = "";
        bool gameInstalled = false;
        bool gameSupported = false;
        string gameVer = "";
        string gameStore = "";
        string externalDir = "";
        try { smapiInstalled = SMAPIInstaller.IsInstalled; } catch { }
        try { smapiSupported = SMAPIInstaller.IsSupportedVersion; } catch { }
        try { smapiVer = SMAPIInstaller.GetCurrentVersionDisplay() ?? ""; } catch { }
        try { gameInstalled = GameApkTool.IsInstalled; } catch { }
        try { gameSupported = GameApkTool.IsGameVersionSupport; } catch { }
        try { gameVer = GameApkTool.CurrentGameVersion?.ToString() ?? ""; } catch { }
        try { gameStore = GameApkTool.GameInstalledFromStoreName ?? ""; } catch { }
        try { externalDir = context.GetExternalFilesDir(null)?.AbsolutePath ?? ""; } catch { }

        IntPtr jSmapi = IntPtr.Zero;
        IntPtr jGame = IntPtr.Zero;
        IntPtr jStore = IntPtr.Zero;
        IntPtr jDir = IntPtr.Zero;
        try
        {
            IntPtr richMethod = JNIEnv.GetStaticMethodID(
                cls,
                "configureEmbeddedHostDetailed",
                "(ZZZLjava/lang/String;ZZLjava/lang/String;Ljava/lang/String;Ljava/lang/String;)V"
            );
            if (richMethod != IntPtr.Zero)
            {
                jSmapi = JNIEnv.NewString(smapiVer);
                jGame = JNIEnv.NewString(gameVer);
                jStore = JNIEnv.NewString(gameStore);
                jDir = JNIEnv.NewString(externalDir);
                JNIEnv.CallStaticVoidMethod(
                    cls,
                    richMethod,
                    new JValue(true),
                    new JValue(smapiInstalled),
                    new JValue(smapiSupported),
                    new JValue(jSmapi),
                    new JValue(gameInstalled),
                    new JValue(gameSupported),
                    new JValue(jGame),
                    new JValue(jStore),
                    new JValue(jDir)
                );
            }
        }
        finally
        {
            if (jSmapi != IntPtr.Zero) JNIEnv.DeleteLocalRef(jSmapi);
            if (jGame != IntPtr.Zero) JNIEnv.DeleteLocalRef(jGame);
            if (jStore != IntPtr.Zero) JNIEnv.DeleteLocalRef(jStore);
            if (jDir != IntPtr.Zero) JNIEnv.DeleteLocalRef(jDir);
        }
    }

    public static void NotifyEngineOperationResult(bool success, string message)
    {
        IntPtr cls = JNIEnv.FindClass("com/sdvsync/runtime/JunimoHostBridge");
        if (cls == IntPtr.Zero) return;
        IntPtr jMsg = IntPtr.Zero;
        try
        {
            IntPtr method = JNIEnv.GetStaticMethodID(
                cls,
                "notifyEngineOperationResult",
                "(ZLjava/lang/String;)V"
            );
            if (method != IntPtr.Zero)
            {
                jMsg = JNIEnv.NewString(message ?? "");
                JNIEnv.CallStaticVoidMethod(cls, method, new JValue(success), new JValue(jMsg));
            }
        }
        finally
        {
            if (jMsg != IntPtr.Zero) JNIEnv.DeleteLocalRef(jMsg);
        }
    }

    public static void PushGameLifecycleToKotlin(string stateName, int pid, string error)
    {
        IntPtr cls = JNIEnv.FindClass("com/sdvsync/runtime/JunimoHostBridge");
        if (cls == IntPtr.Zero) return;
        IntPtr jState = IntPtr.Zero;
        IntPtr jErr = IntPtr.Zero;
        try
        {
            IntPtr method = JNIEnv.GetStaticMethodID(
                cls,
                "updateGameLifecycleState",
                "(Ljava/lang/String;ILjava/lang/String;)V"
            );
            if (method != IntPtr.Zero)
            {
                jState = JNIEnv.NewString(stateName ?? "Stopped");
                jErr = JNIEnv.NewString(error ?? "");
                JNIEnv.CallStaticVoidMethod(
                    cls,
                    method,
                    new JValue(jState),
                    new JValue(pid),
                    new JValue(jErr)
                );
            }
        }
        finally
        {
            if (jState != IntPtr.Zero) JNIEnv.DeleteLocalRef(jState);
            if (jErr != IntPtr.Zero) JNIEnv.DeleteLocalRef(jErr);
        }
    }
}
