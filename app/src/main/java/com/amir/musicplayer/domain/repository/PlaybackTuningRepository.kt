package com.amir.musicplayer.domain.repository

import com.amir.musicplayer.domain.model.PlaybackTuning
import kotlinx.coroutines.flow.Flow

/**
 * Persistent preferences for playback speed, pitch, and track-transition crossfade.
 */
interface PlaybackTuningRepository {
    /** Emits current [PlaybackTuning] values. */
    fun observePlaybackTuning(): Flow<PlaybackTuning>

    /** Persists playback [speed] and [pitch] (`0.5f..2.0f`). */
    suspend fun setPlaybackParameters(
        speed: Float,
        pitch: Float,
    )

    /** Persists crossfade transition duration in seconds (`0..12`, `0 = Gapless`). */
    suspend fun setCrossfadeSeconds(seconds: Int)
}
