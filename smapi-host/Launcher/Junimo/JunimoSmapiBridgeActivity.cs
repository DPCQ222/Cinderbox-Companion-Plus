using Android.App;
using Android.Content;
using Android.Content.PM;
using Android.OS;
using AndroidX.AppCompat.App;
using Launcher.Game;
using Launcher.Tool;
using Launcher.UI;
using System;
using System.Threading.Tasks;
using Xamarin.Essentials;

namespace Launcher.Junimo;

/// <summary>
/// Internal bridge activity invoked by Kotlin `JunimoHostBridge` intents to:
/// 1) Launch Stardew Valley via the embedded SMAPI runtime (`SMAPIActivity`),
/// 2) Open the raw SMAPI Core Manager (`LauncherActivity`, Expert Mode fallback),
/// 3) Install / Uninstall SMAPI zip or refresh host package state seamlessly for the native Compose UI.
/// </summary>
[Activity(
    Exported = false,
    Theme = "@style/Theme.SMAPILauncher",
    LaunchMode = LaunchMode.SingleTask,
    ScreenOrientation = ScreenOrientation.FullSensor
)]
[IntentFilter(
    new[]
    {
        "com.sdvsync.plus.ACTION_LAUNCH_SMAPI_GAME",
        "com.sdvsync.plus.ACTION_OPEN_SMAPI_MANAGER",
        "com.sdvsync.plus.ACTION_INSTALL_SMAPI_ZIP",
        "com.sdvsync.plus.ACTION_UNINSTALL_SMAPI",
        "com.sdvsync.plus.ACTION_REFRESH_HOST_STATE"
    },
    Categories = new[] { Intent.CategoryDefault }
)]
public sealed class JunimoSmapiBridgeActivity : AppCompatActivity
{
    public const string ActionLaunchGame = "com.sdvsync.plus.ACTION_LAUNCH_SMAPI_GAME";
    public const string ActionOpenManager = "com.sdvsync.plus.ACTION_OPEN_SMAPI_MANAGER";
    public const string ActionInstallSmapiZip = "com.sdvsync.plus.ACTION_INSTALL_SMAPI_ZIP";
    public const string ActionUninstallSmapi = "com.sdvsync.plus.ACTION_UNINSTALL_SMAPI";
    public const string ActionRefreshHostState = "com.sdvsync.plus.ACTION_REFRESH_HOST_STATE";
    public const string ExtraZipPath = "extra_zip_path";

    protected override void OnCreate(Bundle? savedInstanceState)
    {
        base.OnCreate(savedInstanceState);

        string action = Intent?.Action ?? ActionLaunchGame;

        // Lightweight non-game actions can run cleanly and finish immediately
        if (action == ActionRefreshHostState)
        {
            GameApkTool.RefreshPackageInfo();
            JunimoApplication.PushHostStateToKotlin(this);
            Finish();
            return;
        }

        if (action == ActionUninstallSmapi)
        {
            try
            {
                SMAPIInstaller.UninstallSMAPI();
                GameApkTool.RefreshPackageInfo();
                JunimoApplication.PushHostStateToKotlin(this);
                JunimoApplication.NotifyEngineOperationResult(true, "SMAPI 核心已卸载");
            }
            catch (Exception ex)
            {
                JunimoApplication.NotifyEngineOperationResult(false, "卸载失败：" + ex.Message);
            }
            Finish();
            return;
        }

        if (action == ActionInstallSmapiZip)
        {
            string zipPath = Intent?.GetStringExtra(ExtraZipPath) ?? "";
            Task.Run(() =>
            {
                try
                {
                    if (SMAPIInstaller.TryInstallFromZipPath(zipPath, out string error))
                    {
                        GameApkTool.RefreshPackageInfo();
                        JunimoApplication.PushHostStateToKotlin(this);
                        JunimoApplication.NotifyEngineOperationResult(
                            true,
                            "SMAPI " + SMAPIInstaller.GetCurrentVersionDisplay() + " 安装成功！"
                        );
                    }
                    else
                    {
                        JunimoApplication.NotifyEngineOperationResult(false, error ?? "SMAPI 安装包校验失败");
                    }
                }
                catch (Exception ex)
                {
                    JunimoApplication.NotifyEngineOperationResult(false, "安装异常：" + ex.Message);
                }
                finally
                {
                    RunOnUiThread(Finish);
                }
            });
            return;
        }

        Platform.Init(this, savedInstanceState);
        ActivityTool.Init(this);

        if (action == ActionOpenManager)
        {
            OpenSmapiManager();
            return;
        }

        // Unified compatibility & runtime precheck via EngineManager
        var compat = Launcher.Engine.EngineManager.Shared.CheckCompatibility();
        JunimoApplication.PushHostStateToKotlin(this);
        if (!compat.IsCompatible)
        {
            ToastNotifyTool.Notify(compat.Message);
            Finish();
            return;
        }

        var rtCheck = Launcher.Engine.EngineManager.Shared.ValidateRuntime(this);
        if (!rtCheck.IsValid)
        {
            ToastNotifyTool.Notify(rtCheck.Summary);
            Finish();
            return;
        }

        if (!Launcher.Engine.EngineManager.Shared.Lifecycle.TryBeginLaunch(out string? sessionId, out string? rejectReason))
        {
            ToastNotifyTool.Notify(rejectReason ?? "游戏正在启动中，请稍候");
            Finish();
            return;
        }

        Launcher.UI.LauncherActivity.LaunchGameActivity(this, sessionId);
    }

    void OpenSmapiManager()
    {
        var intent = new Intent(this, typeof(Launcher.UI.LauncherActivity));
        intent.AddFlags(ActivityFlags.NewTask);
        StartActivity(intent);
        Finish();
    }
}
