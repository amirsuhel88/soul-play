package com.amir.musicplayer.data.local.db.mapper

import com.amir.musicplayer.data.local.db.entity.TrackWithFavorite
import com.amir.musicplayer.domain.model.Track

private const val LEGACY_ALBUM_ART_URI_PREFIX = "content://media/external/audio/albumart/"

/** Maps a joined [TrackWithFavorite] Room row into a domain [Track]. */
fun TrackWithFavorite.toDomain(): Track =
    Track(
        id = track.id,
        uri = track.uri,
        title = track.title,
        artistId = track.artistId,
        artistName = track.artistName,
        albumId = track.albumId,
        albumTitle = track.albumTitle,
        durationMs = track.durationMs,
        trackNumber = track.trackNumber,
        discNumber = track.discNumber,
        year = track.year,
        mimeType = track.mimeType,
        sizeBytes = track.sizeBytes,
        dateAddedSec = track.dateAddedSec,
        dateModifiedSec = track.dateModifiedSec,
        albumArtUri = "$LEGACY_ALBUM_ART_URI_PREFIX${track.albumId}",
        isFavorite = isFavorite,
        folderPath = track.folderPath,
        folderName = track.folderName,
    )
