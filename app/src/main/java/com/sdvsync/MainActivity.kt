package com.sdvsync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sdvsync.download.GitHubReleaseChecker
import com.sdvsync.logging.AppLogger
import com.sdvsync.mods.ModDownloadManager
import com.sdvsync.mods.api.NexusModSource
import com.sdvsync.ui.AppLanguageManager
import com.sdvsync.ui.components.AppUpdateDialog
import com.sdvsync.ui.components.BottomTab
import com.sdvsync.ui.components.CinderboxMigrationDialog
import com.sdvsync.ui.components.StardewBottomBar
import com.sdvsync.ui.screens.BackupListScreen
import com.sdvsync.ui.screens.DashboardScreen
import com.sdvsync.ui.screens.FarmSandboxScreen
import com.sdvsync.ui.screens.GameDownloadScreen
import com.sdvsync.ui.screens.HandbookScreen
import com.sdvsync.ui.screens.InstalledModDetailScreen
import com.sdvsync.ui.screens.LoginScreen
import com.sdvsync.ui.screens.ModBrowseScreen
import com.sdvsync.ui.screens.ModDetailScreen
import com.sdvsync.ui.screens.ModManagerScreen
import com.sdvsync.ui.screens.SaveViewerScreen
import com.sdvsync.ui.screens.SettingsScreen
import com.sdvsync.ui.screens.SmapiEngineScreen
import com.sdvsync.ui.screens.SmapiLogScreen
import com.sdvsync.ui.screens.SyncDetailScreen
import com.sdvsync.ui.screens.SyncLogScreen
import com.sdvsync.ui.theme.SdvSyncTheme
import com.sdvsync.ui.viewmodels.AppUpdateViewModel
import com.sdvsync.ui.viewmodels.CinderboxMigrationViewModel
import com.sdvsync.ui.viewmodels.InstalledModDetailViewModel
import com.sdvsync.ui.viewmodels.ModBrowseViewModel
import com.sdvsync.ui.viewmodels.ModDetailViewModel
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_SHORTCUT_LAUNCH_CINDERBOX = "com.sdvsync.action.LAUNCH_CINDERBOX"
        const val ACTION_SHORTCUT_OPEN_MODS = "com.sdvsync.action.OPEN_MODS"
        const val ACTION_SHORTCUT_OPEN_SMAPI_LOG = "com.sdvsync.action.OPEN_SMAPI_LOG"
    }

    private val nexusSource: NexusModSource by inject()
    private val downloadManager: ModDownloadManager by inject()

    /** URI from an incoming .sdvsync file intent, consumed by the DashboardScreen. */
    var pendingImportUri: android.net.Uri? = null
        private set

    var pendingShortcutRoute: String? = null
        private set

    fun consumePendingShortcutRoute(): String? {
        val route = pendingShortcutRoute
        pendingShortcutRoute = null
        return route
    }

    fun consumePendingImportUri(): android.net.Uri? {
        val uri = pendingImportUri
        pendingImportUri = null
        return uri
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.sdvsync.saves.assets.OfficialGameAssets.init(applicationContext)
        com.sdvsync.ui.theme.AppThemeManager.init(this)
        com.sdvsync.ui.audio.StardewSoundManager.init(this)
        com.sdvsync.ui.components.SeasonalParticlesManager.init(this)
        handleIncomingIntent(intent)
        setContent {
            val themeMode by com.sdvsync.ui.theme.AppThemeManager.themeMode.collectAsState()
            val season by com.sdvsync.ui.theme.SeasonThemeHolder.season.collectAsState()
            SdvSyncTheme(themeMode = themeMode, season = season) {
                var showLaunchSplash by remember { mutableStateOf(true) }
                androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                    com.sdvsync.ui.components.StardewValleyBackdrop()
                    val navController = rememberNavController()
                    SdvSyncNavGraph(navController)
                    com.sdvsync.ui.components.JunimoPixelSplashOverlay(
                        visible = showLaunchSplash,
                        onFinished = { showLaunchSplash = false }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            ACTION_SHORTCUT_LAUNCH_CINDERBOX -> {
                intent.action = null
                com.sdvsync.cinderbox.CinderboxLauncher.launch(this)
                return
            }

            ACTION_SHORTCUT_OPEN_MODS -> {
                intent.action = null
                pendingShortcutRoute = "mods"
                return
            }

            ACTION_SHORTCUT_OPEN_SMAPI_LOG -> {
                intent.action = null
                pendingShortcutRoute = "smapi_log"
                return
            }
        }
        val uri = intent.data
        if (uri != null && intent.action == Intent.ACTION_VIEW && uri.scheme != "nxm") {
            // Likely a .sdvsync file opened via share/file manager
            pendingImportUri = uri
            intent.data = null
            return
        }
        handleNxmIntent(intent)
    }

    private fun handleNxmIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "nxm") return

        val parsed = parseNxmUrl(uri)
        if (parsed == null) {
            Toast.makeText(this, getString(R.string.nxm_invalid_link), Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(this, getString(R.string.nxm_starting_download), Toast.LENGTH_SHORT).show()

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val url = nexusSource.getDownloadUrl(
                    parsed.modId,
                    parsed.fileId,
                    parsed.key,
                    parsed.expires
                )
                val modName = try {
                    nexusSource.getModDetails(parsed.modId).name
                } catch (_: Exception) {
                    "Mod #${parsed.modId}"
                }
                downloadManager.startDownload(url, modName, parsed.modId, "nexus")
            } catch (e: Exception) {
                AppLogger.e("MainActivity", "NXM download failed", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.nxm_download_failed, e.message ?: "Unknown error"),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        // Clear the intent data so it doesn't re-trigger
        intent?.data = null
    }

    /**
     * Parse an nxm:// URL into its components.
     * Format: nxm://stardewvalley/mods/{modId}/files/{fileId}?key={key}&expires={expires}
     */
    private fun parseNxmUrl(uri: Uri): NxmDownloadParams? {
        val segments = uri.pathSegments ?: return null
        // Expected: [mods, {modId}, files, {fileId}]
        if (segments.size < 4 || segments[0] != "mods" || segments[2] != "files") return null

        val modId = segments[1]
        val fileId = segments[3]
        val key = uri.getQueryParameter("key") ?: return null
        val expires = uri.getQueryParameter("expires") ?: return null

        return NxmDownloadParams(modId, fileId, key, expires)
    }

    private data class NxmDownloadParams(val modId: String, val fileId: String, val key: String, val expires: String)
}

private const val NAV_ANIM_DURATION = 300
private const val FADE_ANIM_DURATION = 400

internal fun encodeRouteArg(value: String): String =
    URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

// Routes that should show the bottom bar
private val BOTTOM_BAR_ROUTES = setOf("saves", "handbook", "mods", "settings")

@Composable
fun SdvSyncNavGraph(navController: NavHostController) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute by remember(navBackStackEntry) {
        derivedStateOf { navBackStackEntry?.destination?.route }
    }

    val showBottomBar by remember(currentRoute) {
        derivedStateOf { currentRoute in BOTTOM_BAR_ROUTES }
    }

    val selectedTab by remember(currentRoute) {
        derivedStateOf {
            when (currentRoute) {
                "saves" -> BottomTab.SAVES
                "handbook" -> BottomTab.HANDBOOK
                "mods" -> BottomTab.MODS
                "settings" -> BottomTab.SETTINGS
                else -> BottomTab.SAVES
            }
        }
    }

    var showStartupStoragePrompt by remember {
        mutableStateOf(
            !com.sdvsync.runtime.JunimoHostBridge.isEmbeddedSmapiHost &&
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
                !com.sdvsync.fileaccess.AllFilesAccess.isPermissionGranted()
        )
    }

    if (showStartupStoragePrompt) {
        com.sdvsync.ui.components.StoragePermissionDialog(
            onPermissionResult = {
                showStartupStoragePrompt = false
                com.sdvsync.saves.assets.OfficialGameAssets.clearCache()
                com.sdvsync.cinderbox.CinderboxLayoutEvents.notifyChanged()
            },
            onDismiss = {
                showStartupStoragePrompt = false
            }
        )
    }

    val sessionStore: com.sdvsync.steam.SteamSessionStore = koinInject()
    val steamAuthenticator: com.sdvsync.steam.SteamAuthenticator = koinInject()
    val localOnlyMode by com.sdvsync.ui.AppModePreferences.localOnlyMode.collectAsState()
    val initialStartRoute = remember {
        if (com.sdvsync.ui.AppModePreferences.localOnlyMode.value || sessionStore.hasSession()) {
            "main"
        } else {
            "login"
        }
    }

    // Resume saved Steam session silently in background without blocking the Farm dashboard
    LaunchedEffect(Unit) {
        if (!localOnlyMode && sessionStore.hasSession()) {
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching { steamAuthenticator.loginWithSavedSession() }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = initialStartRoute,
        enterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(NAV_ANIM_DURATION, easing = EaseInOut)
            )
        },
        exitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(NAV_ANIM_DURATION, easing = EaseInOut)
            )
        },
        popEnterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(NAV_ANIM_DURATION, easing = EaseInOut)
            )
        },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(NAV_ANIM_DURATION, easing = EaseInOut)
            )
        }
    ) {
        // Login screen — outside the bottom bar
        composable(
            route = "login",
            enterTransition = { fadeIn(tween(FADE_ANIM_DURATION)) },
            exitTransition = { fadeOut(tween(FADE_ANIM_DURATION)) }
        ) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate("main") {
                        popUpTo("login") { inclusive = true }
                    }
                },
                onContinueLocal = {
                    navController.navigate("main") {
                        popUpTo("login") { inclusive = true }
                    }
                }
            )
        }

        // Main section with bottom bar — seamless crossfade from Login over the shared scenic backdrop
        composable(
            route = "main",
            enterTransition = { fadeIn(tween(FADE_ANIM_DURATION)) },
            exitTransition = { fadeOut(tween(FADE_ANIM_DURATION)) },
            popEnterTransition = { fadeIn(tween(FADE_ANIM_DURATION)) },
            popExitTransition = { fadeOut(tween(FADE_ANIM_DURATION)) }
        ) {
            MainScreen(
                parentNavController = navController,
                showBottomBar = showBottomBar,
                selectedTab = selectedTab
            )
        }

        // Saves sub-screens (outside bottom bar scaffold for clean back stack)
        composable(
            route = "sync_detail/{saveFolderName}/{hasCloud}/{hasLocal}",
            arguments = listOf(
                navArgument("saveFolderName") { type = NavType.StringType },
                navArgument("hasCloud") { type = NavType.BoolType },
                navArgument("hasLocal") { type = NavType.BoolType }
            )
        ) { backStackEntry ->
            val saveFolderName = backStackEntry.arguments?.getString("saveFolderName") ?: return@composable
            val hasCloud = backStackEntry.arguments?.getBoolean("hasCloud") ?: false
            val hasLocal = backStackEntry.arguments?.getBoolean("hasLocal") ?: false
            SyncDetailScreen(
                saveFolderName = saveFolderName,
                hasCloud = hasCloud,
                hasLocal = hasLocal,
                onBack = { navController.popBackStack() },
                onBackupsClick = { navController.navigate("backups/${encodeRouteArg(saveFolderName)}") },
                onViewSaveClick = { navController.navigate("save_viewer/${encodeRouteArg(saveFolderName)}") },
                onOpenSandbox = { navController.navigate("farm_sandbox/${encodeRouteArg(saveFolderName)}") },
                onNavigateToSettings = {
                    navController.previousBackStackEntry
                        ?.savedStateHandle?.set("switchToTab", "settings")
                    navController.popBackStack("main", inclusive = false)
                }
            )
        }

        // Backup list screen
        composable(
            route = "backups/{saveFolderName}",
            arguments = listOf(
                navArgument("saveFolderName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val saveFolderName = backStackEntry.arguments?.getString("saveFolderName") ?: return@composable
            BackupListScreen(
                saveFolderName = saveFolderName,
                onBack = { navController.popBackStack() }
            )
        }

        // Save viewer screen
        composable(
            route = "save_viewer/{saveFolderName}",
            arguments = listOf(
                navArgument("saveFolderName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val saveFolderName = backStackEntry.arguments?.getString("saveFolderName") ?: return@composable
            SaveViewerScreen(
                saveFolderName = saveFolderName,
                onBack = { navController.popBackStack() }
            )
        }

        composable("sync_log") {
            SyncLogScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("smapi_log") {
            SmapiLogScreen(
                onBack = { navController.popBackStack() },
                onOpenInstalledMod = { uniqueId ->
                    navController.navigate("installed_mod/${encodeRouteArg(uniqueId)}")
                },
                onOpenNexusMod = { modId ->
                    navController.navigate("mod_detail/${encodeRouteArg(modId)}/nexus")
                }
            )
        }

        composable("smapi_engine") {
            SmapiEngineScreen(
                onBack = { navController.popBackStack() },
                onOpenSmapiLog = { navController.navigate("smapi_log") }
            )
        }

        composable("game_download") {
            GameDownloadScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "farm_sandbox/{saveFolderName}",
            arguments = listOf(
                navArgument("saveFolderName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val saveFolderName = backStackEntry.arguments?.getString("saveFolderName") ?: return@composable
            FarmSandboxScreen(
                saveFolderName = saveFolderName,
                onBack = { navController.popBackStack() }
            )
        }

        // Mod sub-screens
        composable(
            route = "installed_mod/{uniqueId}",
            arguments = listOf(
                navArgument("uniqueId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val uniqueId = backStackEntry.arguments?.getString("uniqueId") ?: return@composable
            val viewModel: InstalledModDetailViewModel = koinViewModel { parametersOf(uniqueId) }
            InstalledModDetailScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenNexusMod = { modId ->
                    navController.navigate("mod_detail/${encodeRouteArg(modId)}/nexus")
                }
            )
        }

        composable("mods_browse") {
            val viewModel: ModBrowseViewModel = koinViewModel()
            ModBrowseScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onModClick = { modId, source ->
                    navController.navigate("mod_detail/${encodeRouteArg(modId)}/${encodeRouteArg(source)}")
                }
            )
        }

        composable(
            route = "mod_detail/{modId}/{source}",
            arguments = listOf(
                navArgument("modId") { type = NavType.StringType },
                navArgument("source") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val modId = backStackEntry.arguments?.getString("modId") ?: return@composable
            val source = backStackEntry.arguments?.getString("source") ?: return@composable
            val viewModel: ModDetailViewModel = koinViewModel { parametersOf(modId, source) }
            ModDetailScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}

@Composable
fun MainScreen(parentNavController: NavHostController, showBottomBar: Boolean, selectedTab: BottomTab) {
    val updateViewModel: AppUpdateViewModel = koinViewModel()
    val updateState by updateViewModel.state.collectAsState()
    val migrationViewModel: CinderboxMigrationViewModel = koinViewModel()
    val migrationState by migrationViewModel.state.collectAsState()
    val releaseChecker: GitHubReleaseChecker = koinInject()
    var hasDownloadUpdates by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        updateViewModel.checkForUpdate()
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            try {
                val installedCinderbox = releaseChecker.getInstalledVersion(
                    GitHubReleaseChecker.KEY_CINDERBOX_VERSION
                )
                val installedSmapi = releaseChecker.getInstalledVersion(
                    GitHubReleaseChecker.KEY_SMAPI_VERSION
                )
                val latestCinderbox = releaseChecker.getLatestRelease(
                    GitHubReleaseChecker.CINDERBOX_REPO,
                    GitHubReleaseChecker.CINDERBOX_ASSET_PATTERN
                )?.version
                val latestSmapi = releaseChecker.getLatestRelease(
                    GitHubReleaseChecker.SMAPI_REPO,
                    GitHubReleaseChecker.SMAPI_ASSET_PATTERN
                )?.version
                hasDownloadUpdates = releaseChecker.isUpdateAvailable(installedCinderbox, latestCinderbox) ||
                    releaseChecker.isUpdateAvailable(installedSmapi, latestSmapi)
            } catch (_: Exception) {}
        }
    }
    LifecycleResumeEffect(Unit) {
        migrationViewModel.check()
        onPauseOrDispose {}
    }

    val mainNavController = rememberNavController()
    val activity = androidx.activity.compose.LocalActivity.current as? MainActivity
    LaunchedEffect(Unit) {
        when (activity?.consumePendingShortcutRoute()) {
            "mods" -> mainNavController.navigate("mods") {
                launchSingleTop = true
            }

            "smapi_log" -> parentNavController.navigate("smapi_log")
        }
    }

    // Handle tab switch requests from parent nav (e.g. SyncDetailScreen → Settings)
    val switchToTab = parentNavController.currentBackStackEntry
        ?.savedStateHandle?.get<String>("switchToTab")
    LaunchedEffect(switchToTab) {
        if (switchToTab != null) {
            mainNavController.navigate(switchToTab) {
                popUpTo(mainNavController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            parentNavController.currentBackStackEntry?.savedStateHandle?.remove<String>("switchToTab")
        }
    }

    val mainBackStackEntry by mainNavController.currentBackStackEntryAsState()
    val mainCurrentRoute by remember(mainBackStackEntry) {
        derivedStateOf { mainBackStackEntry?.destination?.route }
    }

    val isMainShowBottomBar by remember(mainCurrentRoute) {
        derivedStateOf { mainCurrentRoute in BOTTOM_BAR_ROUTES }
    }

    val mainSelectedTab by remember(mainCurrentRoute) {
        derivedStateOf {
            when (mainCurrentRoute) {
                "saves" -> BottomTab.SAVES
                "handbook" -> BottomTab.HANDBOOK
                "mods" -> BottomTab.MODS
                "settings" -> BottomTab.SETTINGS
                else -> BottomTab.SAVES
            }
        }
    }

    LaunchedEffect(mainSelectedTab) {
        com.sdvsync.ui.components.ActiveTabBackdropHolder.setTab(mainSelectedTab)
    }

    val dashboardViewModel: com.sdvsync.ui.viewmodels.DashboardViewModel = org.koin.androidx.compose.koinViewModel()
    val handbookViewModel: com.sdvsync.ui.viewmodels.HandbookViewModel = org.koin.androidx.compose.koinViewModel()
    val modManagerViewModel: com.sdvsync.ui.viewmodels.ModManagerViewModel = org.koin.androidx.compose.koinViewModel()

    Column(Modifier.fillMaxSize()) {
        NavHost(
            navController = mainNavController,
            startDestination = "saves",
            modifier = Modifier
                .weight(1f)
                .consumeWindowInsets(
                    if (isMainShowBottomBar) WindowInsets.navigationBars else WindowInsets(0, 0, 0, 0)
                ),
            enterTransition = { fadeIn(tween(140)) },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(140)) },
            popExitTransition = { fadeOut(tween(120)) }
        ) {
            // Saves tab
            composable("saves") {
                DashboardScreen(
                    onSaveClick = { folderName, hasCloud, hasLocal ->
                        parentNavController.navigate(
                            "sync_detail/${encodeRouteArg(folderName)}/$hasCloud/$hasLocal"
                        )
                    },
                    onSyncLogClick = {
                        parentNavController.navigate("sync_log")
                    },
                    onOpenSandbox = { folderName ->
                        parentNavController.navigate("farm_sandbox/${encodeRouteArg(folderName)}")
                    },
                    onOpenSmapiEngine = {
                        parentNavController.navigate("smapi_engine")
                    },
                    onOpenSmapiLog = {
                        parentNavController.navigate("smapi_log")
                    },
                    viewModel = dashboardViewModel
                )
            }

            // Handbook tab (Collections + Farm Ledger)
            composable("handbook") {
                HandbookScreen(viewModel = handbookViewModel)
            }

            // Toolbox tab (Mods + SMAPI Engine Center)
            composable("mods") {
                ModManagerScreen(
                    onBrowseClick = {
                        parentNavController.navigate("mods_browse")
                    },
                    onModClick = { uniqueId ->
                        parentNavController.navigate("installed_mod/${encodeRouteArg(uniqueId)}")
                    },
                    onOpenNexusMod = { modId ->
                        parentNavController.navigate("mod_detail/${encodeRouteArg(modId)}/nexus")
                    },
                    onGameDownloadClick = {
                        parentNavController.navigate("game_download")
                    },
                    onSmapiLogClick = {
                        parentNavController.navigate("smapi_log")
                    },
                    onOpenSmapiEngine = {
                        parentNavController.navigate("smapi_engine")
                    },
                    hasDownloadUpdates = hasDownloadUpdates,
                    viewModel = modManagerViewModel
                )
            }

            // Settings tab
            composable("settings") {
                SettingsScreen(
                    onBack = {
                        mainNavController.navigate("saves") {
                            popUpTo(mainNavController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onLogout = {
                        parentNavController.navigate("login") {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onSmapiLogsClick = {
                        parentNavController.navigate("smapi_log")
                    }
                )
            }
        }

        if (isMainShowBottomBar) {
            StardewBottomBar(
                selectedTab = mainSelectedTab,
                badgedTabs = if (hasDownloadUpdates) setOf(BottomTab.MODS) else emptySet(),
                onTabSelected = { tab ->
                    mainNavController.navigate(tab.route) {
                        popUpTo(mainNavController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    }

    if (migrationState.showDialog) {
        CinderboxMigrationDialog(
            state = migrationState,
            onMove = migrationViewModel::migrate,
            onLater = migrationViewModel::remindLater,
            onDontAsk = migrationViewModel::dontAskAgain,
            onDismissResult = migrationViewModel::dismissResult
        )
    }

    val updateInfo = updateState.updateInfo
    if (!migrationState.showDialog && updateState.showDialog && updateInfo != null) {
        AppUpdateDialog(
            updateInfo = updateInfo,
            state = updateState,
            onDismiss = updateViewModel::dismiss,
            onCancelDownload = updateViewModel::cancelDownload,
            onSkipVersion = updateViewModel::skipVersion,
            onUpdate = if (updateState.downloadError != null) {
                updateViewModel::retryDownload
            } else {
                updateViewModel::startDownload
            },
            onInstallPermissionGranted = updateViewModel::onInstallPermissionGranted
        )
    }
}
