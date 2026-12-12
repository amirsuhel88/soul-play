package com.amir.musicplayer.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Aggregated album row rebuilt inside the library sync transaction.
 */
@Entity(tableName = "albums")
data class AlbumEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artistName: String,
    val trackCount: Int,
    val firstYear: Int,
    val sampleTrackUri: String,
)
