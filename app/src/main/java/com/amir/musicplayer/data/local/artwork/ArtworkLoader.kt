package com.amir.musicplayer.data.local.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.core.net.toUri
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import com.amir.musicplayer.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

private const val DEFAULT_ARTWORK_SIZE_PX = 512

/**
 * Coil model representing album artwork resolved via system thumbnail or embedded audio picture.
 */
data class AlbumArt(
    val albumId: Long,
    val trackUri: String,
    val albumTitle: String,
)

/**
 * Abstraction for loading album artwork bitmaps at a requested pixel size, allowing JVM fakes.
 */
interface AlbumArtBitmapLoader {
    /** Loads a software-readable [Bitmap] for [albumArt] at approximately [sizePx], or `null` if unavailable. */
    suspend fun load(
        albumArt: AlbumArt,
        sizePx: Int = DEFAULT_ARTWORK_SIZE_PX,
    ): Bitmap?
}

/**
 * Decodes album artwork off the main thread using scoped-storage-safe fallbacks.
 */
@Singleton
class ArtworkLoader
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : AlbumArtBitmapLoader {
        /**
         * Loads a sampled [Bitmap] for [albumArt] at approximately [sizePx], or `null` if none exists.
         */
        override suspend fun load(
            albumArt: AlbumArt,
            sizePx: Int,
        ): Bitmap? =
            withContext(ioDispatcher) {
                if (albumArt.trackUri.isBlank()) return@withContext null
                val parsedUri = albumArt.trackUri.toUri()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        val thumbnail =
                            context.contentResolver.loadThumbnail(
                                parsedUri,
                                Size(sizePx, sizePx),
                                null,
                            )
                        return@withContext ensureSoftwareBitmap(thumbnail)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (
                        @Suppress("TooGenericExceptionCaught") _: Exception,
                    ) {
                        // Fall through to embedded tag extraction when system thumbnail is unavailable.
                    }
                }

                extractEmbeddedPicture(parsedUri, sizePx)?.let(::ensureSoftwareBitmap)
            }

        private fun ensureSoftwareBitmap(bitmap: Bitmap): Bitmap =
            if (bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                bitmap
            }

        private fun extractEmbeddedPicture(
            trackUri: Uri,
            sizePx: Int,
        ): Bitmap? {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(context, trackUri)
                val bytes = retriever.embeddedPicture ?: return null
                decodeSampledBitmap(bytes = bytes, targetSizePx = sizePx)
            } catch (
                @Suppress("TooGenericExceptionCaught") _: Exception,
            ) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

        private fun decodeSampledBitmap(
            bytes: ByteArray,
            targetSizePx: Int,
        ): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val minDimension = min(bounds.outWidth, bounds.outHeight)
            val sampleSize =
                if (minDimension > 0 && targetSizePx > 0) {
                    max(1, minDimension / targetSizePx)
                } else {
                    1
                }
            val decodeOptions =
                BitmapFactory.Options().apply {
                    inJustDecodeBounds = false
                    inSampleSize = sampleSize
                }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
        }
    }

/**
 * Caches decoded album artwork by `albumId` so all tracks in an album share one cache entry.
 */
class AlbumArtKeyer : Keyer<AlbumArt> {
    override fun key(
        data: AlbumArt,
        options: Options,
    ): String = "album:${data.albumId}"
}

/**
 * Coil [Fetcher] bridging [AlbumArt] requests to [ArtworkLoader].
 */
class AlbumArtFetcher(
    private val data: AlbumArt,
    private val loader: ArtworkLoader,
    private val sizePx: Int = DEFAULT_ARTWORK_SIZE_PX,
) : Fetcher {
    override suspend fun fetch(): FetchResult? {
        val bitmap = loader.load(albumArt = data, sizePx = sizePx) ?: return null
        return ImageFetchResult(
            image = bitmap.asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    /** Factory registered on the app [ImageLoader]. */
    class Factory(
        private val loader: ArtworkLoader,
    ) : Fetcher.Factory<AlbumArt> {
        override fun create(
            data: AlbumArt,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher = AlbumArtFetcher(data = data, loader = loader)
    }
}
