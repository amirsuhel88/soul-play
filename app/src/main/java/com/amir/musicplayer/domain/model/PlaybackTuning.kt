package com.amir.musicplayer.domain.model

/**
 * Persistent audio-tuning preferences for playback speed, pitch, and transition crossfade.
 */
data class PlaybackTuning(
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val crossfadeSeconds: Int = 0,
)
