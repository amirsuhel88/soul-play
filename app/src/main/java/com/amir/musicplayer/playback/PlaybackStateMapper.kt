package com.amir.musicplayer.playback

import androidx.media3.common.C
import androidx.media3.common.Player

/**
 * Converts a Media3 [Player] snapshot into an immutable [PlaybackState].
 */
fun Player.toPlaybackState(error: PlaybackError? = null): PlaybackState {
    val queueSize = mediaItemCount
    val index =
        if (queueSize > 0 && currentMediaItemIndex in 0 until queueSize) {
            currentMediaItemIndex
        } else {
            C.INDEX_UNSET
        }

    return PlaybackState(
        status = playbackState.toAppPlaybackStatus(),
        isPlaying = isPlaying,
        playWhenReady = playWhenReady,
        currentIndex = index,
        queueSize = queueSize,
        repeatMode = repeatMode.toAppRepeatMode(),
        shuffleEnabled = shuffleModeEnabled,
        canSkipNext = hasNextMediaItem(),
        canSkipPrevious =
            hasPreviousMediaItem() ||
                (queueSize > 0 && isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS)),
        playbackSpeed = playbackParameters.speed,
        playbackPitch = playbackParameters.pitch,
        error = error,
    )
}

/**
 * Converts a Media3 [Player] timing snapshot into an immutable [PositionState].
 */
fun Player.toPositionState(): PositionState =
    PositionState(
        positionMs = currentPosition.coerceAtLeast(0L),
        bufferedMs = bufferedPosition.coerceAtLeast(0L),
        durationMs = if (duration == C.TIME_UNSET || duration < 0L) 0L else duration,
    )

/** Maps a Media3 `Player.STATE_*` integer to [PlaybackState.Status]. */
fun Int.toAppPlaybackStatus(): PlaybackState.Status =
    when (this) {
        Player.STATE_IDLE -> PlaybackState.Status.Idle
        Player.STATE_BUFFERING -> PlaybackState.Status.Buffering
        Player.STATE_READY -> PlaybackState.Status.Ready
        Player.STATE_ENDED -> PlaybackState.Status.Ended
        else -> PlaybackState.Status.Idle
    }

/** Maps a Media3 `Player.REPEAT_MODE_*` integer to [RepeatMode]. */
fun Int.toAppRepeatMode(): RepeatMode =
    when (this) {
        Player.REPEAT_MODE_ONE -> RepeatMode.One
        Player.REPEAT_MODE_ALL -> RepeatMode.All
        else -> RepeatMode.Off
    }

/** Maps an app [RepeatMode] to the corresponding Media3 `Player.REPEAT_MODE_*` constant. */
fun RepeatMode.toPlayerRepeatMode(): Int =
    when (this) {
        RepeatMode.Off -> Player.REPEAT_MODE_OFF
        RepeatMode.One -> Player.REPEAT_MODE_ONE
        RepeatMode.All -> Player.REPEAT_MODE_ALL
    }
