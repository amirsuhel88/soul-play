package com.amir.musicplayer.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room-cached lyrics payload for a track (user-imported `.lrc` or cached remote LRCLIB).
 */
@Entity(tableName = "track_lyrics")
data class TrackLyricsEntity(
    @PrimaryKey val trackId: Long,
    val rawLyrics: String,
    val source: String,
    val isSynced: Boolean,
    val updatedAtEpochMs: Long,
)
