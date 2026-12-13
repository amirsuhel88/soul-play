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
    const val ACTION_PERMISSION_DENIED = "com.amir.musicplayer.action.PERMISSION_DENIED"
    const val ACTION_TOGGLE_FAVORITE = "com.amir.musicplayer.action.TOGGLE_FAVORITE"
    const val ACTION_SYNC_QUEUE_METADATA = "com.amir.musicplayer.action.SYNC_QUEUE_METADATA"
    const val EXTRA_TRACK_ID = "com.amir.musicplayer.extra.TRACK_ID"
    const val EXTRA_OPEN_NOW_PLAYING = "com.amir.musicplayer.extra.OPEN_NOW_PLAYING"
    const val EXTRA_SHUFFLE_ENABLED = "com.amir.musicplayer.extra.SHUFFLE_ENABLED"
    const val EXTRA_ORIGINAL_TRACK_IDS = "com.amir.musicplayer.extra.ORIGINAL_TRACK_IDS"

    val TOGGLE_FAVORITE_COMMAND: SessionCommand = SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY)
    val SYNC_QUEUE_METADATA_COMMAND: SessionCommand = SessionCommand(ACTION_SYNC_QUEUE_METADATA, Bundle.EMPTY)

    /** Serializes queue shuffle state and unshuffled track ID order into a session extras [Bundle]. */
    fun buildQueueMetadataBundle(
        shuffleEnabled: Boolean,
        originalTrackIds: List<Long>,
    ): Bundle =
        Bundle().apply {
            putBoolean(EXTRA_SHUFFLE_ENABLED, shuffleEnabled)
            putLongArray(EXTRA_ORIGINAL_TRACK_IDS, originalTrackIds.toLongArray())
        }

    /** Extracts `(shuffleEnabled, originalTrackIds)` from a session extras [Bundle]. */
    fun parseQueueMetadataBundle(bundle: Bundle?): Pair<Boolean, List<Long>> {
        val shuffleEnabled = bundle?.getBoolean(EXTRA_SHUFFLE_ENABLED, false) ?: false
        val originalIds = bundle?.getLongArray(EXTRA_ORIGINAL_TRACK_IDS)?.toList().orEmpty()
        return shuffleEnabled to originalIds
    }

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
