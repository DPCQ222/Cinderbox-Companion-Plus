package com.sdvsync.di

import com.sdvsync.autosync.AutoSyncConfigStore
import com.sdvsync.autosync.AutoSyncScheduler
import com.sdvsync.cinderbox.CinderboxPaths
import com.sdvsync.cinderbox.SmapiLogService
import com.sdvsync.download.AppUpdateManager
import com.sdvsync.download.GameDownloadManager
import com.sdvsync.download.GitHubReleaseChecker
import com.sdvsync.fileaccess.EmbeddedAppStorageAccess
import com.sdvsync.fileaccess.FileAccessDetector
import com.sdvsync.fileaccess.FileAccessStrategy
import com.sdvsync.fileaccess.SAFFileAccess
import com.sdvsync.mods.ModDataStore
import com.sdvsync.mods.ModDownloadManager
import com.sdvsync.mods.ModFileManager
import com.sdvsync.mods.ModManifestParser
import com.sdvsync.mods.ModNexusResolver
import com.sdvsync.mods.api.NexusModSource
import com.sdvsync.mods.api.SmapiUpdateChecker
import com.sdvsync.runtime.JunimoHostBridge
import com.sdvsync.saves.SaveBackupManager
import com.sdvsync.saves.SaveBundleManager
import com.sdvsync.saves.SaveFileManager
import com.sdvsync.saves.SaveFileParser
import com.sdvsync.saves.SaveLocation
import com.sdvsync.saves.SaveMetadataParser
import com.sdvsync.saves.SaveValidator
import com.sdvsync.security.SecureStorage
import com.sdvsync.steam.SteamAuthenticator
import com.sdvsync.steam.SteamClientManager
import com.sdvsync.steam.SteamCloudService
import com.sdvsync.steam.SteamContentService
import com.sdvsync.steam.SteamSessionStore
import com.sdvsync.sync.ConflictResolver
import com.sdvsync.sync.SyncEngine
import com.sdvsync.sync.SyncHistoryStore
import com.sdvsync.ui.AppModePreferences
import com.sdvsync.ui.viewmodels.AppUpdateViewModel
import com.sdvsync.ui.viewmodels.BackupListViewModel
import com.sdvsync.ui.viewmodels.CinderboxMigrationViewModel
import com.sdvsync.ui.viewmodels.DashboardViewModel
import com.sdvsync.ui.viewmodels.FarmCommandViewModel
import com.sdvsync.ui.viewmodels.GameDownloadViewModel
import com.sdvsync.ui.viewmodels.HandbookViewModel
import com.sdvsync.ui.viewmodels.InstalledModDetailViewModel
import com.sdvsync.ui.viewmodels.LoginViewModel
import com.sdvsync.ui.viewmodels.ModBrowseViewModel
import com.sdvsync.ui.viewmodels.ModDetailViewModel
import com.sdvsync.ui.viewmodels.ModManagerViewModel
import com.sdvsync.ui.viewmodels.SaveViewerViewModel
import com.sdvsync.ui.viewmodels.SettingsViewModel
import com.sdvsync.ui.viewmodels.SmapiEngineViewModel
import com.sdvsync.ui.viewmodels.SmapiLogViewModel
import com.sdvsync.ui.viewmodels.SyncDetailViewModel
import com.sdvsync.ui.viewmodels.SyncLogViewModel
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    // Networking
    single {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    // Security
    single { SecureStorage.create(androidContext()) }

    // Steam
    single { SteamSessionStore(androidContext(), get()) }
    single { SteamClientManager(androidContext(), get()) }
    single { SteamAuthenticator(androidContext(), get(), get()) }
    single { SteamCloudService(get(), get()) }
    single { SteamContentService(get()) }
    single { GitHubReleaseChecker(androidContext(), get()) }
    single { GameDownloadManager(androidContext(), get(), get()) }
    single { AppUpdateManager(androidContext(), get(), get()) }

    // File access
    single { FileAccessDetector(androidContext()) }
    factory<FileAccessStrategy> { get<FileAccessDetector>().resolveStrategy() }

    // Saves
    single { SaveMetadataParser() }
    single { SaveValidator() }
    single { SaveBackupManager(androidContext()) }
    single { SaveFileParser() }
    single {
        val detector = get<FileAccessDetector>()
        val appContext = androidContext()
        SaveFileManager(get()) {
            val useEmbedded = JunimoHostBridge.isEmbeddedSmapiHost &&
                !AppModePreferences.useExternalStorageInEmbedded.value
            if (useEmbedded) {
                val embeddedSaves = JunimoHostBridge.savesDir(appContext)?.absolutePath
                    ?: "${appContext.getExternalFilesDir(null)?.absolutePath}/Saves"
                SaveLocation(EmbeddedAppStorageAccess(), embeddedSaves)
            } else {
                val strategy = detector.resolveStrategy()
                val basePath = when {
                    strategy is EmbeddedAppStorageAccess ->
                        JunimoHostBridge.savesDir(appContext)?.absolutePath
                            ?: "${appContext.getExternalFilesDir(null)?.absolutePath}/Saves"
                    strategy is SAFFileAccess -> strategy.basePath
                    detector.isCinderboxMode() -> CinderboxPaths.SAVES_DIR
                    else -> SaveFileManager.SDV_SAVE_PATH
                }
                SaveLocation(strategy, basePath)
            }
        }
    }

    // Sync
    single { ConflictResolver(androidContext()) }
    single { SyncHistoryStore(androidContext()) }
    single { AutoSyncConfigStore(androidContext()) }
    single { AutoSyncScheduler(androidContext(), get()) }
    single { SmapiLogService(get(), androidContext()) }
    factory { SyncEngine(androidContext(), get(), get(), get(), get(), get(), get()) }

    // Mod management
    single { ModManifestParser() }
    single {
        val appContext = androidContext()
        val modsDir = if (JunimoHostBridge.isEmbeddedSmapiHost) {
            JunimoHostBridge.modsDir(appContext) ?: File(CinderboxPaths.MODS_DIR)
        } else {
            File(CinderboxPaths.MODS_DIR)
        }
        ModFileManager(appContext, get(), modsDir)
    }
    single { ModDataStore(androidContext(), get()) }
    single { ModDownloadManager(androidContext()) }
    single { ModNexusResolver(get()) }
    single { NexusModSource(get(), get()) }
    single { SmapiUpdateChecker(get()) }
    single { SaveBundleManager(androidContext(), get(), get(), get(), get(), get()) }

    // ViewModels
    viewModel { LoginViewModel(get()) }
    viewModel { DashboardViewModel(androidContext(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { FarmCommandViewModel(get()) }
    viewModel { SyncDetailViewModel(androidContext(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { SettingsViewModel(androidContext(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { SmapiEngineViewModel(androidContext(), get()) }
    viewModel { SmapiLogViewModel(get(), get(), get()) }
    viewModel { SyncLogViewModel(get()) }
    viewModel { GameDownloadViewModel(androidContext(), get(), get(), get(), get()) }
    viewModel { HandbookViewModel(get(), get()) }
    viewModel { ModManagerViewModel(androidContext(), get(), get(), get(), get(), get()) }
    viewModel { ModBrowseViewModel(get(), get(), get()) }
    viewModel { (modId: String, source: String) -> ModDetailViewModel(get(), get(), get(), modId, source) }
    viewModel { (uniqueId: String) -> InstalledModDetailViewModel(get(), get(), get(), get(), uniqueId) }
    viewModel { BackupListViewModel(androidContext(), get(), get(), get()) }
    viewModel { SaveViewerViewModel(androidContext(), get(), get()) }
    viewModel { AppUpdateViewModel(androidContext(), get(), get()) }
    viewModel { CinderboxMigrationViewModel(get()) }
}
