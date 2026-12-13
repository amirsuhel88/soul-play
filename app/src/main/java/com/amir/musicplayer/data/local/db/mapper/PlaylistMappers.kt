package com.amir.musicplayer.data.local.db.mapper

import com.amir.musicplayer.data.local.db.entity.PlaylistSummaryRow
import com.amir.musicplayer.domain.model.Playlist

/** Maps a Room [PlaylistSummaryRow] projection into a domain [Playlist]. */
fun PlaylistSummaryRow.toDomain(): Playlist =
    Playlist(
        id = playlist.id,
        title = playlist.title,
        createdAtEpochMs = playlist.createdAtEpochMs,
        artworkUri = playlist.artworkUri,
        trackCount = trackCount,
        firstTrackAlbumId = firstTrackAlbumId,
        firstTrackUri = firstTrackUri,
    )
