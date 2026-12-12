package com.amir.musicplayer.playback

import androidx.media3.common.Player

/**
 * Pure lifecycle rules governing when [PlaybackService] stays alive vs. stops itself.
 */
object PlaybackServiceLifecyclePolicy {
    /**
     * Keeps the service alive across task removal only when playback is actively running or
     * requested with a non-empty queue.
     */
    fun shouldStopOnTaskRemoved(
        hasPlayer: Boolean,
        playWhenReady: Boolean,
        mediaItemCount: Int,
    ): Boolean = !hasPlayer || !playWhenReady || mediaItemCount == 0

    /**
     * Stops the service when the queue reaches [Player.STATE_ENDED] and repeat is off.
     */
    fun shouldStopOnPlaybackEnded(
        playbackState: Int,
        repeatMode: Int,
    ): Boolean = playbackState == Player.STATE_ENDED && repeatMode == Player.REPEAT_MODE_OFF
}
