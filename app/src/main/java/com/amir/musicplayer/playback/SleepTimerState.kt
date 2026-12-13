package com.amir.musicplayer.playback

import androidx.compose.runtime.Immutable

/**
 * Active sleep timer mode synchronized from [PlaybackService] to UI controllers.
 */
@Immutable
sealed interface SleepTimerState {
    /** No sleep timer is scheduled. */
    data object Off : SleepTimerState

    /** Countdown timer ending at [endAtElapsedMs] (`SystemClock.elapsedRealtime` timebase). */
    data class Countdown(
        val remainingMs: Long,
        val totalMs: Long,
        val endAtElapsedMs: Long,
    ) : SleepTimerState

    /** Playback pauses automatically once the current track finishes. */
    data object EndOfTrack : SleepTimerState
}

/**
 * User command target passed to [PlayerController.setSleepTimer].
 */
sealed interface SleepTimerTarget {
    data class Countdown(
        val durationMs: Long,
    ) : SleepTimerTarget

    data object EndOfTrack : SleepTimerTarget

    data object Off : SleepTimerTarget
}
