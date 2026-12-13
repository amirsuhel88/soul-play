package com.amir.musicplayer.playback

import androidx.media3.common.PlaybackException

/**
 * Pure decision state machine for handling Media3 playback errors without infinite skip/retry loops.
 *
 * Consecutive failures increment [consecutiveErrors] up to [maxConsecutiveErrors]; once reached,
 * playback halts with [ErrorAction.StopWithGenericError]. Any healthy playback transition resets
 * the counter via [onPlaybackHealthy].
 */
class PlaybackErrorSkipPolicy(
    private val maxConsecutiveErrors: Int = DEFAULT_MAX_CONSECUTIVE_ERRORS,
) {
    private var consecutiveErrors: Int = 0

    /** Resets the consecutive error counter after playback becomes ready or starts producing audio. */
    fun onPlaybackHealthy() {
        consecutiveErrors = 0
    }

    /** Evaluates [errorCode] for [trackId] and returns the recovery action the service should execute. */
    fun onPlayerError(
        errorCode: Int,
        hasNextMediaItem: Boolean,
        trackId: Long?,
    ): ErrorAction {
        consecutiveErrors += 1
        val isUnrecoverableItemError = errorCode in UNRECOVERABLE_ITEM_ERROR_CODES

        return when {
            errorCode == PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> {
                consecutiveErrors = 0
                ErrorAction.StopWithPermissionError
            }
            consecutiveErrors >= maxConsecutiveErrors -> {
                consecutiveErrors = 0
                ErrorAction.StopWithGenericError
            }
            isUnrecoverableItemError -> {
                val shouldRescan = errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND
                if (hasNextMediaItem) {
                    ErrorAction.SkipToNext(
                        skippedTrackId = trackId,
                        shouldRescanLibrary = shouldRescan,
                    )
                } else {
                    consecutiveErrors = 0
                    ErrorAction.StopWithUnplayableError(
                        skippedTrackId = trackId,
                        shouldRescanLibrary = shouldRescan,
                    )
                }
            }
            else -> ErrorAction.RetryCurrent
        }
    }

    /** Recovery instruction returned by [PlaybackErrorSkipPolicy.onPlayerError]. */
    sealed interface ErrorAction {
        /** Skip the corrupt or missing item and immediately prepare/play the next queue entry. */
        data class SkipToNext(
            val skippedTrackId: Long?,
            val shouldRescanLibrary: Boolean,
        ) : ErrorAction

        /** Current item was the final item and unplayable; stop playback and notify the UI. */
        data class StopWithUnplayableError(
            val skippedTrackId: Long?,
            val shouldRescanLibrary: Boolean,
        ) : ErrorAction

        /** Storage permission was revoked; stop playback and prompt the user to re-grant access. */
        data object StopWithPermissionError : ErrorAction

        /** Transient failure on the current item; re-prepare and retry playback. */
        data object RetryCurrent : ErrorAction

        /** Consecutive error guard tripped; stop playback and surface a generic error. */
        data object StopWithGenericError : ErrorAction
    }

    companion object {
        const val DEFAULT_MAX_CONSECUTIVE_ERRORS = 3

        private val UNRECOVERABLE_ITEM_ERROR_CODES =
            setOf(
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            )
    }
}
