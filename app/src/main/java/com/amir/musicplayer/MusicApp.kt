package com.amir.musicplayer

import android.app.Application
import android.os.Build
import android.os.StrictMode
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.memoryCacheMaxSizePercentWhileInBackground
import com.amir.musicplayer.data.local.artwork.AlbumArtFetcher
import com.amir.musicplayer.data.local.artwork.AlbumArtKeyer
import com.amir.musicplayer.data.local.artwork.ArtworkLoader
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import java.util.concurrent.Executor
import javax.inject.Inject

private const val APP_PACKAGE_PREFIX = "com.amir.musicplayer"
private const val ARTWORK_MEMORY_CACHE_PERCENT = 0.20
private const val BACKGROUND_MEMORY_CACHE_PERCENT = 0.25
private const val ARTWORK_DISK_CACHE_MAX_BYTES = 64L * 1024L * 1024L
private const val ARTWORK_DISK_CACHE_DIRECTORY = "coil_artwork_cache"

/**
 * Application entry point configuring Hilt DI, debug-only logging/StrictMode, and Coil artwork loading.
 */
@HiltAndroidApp
class MusicApp :
    Application(),
    SingletonImageLoader.Factory {
    @Inject
    lateinit var artworkLoader: ArtworkLoader

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
            configureStrictMode()
        }
    }

    private fun configureStrictMode() {
        val threadPolicy =
            StrictMode.ThreadPolicy
                .Builder()
                .detectAll()
                .penaltyLog()
                .apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        // Fail fast on app-owned violations while tolerating OEM framework hooks
                        // such as Samsung IdsController reading shared preferences on resume.
                        penaltyListener(Executor(Runnable::run)) { violation ->
                            val isAppViolation =
                                violation.stackTrace.any { frame ->
                                    frame.className.startsWith(APP_PACKAGE_PREFIX)
                                }
                            if (isAppViolation) {
                                throw IllegalStateException("StrictMode violation in app code", violation)
                            }
                        }
                    } else {
                        penaltyDeath()
                    }
                }.build()
        StrictMode.setThreadPolicy(threadPolicy)
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy
                .Builder()
                .detectAll()
                .penaltyLog()
                .build(),
        )
    }

    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader
            .Builder(context)
            .memoryCache {
                MemoryCache
                    .Builder()
                    .maxSizePercent(context, ARTWORK_MEMORY_CACHE_PERCENT)
                    .build()
            }.memoryCacheMaxSizePercentWhileInBackground(BACKGROUND_MEMORY_CACHE_PERCENT)
            .diskCache {
                DiskCache
                    .Builder()
                    .directory(context.cacheDir.resolve(ARTWORK_DISK_CACHE_DIRECTORY))
                    .maxSizeBytes(ARTWORK_DISK_CACHE_MAX_BYTES)
                    .build()
            }.components {
                add(AlbumArtKeyer())
                add(AlbumArtFetcher.Factory(artworkLoader))
            }.build()
}
