package com.amir.musicplayer.playback

import kotlin.math.min

/**
 * Pure playback DSP/volume transition math for sleep timer fade-out, crossfade envelope,
 * and clamped playback speed/pitch parameters.
 */
object TransitionFadeEngine {
    const val SLEEP_TIMER_FADE_MS = 5_000L
    const val MIN_PLAYBACK_SPEED = 0.5f
    const val MAX_PLAYBACK_SPEED = 2.0f
    const val DEFAULT_PLAYBACK_SPEED = 1.0f
    const val MIN_PLAYBACK_PITCH = 0.5f
    const val MAX_PLAYBACK_PITCH = 2.0f
    const val DEFAULT_PLAYBACK_PITCH = 1.0f
    const val MAX_CROSSFADE_SECONDS = 12
    private const val MIN_FADE_VOLUME = 0.05f
    private const val MIN_TRACK_DIVISOR = 3L

    /** Clamps playback [speed] to `[0.5f, 2.0f]`. */
    fun clampPlaybackSpeed(speed: Float): Float = speed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)

    /** Clamps playback [pitch] to `[0.5f, 2.0f]`. */
    fun clampPlaybackPitch(pitch: Float): Float = pitch.coerceIn(MIN_PLAYBACK_PITCH, MAX_PLAYBACK_PITCH)

    /** Clamps [seconds] to `[0, 12]`. */
    fun clampCrossfadeSeconds(seconds: Int): Int = seconds.coerceIn(0, MAX_CROSSFADE_SECONDS)

    /** Computes linear fade-out scalar during the final 5 seconds of a sleep timer countdown. */
    fun computeSleepTimerVolume(remainingMs: Long): Float =
        when {
            remainingMs <= 0L -> 0f
            remainingMs >= SLEEP_TIMER_FADE_MS -> 1f
            else -> (remainingMs.toFloat() / SLEEP_TIMER_FADE_MS.toFloat()).coerceIn(0f, 1f)
        }

    /**
     * Computes a smooth single-player fade-in / fade-out scalar when [crossfadeMs] > 0.
     * Short tracks cap the fade window at one-third of [durationMs] so fade-in and fade-out do not overlap.
     */
    fun computeCrossfadeVolume(
        crossfadeMs: Long,
        positionMs: Long,
        durationMs: Long,
        elapsedSinceTransitionMs: Long,
    ): Float {
        val effectiveFadeMs =
            if (crossfadeMs > 0L && durationMs > 0L) {
                min(crossfadeMs, durationMs / MIN_TRACK_DIVISOR)
            } else {
                0L
            }
        if (effectiveFadeMs <= 0L) return 1f

        val fadeInScalar =
            if (elapsedSinceTransitionMs in 0L until effectiveFadeMs) {
                (elapsedSinceTransitionMs.toFloat() / effectiveFadeMs.toFloat()).coerceIn(MIN_FADE_VOLUME, 1f)
            } else {
                1f
            }

        val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
        val fadeOutScalar =
            if (remainingMs < effectiveFadeMs) {
                (remainingMs.toFloat() / effectiveFadeMs.toFloat()).coerceIn(MIN_FADE_VOLUME, 1f)
            } else {
                1f
            }

        return min(fadeInScalar, fadeOutScalar)
    }

    /** Combines sleep-timer and crossfade volume scalars safely into `[0f, 1f]`. */
    fun combinedPlayerVolume(
        sleepTimerVolume: Float,
        crossfadeVolume: Float,
    ): Float = (sleepTimerVolume * crossfadeVolume).coerceIn(0f, 1f)
}
