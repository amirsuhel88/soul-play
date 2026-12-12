package com.amir.musicplayer.data.local.mediastore

import com.amir.musicplayer.data.local.db.entity.TrackEntity

/**
 * Abstraction over Android MediaStore queries so sync logic can be tested deterministically.
 */
interface AudioTrackSource {
    /** Queries all music tracks meeting [minDurationMs] from external audio storage. */
    suspend fun queryTracks(minDurationMs: Long): List<TrackEntity>
}
