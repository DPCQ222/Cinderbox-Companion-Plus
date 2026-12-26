package com.sdvsync

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.sdvsync.cache.AppCacheManager
import com.sdvsync.di.appModule
import com.sdvsync.logging.AppLogger
import com.sdvsync.logging.JavaSteamLogBridge
import `in`.dragonbra.javasteam.util.log.LogManager
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin

class SdvSyncApp :
    Application(),
    SingletonImageLoader.Factory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(this)
        installCrashHandler()
        patchVZipBufferPool()
        LogManager.addListener(JavaSteamLogBridge())
        startKoin {
            androidLogger()
            androidContext(this@SdvSyncApp)
            modules(appModule)
        }
        appScope.launch {
            AppCacheManager.cleanupStaleTempFiles(cacheDir)
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val sharedHttpClient = GlobalContext.getOrNull()?.get<OkHttpClient>()
        return ImageLoader.Builder(context)
            .components {
                if (sharedHttpClient != null) {
                    add(OkHttpNetworkFetcherFactory(callFactory = { sharedHttpClient }))
                }
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, AppCacheManager.COIL_IMAGE_CACHE_DIR).toOkioPath())
                    .maxSizeBytes(64L * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .build()
    }

    private fun installCrashHandler() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                AppLogger.logCrash(thread, throwable)
            } catch (_: Exception) {
                // Never mask the original crash
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    /**
     * VZipUtil allocates an 8MB ThreadLocal per thread that touches decompression.
     * Replace with lazy allocation to avoid OOM on low-heap devices where Dispatchers.IO
     * rotates through many threads.
     */
    private fun patchVZipBufferPool() {
        try {
            val clazz = Class.forName("in.dragonbra.javasteam.util.VZipUtil")
            val field = clazz.getDeclaredField("windowBufferPool").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            field.set(null, ThreadLocal.withInitial { ByteArray(0) })
        } catch (e: Exception) {
            AppLogger.w("SdvSyncApp", "Could not patch VZipUtil ThreadLocal", e)
        }
    }
}
