package com.amir.musicplayer.data.local.db.mapper

import com.amir.musicplayer.data.local.db.entity.ArtistEntity
import com.amir.musicplayer.domain.model.Artist

/** Maps an [ArtistEntity] Room row into a domain [Artist]. */
fun ArtistEntity.toDomain(): Artist =
    Artist(
        id = id,
        name = name,
        trackCount = trackCount,
        albumCount = albumCount,
    )
