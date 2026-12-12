package com.amir.musicplayer.playback

import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackServiceLifecyclePolicyTest {
    @Test
    fun `stops on task removed when player is missing, paused, or queue is empty`() {
        assertTrue(
            PlaybackServiceLifecyclePolicy.shouldStopOnTaskRemoved(
                hasPlayer = false,
                playWhenReady = true,
                mediaItemCount = 3,
            ),
        )
        assertTrue(
            PlaybackServiceLifecyclePolicy.shouldStopOnTaskRemoved(
                hasPlayer = true,
                playWhenReady = false,
                mediaItemCount = 3,
            ),
        )
        assertTrue(
            PlaybackServiceLifecyclePolicy.shouldStopOnTaskRemoved(
                hasPlayer = true,
                playWhenReady = true,
                mediaItemCount = 0,
            ),
        )
    }

    @Test
    fun `keeps running on task removed when actively playing non-empty queue`() {
        assertFalse(
            PlaybackServiceLifecyclePolicy.shouldStopOnTaskRemoved(
                hasPlayer = true,
                playWhenReady = true,
                mediaItemCount = 2,
            ),
        )
    }

    @Test
    fun `stops on playback ended only when repeat is off`() {
        assertTrue(
            PlaybackServiceLifecyclePolicy.shouldStopOnPlaybackEnded(
                playbackState = Player.STATE_ENDED,
                repeatMode = Player.REPEAT_MODE_OFF,
            ),
        )
        assertFalse(
            PlaybackServiceLifecyclePolicy.shouldStopOnPlaybackEnded(
                playbackState = Player.STATE_ENDED,
                repeatMode = Player.REPEAT_MODE_ALL,
            ),
        )
        assertFalse(
            PlaybackServiceLifecyclePolicy.shouldStopOnPlaybackEnded(
                playbackState = Player.STATE_ENDED,
                repeatMode = Player.REPEAT_MODE_ONE,
            ),
        )
        assertFalse(
            PlaybackServiceLifecyclePolicy.shouldStopOnPlaybackEnded(
                playbackState = Player.STATE_READY,
                repeatMode = Player.REPEAT_MODE_OFF,
            ),
        )
    }
}
