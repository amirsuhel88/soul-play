package com.amir.musicplayer.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room representation of a user-created playlist.
 */
@Entity(
    tableName = "playlists",
    indices = [
        Index("title"),
        Index("createdAtEpochMs"),
    ],
)
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val createdAtEpochMs: Long,
    val artworkUri: String = "",
)
