package com.amir.musicplayer.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class TransitionFadeEngineTest {
    @Test
    fun `clamps speed, pitch, and crossfade seconds within safe bounds`() {
        assertEquals(0.5f, TransitionFadeEngine.clampPlaybackSpeed(0.1f), 0.001f)
        assertEquals(2.0f, TransitionFadeEngine.clampPlaybackSpeed(5.0f), 0.001f)
        assertEquals(1.25f, TransitionFadeEngine.clampPlaybackSpeed(1.25f), 0.001f)

        assertEquals(0.5f, TransitionFadeEngine.clampPlaybackPitch(0.2f), 0.001f)
        assertEquals(2.0f, TransitionFadeEngine.clampPlaybackPitch(3.0f), 0.001f)
        assertEquals(0.95f, TransitionFadeEngine.clampPlaybackPitch(0.95f), 0.001f)

        assertEquals(0, TransitionFadeEngine.clampCrossfadeSeconds(-4))
        assertEquals(12, TransitionFadeEngine.clampCrossfadeSeconds(20))
        assertEquals(6, TransitionFadeEngine.clampCrossfadeSeconds(6))
    }

    @Test
    fun `sleep timer volume stays full until last 5 seconds then fades linearly`() {
        assertEquals(1.0f, TransitionFadeEngine.computeSleepTimerVolume(15_000L), 0.001f)
        assertEquals(1.0f, TransitionFadeEngine.computeSleepTimerVolume(5_000L), 0.001f)
        assertEquals(0.5f, TransitionFadeEngine.computeSleepTimerVolume(2_500L), 0.001f)
        assertEquals(0.0f, TransitionFadeEngine.computeSleepTimerVolume(0L), 0.001f)
    }

    @Test
    fun `crossfade volume handles gapless off, fade-in, steady play, fade-out, and short track cap`() {
        // Off (0ms) always returns 1.0f
        assertEquals(
            1.0f,
            TransitionFadeEngine.computeCrossfadeVolume(
                crossfadeMs = 0L,
                positionMs = 1_000L,
                durationMs = 180_000L,
                elapsedSinceTransitionMs = 500L,
            ),
            0.001f,
        )

        // 6s crossfade: fades in over 6s, full in middle, fades out in last 6s
        assertEquals(
            0.5f,
            TransitionFadeEngine.computeCrossfadeVolume(
                crossfadeMs = 6_000L,
                positionMs = 3_000L,
                durationMs = 180_000L,
                elapsedSinceTransitionMs = 3_000L,
            ),
            0.001f,
        )
        assertEquals(
            1.0f,
            TransitionFadeEngine.computeCrossfadeVolume(
                crossfadeMs = 6_000L,
                positionMs = 60_000L,
                durationMs = 180_000L,
                elapsedSinceTransitionMs = 60_000L,
            ),
            0.001f,
        )
        assertEquals(
            0.5f,
            TransitionFadeEngine.computeCrossfadeVolume(
                crossfadeMs = 6_000L,
                positionMs = 177_000L,
                durationMs = 180_000L,
                elapsedSinceTransitionMs = 177_000L,
            ),
            0.001f,
        )

        // Short 9s track with 12s crossfade caps fade window at 3s (duration / 3)
        assertEquals(
            1.0f,
            TransitionFadeEngine.computeCrossfadeVolume(
                crossfadeMs = 12_000L,
                positionMs = 4_500L,
                durationMs = 9_000L,
                elapsedSinceTransitionMs = 4_500L,
            ),
            0.001f,
        )
    }

    @Test
    fun `combines sleep timer and crossfade scalars safely`() {
        assertEquals(0.25f, TransitionFadeEngine.combinedPlayerVolume(0.5f, 0.5f), 0.001f)
        assertEquals(0.0f, TransitionFadeEngine.combinedPlayerVolume(-1.0f, 1.0f), 0.001f)
    }
}
