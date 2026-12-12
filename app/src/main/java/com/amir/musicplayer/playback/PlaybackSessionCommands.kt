package com.amir.musicplayer.playback

/**
 * Internal session command constants broadcast from [PlaybackService] to connected controllers.
 */
object PlaybackSessionCommands {
    const val ACTION_TRACK_SKIPPED = "com.amir.musicplayer.action.TRACK_SKIPPED"
    const val ACTION_PLAYBACK_FAILED = "com.amir.musicplayer.action.PLAYBACK_FAILED"
    const val EXTRA_TRACK_ID = "com.amir.musicplayer.extra.TRACK_ID"
}
