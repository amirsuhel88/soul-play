package com.amir.musicplayer.data.local.artwork

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Point
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Size
import androidx.core.net.toUri
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.ContentMetadata
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.disk.DiskCache
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.Dimension
import com.amir.musicplayer.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.buffer
import okio.source
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min
import coil3.toUri as toCoilUri

private const val DEFAULT_ARTWORK_SIZE_PX = 512
private const val ARTWORK_JPEG_QUALITY = 88

internal fun albumArtCacheKey(
    data: AlbumArt,
    options: Options,
): String {
    val scope = if (data.albumId > 0L) "album:${data.albumId}" else "track:${data.trackUri}"
    val width = (options.size.width as? Dimension.Pixels)?.px?.toString() ?: "orig"
    val height = (options.size.height as? Dimension.Pixels)?.px?.toString() ?: "orig"
    return "$scope:${width}x$height"
}

internal fun resolveRequestedSizePx(options: Options): Int {
    val width = (options.size.width as? Dimension.Pixels)?.px
    val height = (options.size.height as? Dimension.Pixels)?.px
    val resolved =
        when {
            width != null && height != null -> max(width, height)
            width != null -> width
            height != null -> height
            else -> DEFAULT_ARTWORK_SIZE_PX
        }
    return resolved.coerceAtLeast(1)
}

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
        @param:IoDispatcher internal val ioDispatcher: CoroutineDispatcher,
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
                val safeSizePx = sizePx.coerceAtLeast(1)
                val parsedUri = albumArt.trackUri.toUri()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        val thumbnail =
                            context.contentResolver.loadThumbnail(
                                parsedUri,
                                Size(safeSizePx, safeSizePx),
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

                extractEmbeddedPicture(parsedUri, safeSizePx)?.let(::ensureSoftwareBitmap)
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
 * Keys artwork by album (or track URI when ungrouped) and requested dimensions
 * so thumbnail and hero decodes do not collide.
 */
class AlbumArtKeyer : Keyer<AlbumArt> {
    override fun key(
        data: AlbumArt,
        options: Options,
    ): String = albumArtCacheKey(data = data, options = options)
}

/**
 * Coil [Fetcher] bridging [AlbumArt] requests to [DiskCache], scoped MediaStore
 * thumbnails, and [AlbumArtBitmapLoader].
 */
class AlbumArtFetcher(
    private val data: AlbumArt,
    private val loader: AlbumArtBitmapLoader,
    private val options: Options,
    private val diskCache: DiskCache? = null,
    private val ioDispatcher: CoroutineDispatcher,
) : Fetcher {
    override suspend fun fetch(): FetchResult? {
        if (data.trackUri.isBlank()) return null
        val cacheKey = options.diskCacheKey ?: albumArtCacheKey(data = data, options = options)
        return readCachedSnapshot(cacheKey)
            ?: loadMediaStoreThumbnail(cacheKey)
            ?: loadFallbackArtwork(cacheKey)
    }

    private suspend fun readCachedSnapshot(cacheKey: String): SourceFetchResult? {
        val activeDiskCache = diskCache?.takeIf { options.diskCachePolicy.readEnabled } ?: return null
        return withContext(ioDispatcher) {
            activeDiskCache.openSnapshot(cacheKey)?.let { snapshot ->
                SourceFetchResult(
                    source =
                        ImageSource(
                            file = snapshot.data,
                            fileSystem = activeDiskCache.fileSystem,
                            diskCacheKey = cacheKey,
                            closeable = snapshot,
                        ),
                    mimeType = null,
                    dataSource = DataSource.DISK,
                )
            }
        }
    }

    private suspend fun loadFallbackArtwork(cacheKey: String): FetchResult? {
        val requestedSize = resolveRequestedSizePx(options)
        val bitmap = loader.load(albumArt = data, sizePx = requestedSize) ?: return null
        val cached =
            withContext(ioDispatcher) {
                writeDiskCacheSnapshot(cacheKey) { path ->
                    diskCache
                        ?.fileSystem
                        ?.sink(path)
                        ?.buffer()
                        ?.use { bufferedSink ->
                            bufferedSink.outputStream().use { output ->
                                bitmap.compress(Bitmap.CompressFormat.JPEG, ARTWORK_JPEG_QUALITY, output)
                            }
                        } ?: false
                }
            }
        return cached ?: ImageFetchResult(
            image = bitmap.asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    private suspend fun loadMediaStoreThumbnail(cacheKey: String): SourceFetchResult? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return withContext(ioDispatcher) {
            try {
                val androidUri = data.trackUri.toUri()
                val afd =
                    options.context.contentResolver.openTypedAssetFileDescriptor(
                        androidUri,
                        "image/*",
                        newThumbnailSizeOptions(),
                        null,
                    )
                if (afd == null) {
                    null
                } else if (diskCache != null && options.diskCachePolicy.writeEnabled) {
                    afd.use { descriptor ->
                        writeDiskCacheSnapshot(cacheKey) { path ->
                            diskCache.fileSystem.sink(path).buffer().use { sink ->
                                descriptor.createInputStream().source().use { source ->
                                    sink.writeAll(source) > 0L
                                }
                            }
                        }
                    }
                } else {
                    SourceFetchResult(
                        source =
                            ImageSource(
                                source = afd.createInputStream().source().buffer(),
                                fileSystem = options.fileSystem,
                                metadata = ContentMetadata(data.trackUri.toCoilUri(), afd),
                            ),
                        mimeType = "image/*",
                        dataSource = DataSource.DISK,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (
                @Suppress("TooGenericExceptionCaught") _: Exception,
            ) {
                null
            }
        }
    }

    private fun writeDiskCacheSnapshot(
        cacheKey: String,
        writeToPath: (okio.Path) -> Boolean,
    ): SourceFetchResult? {
        val activeDiskCache = diskCache?.takeIf { options.diskCachePolicy.writeEnabled }
        val editor = activeDiskCache?.openEditor(cacheKey)
        return if (activeDiskCache != null && editor != null) {
            var committed = false
            try {
                if (writeToPath(editor.data)) {
                    val snapshot = editor.commitAndOpenSnapshot()
                    committed = true
                    snapshot?.let { activeSnapshot ->
                        SourceFetchResult(
                            source =
                                ImageSource(
                                    file = activeSnapshot.data,
                                    fileSystem = activeDiskCache.fileSystem,
                                    diskCacheKey = cacheKey,
                                    closeable = activeSnapshot,
                                ),
                            mimeType = null,
                            dataSource = DataSource.DISK,
                        )
                    }
                } else {
                    null
                }
            } finally {
                if (!committed) {
                    runCatching { editor.abort() }
                }
            }
        } else {
            null
        }
    }

    private fun newThumbnailSizeOptions(): Bundle {
        val width = (options.size.width as? Dimension.Pixels)?.px ?: DEFAULT_ARTWORK_SIZE_PX
        val height = (options.size.height as? Dimension.Pixels)?.px ?: DEFAULT_ARTWORK_SIZE_PX
        return Bundle(1).apply { putParcelable(ContentResolver.EXTRA_SIZE, Point(width, height)) }
    }

    /** Factory registered on the app [ImageLoader]. */
    class Factory(
        private val loader: ArtworkLoader,
    ) : Fetcher.Factory<AlbumArt> {
        override fun create(
            data: AlbumArt,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher =
            AlbumArtFetcher(
                data = data,
                loader = loader,
                options = options,
                diskCache = imageLoader.diskCache,
                ioDispatcher = loader.ioDispatcher,
            )
    }
}
