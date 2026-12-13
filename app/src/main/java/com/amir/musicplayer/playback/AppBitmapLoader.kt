package com.amir.musicplayer.playback

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.data.local.artwork.AlbumArtBitmapLoader
import com.amir.musicplayer.di.IoDispatcher
import com.amir.musicplayer.di.MainApplicationScope
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.guava.future
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

private const val NOTIFICATION_ARTWORK_SIZE_PX = 512
private const val ALBUM_ART_URI_PREFIX = "content://media/external/audio/albumart/"

/**
 * Media3 [BitmapLoader] bridging notification/Auto artwork requests to Soul Play's [AlbumArtBitmapLoader].
 *
 * Media3 marks [BitmapLoader] as `@UnstableApi`; isolating it here keeps unstable annotations out
 * of the domain and UI layers. Bitmaps are capped at 512 px to avoid binder size errors.
 */
@OptIn(UnstableApi::class)
@Singleton
class AppBitmapLoader
    @Inject
    constructor(
        private val artworkLoader: AlbumArtBitmapLoader,
        private val libraryRepository: LibraryRepository,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        @param:MainApplicationScope private val scope: CoroutineScope,
    ) : BitmapLoader {
        override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

        override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
            scope.future(ioDispatcher) {
                decodeSampledBitmap(data = data, targetSizePx = NOTIFICATION_ARTWORK_SIZE_PX)
                    ?: error("Unable to decode embedded artwork bytes")
            }

        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
            scope.future(ioDispatcher) {
                val albumArt = resolveAlbumArt(uri)
                artworkLoader.load(albumArt = albumArt, sizePx = NOTIFICATION_ARTWORK_SIZE_PX)
                    ?: error("No artwork available for $uri")
            }

        private suspend fun resolveAlbumArt(uri: Uri): AlbumArt {
            val rawUri = uri.toString()
            val albumId =
                if (rawUri.startsWith(ALBUM_ART_URI_PREFIX)) {
                    uri.lastPathSegment?.toLongOrNull()
                } else {
                    null
                }
            return if (albumId != null) {
                val track =
                    libraryRepository
                        .observeTracksByAlbum(albumId)
                        .firstOrNull()
                        ?.firstOrNull()
                if (track != null) {
                    AlbumArt(
                        albumId = albumId,
                        trackUri = track.uri,
                        albumTitle = track.albumTitle,
                    )
                } else {
                    AlbumArt(albumId = albumId, trackUri = rawUri, albumTitle = "")
                }
            } else {
                AlbumArt(albumId = 0L, trackUri = rawUri, albumTitle = "")
            }
        }

        private fun decodeSampledBitmap(
            data: ByteArray,
            targetSizePx: Int,
        ): Bitmap? {
            if (data.isEmpty()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            val minDim = min(bounds.outWidth, bounds.outHeight)
            val sampleSize =
                if (minDim > 0 && targetSizePx > 0) {
                    max(1, minDim / targetSizePx)
                } else {
                    1
                }
            val options =
                BitmapFactory.Options().apply {
                    inJustDecodeBounds = false
                    inSampleSize = sampleSize
                }
            return BitmapFactory.decodeByteArray(data, 0, data.size, options)
        }
    }
