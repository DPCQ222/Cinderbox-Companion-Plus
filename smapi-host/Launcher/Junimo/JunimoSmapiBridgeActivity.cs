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

        // Launch game: refresh package info in case user just installed/updated Stardew Valley
        GameApkTool.RefreshPackageInfo();
        JunimoApplication.PushHostStateToKotlin(this);

        if (!GameApkTool.IsInstalled)
        {
            ToastNotifyTool.Notify("未检测到正版《星露谷物语》，请先安装游戏本体");
            Finish();
            return;
        }

        if (!GameApkTool.IsGameVersionSupport)
        {
            ToastNotifyTool.Notify(
                $"当前游戏版本 {GameApkTool.CurrentGameVersion} 过低，需 {GameApkTool.SupportMinimumGameVersion} 或更高版本"
            );
            Finish();
            return;
        }

        if (!SMAPIInstaller.IsInstalled || !SMAPIInstaller.IsSupportedVersion)
        {
            ToastNotifyTool.Notify("请先在「SMAPI 引擎中心」一键安装 SMAPI 核心");
            Finish();
            return;
        }

        Launcher.UI.LauncherActivity.LaunchGameActivity(this);
    }

    void OpenSmapiManager()
    {
        var intent = new Intent(this, typeof(Launcher.UI.LauncherActivity));
        intent.AddFlags(ActivityFlags.NewTask);
        StartActivity(intent);
        Finish();
    }
}
