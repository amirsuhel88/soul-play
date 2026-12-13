package com.amir.musicplayer.playback

/**
 * Snapshot of the user's last active playback queue and position for session resumption.
 */
data class SavedPlaybackQueue(
    val trackIds: List<Long>,
    val startIndex: Int,
    val startPositionMs: Long,
)

/**
 * Persistence contract for restoring playback after service or process death.
 */
interface PlaybackResumptionStore {
    /** Reads the last saved queue snapshot, or `null` when nothing is resumable. */
    suspend fun read(): SavedPlaybackQueue?

    /** Persists the current [queue] snapshot. */
    suspend fun save(queue: SavedPlaybackQueue)

    /** Clears any saved resumption state. */
    suspend fun clear()
}
