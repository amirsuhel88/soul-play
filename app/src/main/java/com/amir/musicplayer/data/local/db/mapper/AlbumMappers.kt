package com.amir.musicplayer.data.local.db.mapper

import com.amir.musicplayer.data.local.db.entity.AlbumEntity
import com.amir.musicplayer.domain.model.Album

/** Maps an [AlbumEntity] Room row into a domain [Album]. */
fun AlbumEntity.toDomain(): Album =
    Album(
        id = id,
        title = title,
        artistName = artistName,
        trackCount = trackCount,
        firstYear = firstYear,
        sampleTrackUri = sampleTrackUri,
    )
