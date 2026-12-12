package com.amir.musicplayer.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.amir.musicplayer.testing.FakeJvmPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackStateMapperTest {
    @Test
    fun `maps all player statuses repeat modes and shuffle states`() {
        val fake = FakeJvmPlayer()
        fake.setQueue(
            mediaItems =
                listOf(
                    MediaItem.Builder().setMediaId("1").build(),
                    MediaItem.Builder().setMediaId("2").build(),
                    MediaItem.Builder().setMediaId("3").build(),
                ),
            startIndex = 1,
        )

        val statusMappings =
            listOf(
                Player.STATE_IDLE to PlaybackState.Status.Idle,
                Player.STATE_BUFFERING to PlaybackState.Status.Buffering,
                Player.STATE_READY to PlaybackState.Status.Ready,
                Player.STATE_ENDED to PlaybackState.Status.Ended,
            )

        val repeatMappings =
            listOf(
                Player.REPEAT_MODE_OFF to RepeatMode.Off,
                Player.REPEAT_MODE_ONE to RepeatMode.One,
                Player.REPEAT_MODE_ALL to RepeatMode.All,
            )

        statusMappings.forEach { (playerStatus, expectedStatus) ->
            repeatMappings.forEach { (playerRepeat, expectedRepeat) ->
                listOf(false, true).forEach { shuffle ->
                    fake.playbackStateValue = playerStatus
                    fake.repeatModeValue = playerRepeat
                    fake.shuffleModeEnabledValue = shuffle
                    fake.isPlayingValue = playerStatus == Player.STATE_READY
                    fake.playWhenReadyValue = shuffle

                    val mapped = fake.player.toPlaybackState()
                    assertEquals(expectedStatus, mapped.status)
                    assertEquals(expectedRepeat, mapped.repeatMode)
                    assertEquals(shuffle, mapped.shuffleEnabled)
                    assertEquals(1, mapped.currentIndex)
                    assertEquals(3, mapped.queueSize)
                    assertTrue(mapped.canSkipNext)
                    assertTrue(mapped.canSkipPrevious)
                }
            }
        }
    }

    @Test
    fun `empty queue reports unset index and disabled skip capabilities`() {
        val fake = FakeJvmPlayer()

        val mapped = fake.player.toPlaybackState(error = PlaybackError.Generic)

        assertEquals(C.INDEX_UNSET, mapped.currentIndex)
        assertEquals(0, mapped.queueSize)
        assertFalse(mapped.canSkipNext)
        assertFalse(mapped.canSkipPrevious)
        assertEquals(PlaybackError.Generic, mapped.error)
    }

    @Test
    fun `repeat mode round-trips between app enum and media3 constants`() {
        RepeatMode.entries.forEach { mode ->
            assertEquals(mode, mode.toPlayerRepeatMode().toAppRepeatMode())
        }
    }

    @Test
    fun `position state clamps negative positions and unset duration to zero`() {
        val fake = FakeJvmPlayer()
        fake.currentPositionValue = -250L
        fake.bufferedPositionValue = -10L
        fake.durationValue = C.TIME_UNSET

        val unsetPosition = fake.player.toPositionState()
        assertEquals(PositionState(positionMs = 0L, bufferedMs = 0L, durationMs = 0L), unsetPosition)

        fake.currentPositionValue = 12_345L
        fake.bufferedPositionValue = 20_000L
        fake.durationValue = 180_000L

        val knownPosition = fake.player.toPositionState()
        assertEquals(
            PositionState(positionMs = 12_345L, bufferedMs = 20_000L, durationMs = 180_000L),
            knownPosition,
        )
    }
}
