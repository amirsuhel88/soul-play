package com.amir.musicplayer.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Aggregated artist row rebuilt inside the library sync transaction.
 */
@Entity(tableName = "artists")
data class ArtistEntity(
    @PrimaryKey val id: Long,
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
)
