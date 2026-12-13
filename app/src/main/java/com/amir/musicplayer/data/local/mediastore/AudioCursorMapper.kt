package com.amir.musicplayer.data.local.mediastore

import com.amir.musicplayer.data.local.db.entity.TrackEntity

/**
 * Raw field snapshot extracted from a single MediaStore audio cursor row.
 */
data class RawMediaStoreRow(
    val id: Long,
    val contentUri: String,
    val title: String?,
    val artistId: Long,
    val artist: String?,
    val albumId: Long,
    val album: String?,
    val durationMs: Long?,
    val rawTrack: Int,
    val rawDisc: String?,
    val year: Int,
    val mimeType: String?,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val displayName: String?,
    val rawRelativePath: String? = null,
    val rawDataPath: String? = null,
)

/**
 * Pure mapper converting [RawMediaStoreRow] instances into validated [TrackEntity] rows.
 */
object AudioCursorMapper {
    private const val UNKNOWN_TAG = "<unknown>"
    private const val DEFAULT_ARTIST = "Unknown Artist"
    private const val DEFAULT_ALBUM = "Unknown Album"
    private const val DEFAULT_TITLE = "Unknown Track"
    private const val DEFAULT_FOLDER_NAME = "Internal Storage"
    private const val DEFAULT_MIME_TYPE = "audio/*"
    private const val OGG_MIME_TYPE = "application/ogg"
    private const val TRACK_DISC_DIVISOR = 1_000
    private const val DEFAULT_DISC_NUMBER = 1
    private val EMULATED_STORAGE_PREFIX_REGEX = Regex("^storage/emulated/\\d+/")
    private val SDCARD_PREFIX_REGEX = Regex("^sdcard/")

    /**
     * Maps [row] to a [TrackEntity], or returns `null` if the row is corrupt,
     * has non-audio MIME type, or falls below [minDurationMs].
     */
    fun mapRow(
        row: RawMediaStoreRow,
        minDurationMs: Long,
        unknownArtistLabel: String = DEFAULT_ARTIST,
        unknownAlbumLabel: String = DEFAULT_ALBUM,
        defaultFolderLabel: String = DEFAULT_FOLDER_NAME,
    ): TrackEntity? {
        val duration = row.durationMs ?: 0L
        val normalizedMime = row.mimeType?.trim().orEmpty()
        val isValidRow =
            row.id > 0L &&
                row.contentUri.isNotBlank() &&
                duration > 0L &&
                duration >= minDurationMs &&
                (normalizedMime.isEmpty() || isSupportedAudioMime(normalizedMime))
        if (!isValidRow) {
            return null
        }

        val artistName = sanitizeTag(row.artist) ?: unknownArtistLabel
        val albumTitle = sanitizeTag(row.album) ?: unknownAlbumLabel
        val title =
            sanitizeTag(row.title)
                ?: row.displayName
                    ?.trim()
                    ?.substringBeforeLast('.')
                    ?.takeIf { it.isNotEmpty() }
                ?: DEFAULT_TITLE

        val (discNumber, trackNumber) =
            decodeDiscAndTrack(
                rawTrack = row.rawTrack,
                rawDisc = row.rawDisc,
            )
        val (folderPath, folderName) =
            resolveFolder(
                rawRelativePath = row.rawRelativePath,
                rawDataPath = row.rawDataPath,
                defaultFolderLabel = defaultFolderLabel,
            )

        return TrackEntity(
            id = row.id,
            uri = row.contentUri,
            title = title,
            artistId = row.artistId,
            artistName = artistName,
            albumId = row.albumId,
            albumTitle = albumTitle,
            durationMs = duration,
            trackNumber = trackNumber,
            discNumber = discNumber,
            year = row.year.coerceAtLeast(0),
            mimeType = normalizedMime.ifEmpty { DEFAULT_MIME_TYPE },
            sizeBytes = row.sizeBytes.coerceAtLeast(0L),
            dateAddedSec = row.dateAddedSec.coerceAtLeast(0L),
            dateModifiedSec = row.dateModifiedSec.coerceAtLeast(0L),
            folderPath = folderPath,
            folderName = folderName,
        )
    }

    /** Resolves `(folderPath, folderName)` from scoped `RELATIVE_PATH` or legacy `DATA` path. */
    fun resolveFolder(
        rawRelativePath: String?,
        rawDataPath: String?,
        defaultFolderLabel: String = DEFAULT_FOLDER_NAME,
    ): Pair<String, String> {
        val fromRelative =
            rawRelativePath
                ?.replace('\\', '/')
                ?.trim()
                ?.trim('/')
                ?.takeIf { it.isNotEmpty() }
        val normalizedPath =
            fromRelative ?: rawDataPath
                ?.replace('\\', '/')
                ?.substringBeforeLast('/', missingDelimiterValue = "")
                ?.trim()
                ?.trim('/')
                ?.replace(EMULATED_STORAGE_PREFIX_REGEX, "")
                ?.replace(SDCARD_PREFIX_REGEX, "")
                ?.trim('/')
                .orEmpty()
        val folderName = normalizedPath.substringAfterLast('/').ifBlank { defaultFolderLabel }
        return normalizedPath to folderName
    }

    /**
     * Parses disc and track numbers, preferring [rawDisc] (API 30+ `DISC_NUMBER` tag such as
     * `"2/3"`) and falling back to MediaStore's `DTTT` convention when [rawTrack] >= 1000.
     */
    fun decodeDiscAndTrack(
        rawTrack: Int,
        rawDisc: String?,
    ): Pair<Int, Int> {
        val safeRawTrack = rawTrack.coerceAtLeast(0)
        val parsedDisc =
            rawDisc
                ?.substringBefore('/')
                ?.trim()
                ?.toIntOrNull()
                ?.takeIf { it > 0 }

        val discNumber =
            parsedDisc ?: if (safeRawTrack >= TRACK_DISC_DIVISOR) {
                safeRawTrack / TRACK_DISC_DIVISOR
            } else {
                DEFAULT_DISC_NUMBER
            }
        val trackNumber =
            if (safeRawTrack >= TRACK_DISC_DIVISOR) {
                safeRawTrack % TRACK_DISC_DIVISOR
            } else {
                safeRawTrack
            }
        return discNumber to trackNumber
    }

    private fun sanitizeTag(raw: String?): String? =
        raw
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals(UNKNOWN_TAG, ignoreCase = true) }

    private fun isSupportedAudioMime(mimeType: String): Boolean =
        mimeType.startsWith("audio/", ignoreCase = true) ||
            mimeType.equals(OGG_MIME_TYPE, ignoreCase = true)
}
