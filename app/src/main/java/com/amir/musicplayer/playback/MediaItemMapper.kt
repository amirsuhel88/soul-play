package com.amir.musicplayer.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.amir.musicplayer.domain.model.Track

private const val EXTRA_ARTIST_ID = "com.amir.musicplayer.extra.ARTIST_ID"
private const val EXTRA_ALBUM_ID = "com.amir.musicplayer.extra.ALBUM_ID"
private const val EXTRA_YEAR = "com.amir.musicplayer.extra.YEAR"
private const val EXTRA_MIME_TYPE = "com.amir.musicplayer.extra.MIME_TYPE"
private const val EXTRA_SIZE_BYTES = "com.amir.musicplayer.extra.SIZE_BYTES"
private const val EXTRA_DATE_ADDED_SEC = "com.amir.musicplayer.extra.DATE_ADDED_SEC"
private const val EXTRA_DATE_MODIFIED_SEC = "com.amir.musicplayer.extra.DATE_MODIFIED_SEC"
private const val EXTRA_IS_FAVORITE = "com.amir.musicplayer.extra.IS_FAVORITE"

/**
 * Maps a domain [Track] to a Media3 [MediaItem] containing both playback URI and full metadata.
 *
 * Media3 strips `localConfiguration` (the URI) when items cross from client to service;
 * [PlaybackSessionCallback] resolves authoritative URIs from Room using `mediaId`.
 */
fun Track.toMediaItem(): MediaItem {
    val extras =
        Bundle().apply {
            putLong(EXTRA_ARTIST_ID, artistId)
            putLong(EXTRA_ALBUM_ID, albumId)
            putInt(EXTRA_YEAR, year)
            putString(EXTRA_MIME_TYPE, mimeType)
            putLong(EXTRA_SIZE_BYTES, sizeBytes)
            putLong(EXTRA_DATE_ADDED_SEC, dateAddedSec)
            putLong(EXTRA_DATE_MODIFIED_SEC, dateModifiedSec)
            putBoolean(EXTRA_IS_FAVORITE, isFavorite)
        }

    val metadata =
        MediaMetadata
            .Builder()
            .setTitle(title)
            .setArtist(artistName)
            .setAlbumTitle(albumTitle)
            .setTrackNumber(trackNumber)
            .setDiscNumber(discNumber)
            .setDurationMs(durationMs)
            .setArtworkUri(albumArtUri.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(extras)
            .build()

    return MediaItem
        .Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setMediaMetadata(metadata)
        .build()
}

/**
 * Reconstructs a domain [Track] from a Media3 [MediaItem], or returns `null` if `mediaId` is invalid.
 */
fun MediaItem.toTrackOrNull(): Track? {
    val trackId = mediaId.toLongOrNull() ?: return null
    val meta = mediaMetadata
    val extras = meta.extras
    return Track(
        id = trackId,
        uri = localConfiguration?.uri?.toString().orEmpty(),
        title = meta.title?.toString().orEmpty(),
        artistId = extras?.getLong(EXTRA_ARTIST_ID) ?: 0L,
        artistName = meta.artist?.toString().orEmpty(),
        albumId = extras?.getLong(EXTRA_ALBUM_ID) ?: 0L,
        albumTitle = meta.albumTitle?.toString().orEmpty(),
        durationMs = meta.durationMs ?: 0L,
        trackNumber = meta.trackNumber ?: 0,
        discNumber = meta.discNumber ?: 1,
        year = extras?.getInt(EXTRA_YEAR) ?: 0,
        mimeType = extras?.getString(EXTRA_MIME_TYPE).orEmpty(),
        sizeBytes = extras?.getLong(EXTRA_SIZE_BYTES) ?: 0L,
        dateAddedSec = extras?.getLong(EXTRA_DATE_ADDED_SEC) ?: 0L,
        dateModifiedSec = extras?.getLong(EXTRA_DATE_MODIFIED_SEC) ?: 0L,
        albumArtUri = meta.artworkUri?.toString().orEmpty(),
        isFavorite = extras?.getBoolean(EXTRA_IS_FAVORITE) ?: false,
    )
}
