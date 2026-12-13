package com.amir.musicplayer.data.lyrics

import android.content.ContentResolver
import android.net.Uri
import android.provider.MediaStore
import androidx.core.net.toUri
import com.amir.musicplayer.domain.model.LyricsSource
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.model.TrackLyrics
import timber.log.Timber
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_SIDECAR_LRC_BYTES = 512 * 1024L

/**
 * Attempts to read an adjacent `.lrc` sidecar file matching a [Track] when permitted by storage
 * access rules. Gracefully returns [TrackLyrics.Unavailable] when scoped storage denies access.
 */
@Singleton
class SidecarLyricsReader
    @Inject
    constructor(
        private val contentResolver: ContentResolver,
        private val lrcParser: LrcParser,
    ) {
        fun readSidecar(track: Track): TrackLyrics {
            val audioPath = resolveAudioPath(track.uri)
            val basePath = audioPath?.substringBeforeLast('.', missingDelimiterValue = "").orEmpty()
            val lrcFile = if (basePath.isNotEmpty()) File("$basePath.lrc") else null
            return if (lrcFile == null) {
                TrackLyrics.Unavailable
            } else {
                readValidLrcFile(lrcFile)
            }
        }

        private fun readValidLrcFile(lrcFile: File): TrackLyrics =
            try {
                val readable =
                    lrcFile.exists() &&
                        lrcFile.isFile &&
                        lrcFile.canRead() &&
                        lrcFile.length() in 1L..MAX_SIDECAR_LRC_BYTES
                if (!readable) {
                    TrackLyrics.Unavailable
                } else {
                    lrcParser.parse(
                        rawText = lrcFile.readText(Charsets.UTF_8),
                        syncedSource = LyricsSource.SIDECAR_LRC,
                        fallbackSource = LyricsSource.SIDECAR_LRC,
                    )
                }
            } catch (error: IOException) {
                Timber.d(error, "Sidecar .lrc unreadable due to I/O")
                TrackLyrics.Unavailable
            } catch (error: SecurityException) {
                Timber.d(error, "Sidecar .lrc denied by scoped storage")
                TrackLyrics.Unavailable
            }

        private fun resolveAudioPath(uriString: String): String? {
            val uri = runCatching { uriString.toUri() }.getOrNull()
            return when (uri?.scheme) {
                ContentResolver.SCHEME_FILE -> uri.path
                ContentResolver.SCHEME_CONTENT -> queryMediaStoreDataPath(uri)
                else -> null
            }
        }

        private fun queryMediaStoreDataPath(uri: Uri): String? {
            @Suppress("DEPRECATION")
            val projection = arrayOf(MediaStore.Audio.Media.DATA)
            return runCatching {
                contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else {
                        null
                    }
                }
            }.getOrNull()
        }
    }
