package com.amir.musicplayer.playback

import androidx.media3.common.PlaybackException
import com.amir.musicplayer.playback.PlaybackErrorSkipPolicy.ErrorAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackErrorSkipPolicyTest {
    @Test
    fun `unrecoverable file not found skips to next and requests library rescan`() {
        val policy = PlaybackErrorSkipPolicy()

        val action =
            policy.onPlayerError(
                errorCode = PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                hasNextMediaItem = true,
                trackId = 42L,
            )

        val skip = action as ErrorAction.SkipToNext
        assertEquals(42L, skip.skippedTrackId)
        assertTrue(skip.shouldRescanLibrary)
    }

    @Test
    fun `unrecoverable error on last track stops playback with unplayable notification`() {
        val policy = PlaybackErrorSkipPolicy()

        val action =
            policy.onPlayerError(
                errorCode = PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                hasNextMediaItem = false,
                trackId = 7L,
            )

        val stop = action as ErrorAction.StopWithUnplayableError
        assertEquals(7L, stop.skippedTrackId)
        assertFalse(stop.shouldRescanLibrary)
    }

    @Test
    fun `transient error retries current item before consecutive guard trips`() {
        val policy = PlaybackErrorSkipPolicy(maxConsecutiveErrors = 3)

        val first =
            policy.onPlayerError(
                errorCode = PlaybackException.ERROR_CODE_TIMEOUT,
                hasNextMediaItem = true,
                trackId = 1L,
            )
        val second =
            policy.onPlayerError(
                errorCode = PlaybackException.ERROR_CODE_TIMEOUT,
                hasNextMediaItem = true,
                trackId = 1L,
            )
        val third =
            policy.onPlayerError(
                errorCode = PlaybackException.ERROR_CODE_TIMEOUT,
                hasNextMediaItem = true,
                trackId = 1L,
            )

        assertEquals(ErrorAction.RetryCurrent, first)
        assertEquals(ErrorAction.RetryCurrent, second)
        assertEquals(ErrorAction.StopWithGenericError, third)
    }

    @Test
    fun `healthy playback resets consecutive error counter`() {
        val policy = PlaybackErrorSkipPolicy(maxConsecutiveErrors = 3)

        policy.onPlayerError(
            errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED,
            hasNextMediaItem = true,
            trackId = 10L,
        )
        policy.onPlayerError(
            errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            hasNextMediaItem = true,
            trackId = 11L,
        )

        policy.onPlaybackHealthy()

        val nextAction =
            policy.onPlayerError(
                errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED,
                hasNextMediaItem = true,
                trackId = 12L,
            )
        assertTrue(nextAction is ErrorAction.SkipToNext)
    }

    @Test
    fun `permission error stops immediately and resets consecutive counter without skipping`() {
        val policy = PlaybackErrorSkipPolicy(maxConsecutiveErrors = 3)

        policy.onPlayerError(
            errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED,
            hasNextMediaItem = true,
            trackId = 10L,
        )
        policy.onPlayerError(
            errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED,
            hasNextMediaItem = true,
            trackId = 11L,
        )

        val permissionAction =
            policy.onPlayerError(
                errorCode = PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
                hasNextMediaItem = true,
                trackId = 12L,
            )
        assertEquals(ErrorAction.StopWithPermissionError, permissionAction)

        // Subsequent transient error starts from a clean counter rather than tripping StopWithGenericError.
        val afterReset =
            policy.onPlayerError(
                errorCode = PlaybackException.ERROR_CODE_TIMEOUT,
                hasNextMediaItem = true,
                trackId = 13L,
            )
        assertEquals(ErrorAction.RetryCurrent, afterReset)
    }
}
