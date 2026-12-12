package com.amir.musicplayer.data.local.db.entity

import androidx.room.Embedded

/**
 * Query projection joining [TrackEntity] with user favorite state from [FavoriteEntity].
 */
data class TrackWithFavorite(
    @Embedded val track: TrackEntity,
    val isFavorite: Boolean,
)
