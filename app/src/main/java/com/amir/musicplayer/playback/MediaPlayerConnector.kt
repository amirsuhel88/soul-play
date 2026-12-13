package com.amir.musicplayer.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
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

    /** Invoked when [PlaybackService] halted playback because storage permission was revoked. */
    fun onPermissionDenied() = Unit

    /** Invoked when [PlaybackService] publishes restored or updated shuffle/original-order metadata. */
    fun onQueueMetadataUpdated(
        shuffleEnabled: Boolean,
        originalTrackIds: List<Long>,
    ) = Unit

    /** Invoked when [PlaybackService] updates the active sleep timer state. */
    fun onSleepTimerChanged(state: SleepTimerState) = Unit
}

/**
 * Abstraction for establishing a [Player] connection (production [MediaController] or test fake).
 */
interface MediaPlayerConnector {
    suspend fun connect(callbacks: PlayerSessionCallbacks): Player

    /** Pushes updated shuffle and original queue order metadata to the connected session. */
    fun sendQueueMetadata(
        shuffleEnabled: Boolean,
        originalTrackIds: List<Long>,
    ) = Unit

    /** Schedules a countdown sleep timer for [durationMs] in [PlaybackService]. */
    fun setSleepTimerCountdown(durationMs: Long) = Unit

    /** Schedules an end-of-track sleep timer in [PlaybackService]. */
    fun setSleepTimerEndOfTrack() = Unit

    /** Cancels any active sleep timer in [PlaybackService]. */
    fun cancelSleepTimer() = Unit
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
        @Volatile
        private var activeController: MediaController? = null

        override suspend fun connect(callbacks: PlayerSessionCallbacks): Player {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val listener =
                object : MediaController.Listener {
                    override fun onDisconnected(controller: MediaController) {
                        if (activeController === controller) {
                            activeController = null
                        }
                        callbacks.onDisconnected()
                    }

                    override fun onExtrasChanged(
                        controller: MediaController,
                        extras: Bundle,
                    ) {
                        val (shuffleEnabled, originalIds) =
                            PlaybackSessionCommands.parseQueueMetadataBundle(extras)
                        callbacks.onQueueMetadataUpdated(shuffleEnabled, originalIds)
                        callbacks.onSleepTimerChanged(
                            PlaybackSessionCommands.parseSleepTimerBundle(
                                bundle = extras,
                                nowElapsedMs = SystemClock.elapsedRealtime(),
                            ),
                        )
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
                            PlaybackSessionCommands.ACTION_PERMISSION_DENIED -> {
                                callbacks.onPermissionDenied()
                                Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                            }
                            else -> super.onCustomCommand(controller, command, args)
                        }
                }
            val controller =
                MediaController
                    .Builder(context, token)
                    .setListener(listener)
                    .buildAsync()
                    .await()
            activeController = controller
            val (shuffleEnabled, originalIds) =
                PlaybackSessionCommands.parseQueueMetadataBundle(controller.sessionExtras)
            if (shuffleEnabled || originalIds.isNotEmpty()) {
                callbacks.onQueueMetadataUpdated(shuffleEnabled, originalIds)
            }
            callbacks.onSleepTimerChanged(
                PlaybackSessionCommands.parseSleepTimerBundle(
                    bundle = controller.sessionExtras,
                    nowElapsedMs = SystemClock.elapsedRealtime(),
                ),
            )
            return controller
        }

        override fun sendQueueMetadata(
            shuffleEnabled: Boolean,
            originalTrackIds: List<Long>,
        ) {
            val controller = activeController ?: return
            controller.sendCustomCommand(
                PlaybackSessionCommands.SYNC_QUEUE_METADATA_COMMAND,
                PlaybackSessionCommands.buildQueueMetadataBundle(shuffleEnabled, originalTrackIds),
            )
        }

        override fun setSleepTimerCountdown(durationMs: Long) {
            val controller = activeController ?: return
            controller.sendCustomCommand(
                PlaybackSessionCommands.SET_SLEEP_TIMER_COMMAND,
                Bundle().apply {
                    putInt(
                        PlaybackSessionCommands.EXTRA_SLEEP_TIMER_MODE,
                        PlaybackSessionCommands.SLEEP_MODE_COUNTDOWN,
                    )
                    putLong(PlaybackSessionCommands.EXTRA_SLEEP_TIMER_TOTAL_MS, durationMs)
                },
            )
        }

        override fun setSleepTimerEndOfTrack() {
            val controller = activeController ?: return
            controller.sendCustomCommand(
                PlaybackSessionCommands.SET_SLEEP_TIMER_COMMAND,
                Bundle().apply {
                    putInt(
                        PlaybackSessionCommands.EXTRA_SLEEP_TIMER_MODE,
                        PlaybackSessionCommands.SLEEP_MODE_END_OF_TRACK,
                    )
                },
            )
        }

        override fun cancelSleepTimer() {
            val controller = activeController ?: return
            controller.sendCustomCommand(
                PlaybackSessionCommands.CANCEL_SLEEP_TIMER_COMMAND,
                Bundle.EMPTY,
            )
        }
    }
