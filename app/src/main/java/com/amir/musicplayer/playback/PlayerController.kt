package com.amir.musicplayer.playback

import com.amir.musicplayer.domain.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Abstraction over Media3's MediaController exposing reactive playback state and transport controls.
 */
interface PlayerController {
    /** Current playback state (status, play/pause, repeat, shuffle, capabilities, fatal error). */
    val state: StateFlow<PlaybackState>

    /** High-frequency playback position ticks, active only while playing. */
    val position: StateFlow<PositionState>

    /** Currently active track, or `null` when the queue is empty. */
    val currentTrack: StateFlow<Track?>

    /** Ordered media queue currently loaded in the player. */
    val queue: StateFlow<List<Track>>

    /** One-off playback error notifications (for example, skipping an unplayable track). */
    val errors: Flow<PlaybackError>

    /** Current service-owned sleep timer status. */
    val sleepTimerState: StateFlow<SleepTimerState>

    /** Replaces the queue with [tracks], prepares, and starts playback from [startIndex]. */
    fun play(
        tracks: List<Track>,
        startIndex: Int,
        startPositionMs: Long = 0L,
    )

    /** Inserts [track] immediately after the currently playing track (or plays it if idle). */
    fun playNext(track: Track)

    /** Appends [track] to the end of the active queue (or plays it if idle). */
    fun addToQueue(track: Track)

    /** Moves the queue item at [fromIndex] to [toIndex]. */
    fun moveQueueItem(
        fromIndex: Int,
        toIndex: Int,
    )

    /** Removes the queue item at [index]. */
    fun removeQueueItem(index: Int)

    /** Re-shuffles upcoming queue items while preserving played history. */
    fun reshuffleQueue()

    /** Jumps playback to [index] inside the active queue without replacing queue history. */
    fun selectQueueIndex(index: Int)

    /** Toggles playback, restarting from index 0 if the queue is currently ended. */
    fun togglePlayPause()

    /** Advances to the next item in the queue when available. */
    fun next()

    /** Restarts the current track or moves to the previous item according to player seek rules. */
    fun previous()

    /** Seeks within the current track, clamped to the valid duration range. */
    fun seekTo(positionMs: Long)

    /** Sets the player's queue [RepeatMode]. */
    fun setRepeatMode(mode: RepeatMode)

    /** Enables or disables player shuffle mode. */
    fun setShuffleEnabled(enabled: Boolean)

    /** Schedules or cancels the service-owned sleep timer. */
    fun setSleepTimer(target: SleepTimerTarget)

    /** Updates live playback [speed] (`0.5f..2.0f`) and [pitch] (`0.5f..2.0f`). */
    fun setPlaybackParameters(
        speed: Float,
        pitch: Float,
    )
}
