package com.amir.musicplayer.playback

import androidx.compose.runtime.Immutable
import androidx.media3.common.C

/**
 * Immutable snapshot of the active media session's playback state, excluding high-frequency position ticks.
 */
@Immutable
data class PlaybackState(
    val status: Status = Status.Idle,
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val currentIndex: Int = C.INDEX_UNSET,
    val queueSize: Int = 0,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val shuffleEnabled: Boolean = false,
    val canSkipNext: Boolean = false,
    val canSkipPrevious: Boolean = false,
    val playbackSpeed: Float = TransitionFadeEngine.DEFAULT_PLAYBACK_SPEED,
    val playbackPitch: Float = TransitionFadeEngine.DEFAULT_PLAYBACK_PITCH,
    val error: PlaybackError? = null,
) {
    /** Coarse lifecycle state of the underlying Media3 player. */
    enum class Status {
        Idle,
        Buffering,
        Ready,
        Ended,
    }
}

/**
 * High-frequency playback position snapshot emitted separately from [PlaybackState] to limit recompositions.
 */
@Immutable
data class PositionState(
    val positionMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val durationMs: Long = 0L,
)

/** Queue repeat behavior supported by the player. */
enum class RepeatMode {
    Off,
    One,
    All,
}

/** Domain-level playback errors surfaced to the UI. */
sealed interface PlaybackError {
    /** A single corrupt, unsupported, or missing track was skipped automatically. */
    data class TrackUnplayable(
        val trackId: Long?,
    ) : PlaybackError

    /** Playback stopped because runtime audio storage permission was revoked. */
    data object PermissionDenied : PlaybackError

    /** Playback stopped after exhausting consecutive error recovery attempts. */
    data object Generic : PlaybackError
}
