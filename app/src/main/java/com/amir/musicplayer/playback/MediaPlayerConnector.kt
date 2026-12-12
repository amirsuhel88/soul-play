package com.amir.musicplayer.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.guava.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Session-level callbacks delivered from the connected media session to [MediaControllerPlayerController].
 */
interface PlayerSessionCallbacks {
    /** Invoked when the controller disconnects from [PlaybackService]. */
    fun onDisconnected()

    /** Invoked when [PlaybackService] automatically skipped an unplayable track. */
    fun onTrackSkipped(trackId: Long?)

    /** Invoked when [PlaybackService] halted playback after consecutive errors. */
    fun onPlaybackFailed()
}

/**
 * Abstraction for establishing a [Player] connection (production [MediaController] or test fake).
 */
interface MediaPlayerConnector {
    suspend fun connect(callbacks: PlayerSessionCallbacks): Player
}

/**
 * Production [MediaPlayerConnector] connecting to [PlaybackService] via Media3 [MediaController].
 */
@Singleton
class AndroidMediaControllerConnector
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : MediaPlayerConnector {
        override suspend fun connect(callbacks: PlayerSessionCallbacks): Player {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val listener =
                object : MediaController.Listener {
                    override fun onDisconnected(controller: MediaController) {
                        callbacks.onDisconnected()
                    }

                    override fun onCustomCommand(
                        controller: MediaController,
                        command: SessionCommand,
                        args: Bundle,
                    ): ListenableFuture<SessionResult> =
                        when (command.customAction) {
                            PlaybackSessionCommands.ACTION_TRACK_SKIPPED -> {
                                val rawId =
                                    args.getLong(
                                        PlaybackSessionCommands.EXTRA_TRACK_ID,
                                        C.INDEX_UNSET.toLong(),
                                    )
                                callbacks.onTrackSkipped(rawId.takeIf { it > 0L })
                                Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                            }
                            PlaybackSessionCommands.ACTION_PLAYBACK_FAILED -> {
                                callbacks.onPlaybackFailed()
                                Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                            }
                            else -> super.onCustomCommand(controller, command, args)
                        }
                }
            return MediaController
                .Builder(context, token)
                .setListener(listener)
                .buildAsync()
                .await()
        }
    }
