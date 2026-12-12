package com.amir.musicplayer.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Separate user-owned favorites table so MediaStore rescans or temporary file removals
 * never erase favorite state.
 */
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val trackId: Long,
    val addedAtEpochMs: Long,
)
