package com.amir.musicplayer.playback

import android.content.Context
import android.os.Bundle
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import com.amir.musicplayer.R

/**
 * Session command definitions and helper builders shared between [PlaybackService] and controllers.
 */
object PlaybackSessionCommands {
    const val ACTION_TRACK_SKIPPED = "com.amir.musicplayer.action.TRACK_SKIPPED"
    const val ACTION_PLAYBACK_FAILED = "com.amir.musicplayer.action.PLAYBACK_FAILED"
    const val ACTION_TOGGLE_FAVORITE = "com.amir.musicplayer.action.TOGGLE_FAVORITE"
    const val EXTRA_TRACK_ID = "com.amir.musicplayer.extra.TRACK_ID"
    const val EXTRA_OPEN_NOW_PLAYING = "com.amir.musicplayer.extra.OPEN_NOW_PLAYING"

    val TOGGLE_FAVORITE_COMMAND: SessionCommand = SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY)

    /** Builds the favorite toggle [CommandButton] reflecting [isFavorite]. */
    fun buildFavoriteButton(
        context: Context,
        isFavorite: Boolean,
    ): CommandButton {
        val icon =
            if (isFavorite) {
                CommandButton.ICON_HEART_FILLED
            } else {
                CommandButton.ICON_HEART_UNFILLED
            }
        val labelRes =
            if (isFavorite) {
                R.string.playback_favorite_remove
            } else {
                R.string.playback_favorite_add
            }
        return CommandButton
            .Builder(icon)
            .setDisplayName(context.getString(labelRes))
            .setSessionCommand(TOGGLE_FAVORITE_COMMAND)
            .build()
    }
}
