package com.amir.musicplayer.playback

import androidx.media3.common.Player
import com.amir.musicplayer.di.MainApplicationScope
import com.amir.musicplayer.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

private const val POSITION_TICK_MS = 250L
private const val RECONNECT_DELAY_MS = 500L

/**
 * [PlayerController] backed by Media3's [androidx.media3.session.MediaController].
 *
 * All [Player] interactions run on [scope] (`Dispatchers.Main.immediate`) to satisfy Media3's
 * application-looper requirement. Position updates are emitted on a dedicated flow only while playing.
 */
@Singleton
class MediaControllerPlayerController
    @Inject
    constructor(
        private val connector: MediaPlayerConnector,
        @param:MainApplicationScope private val scope: CoroutineScope,
    ) : PlayerController {
        private val _state = MutableStateFlow(PlaybackState())
        private val _position = MutableStateFlow(PositionState())
        private val _currentTrack = MutableStateFlow<Track?>(null)
        private val _queue = MutableStateFlow<List<Track>>(emptyList())
        private val _errors = Channel<PlaybackError>(Channel.BUFFERED)

        override val state: StateFlow<PlaybackState> = _state.asStateFlow()
        override val position: StateFlow<PositionState> = _position.asStateFlow()
        override val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()
        override val queue: StateFlow<List<Track>> = _queue.asStateFlow()
        override val errors: Flow<PlaybackError> = _errors.receiveAsFlow()

        private var player: Player? = null
        private var connectJob: Job? = null
        private var tickJob: Job? = null
        private var pendingAction: ((Player) -> Unit)? = null
        private var activeError: PlaybackError? = null

        private val sessionCallbacks =
            object : PlayerSessionCallbacks {
                override fun onDisconnected() {
                    handleDisconnected()
                }

                override fun onTrackSkipped(trackId: Long?) {
                    _errors.trySend(PlaybackError.TrackUnplayable(trackId))
                }

                override fun onPlaybackFailed() {
                    activeError = PlaybackError.Generic
                    _state.value = _state.value.copy(error = PlaybackError.Generic)
                    _errors.trySend(PlaybackError.Generic)
                }
            }

        private val playerListener =
            object : Player.Listener {
                override fun onEvents(
                    player: Player,
                    events: Player.Events,
                ) {
                    val stateChanged =
                        events.containsAny(
                            Player.EVENT_PLAYBACK_STATE_CHANGED,
                            Player.EVENT_PLAY_WHEN_READY_CHANGED,
                            Player.EVENT_IS_PLAYING_CHANGED,
                            Player.EVENT_MEDIA_ITEM_TRANSITION,
                            Player.EVENT_TIMELINE_CHANGED,
                            Player.EVENT_REPEAT_MODE_CHANGED,
                            Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                            Player.EVENT_AVAILABLE_COMMANDS_CHANGED,
                        )
                    if (events.contains(Player.EVENT_TIMELINE_CHANGED)) {
                        publishQueue(player)
                    }
                    if (stateChanged) {
                        if (player.isPlaying || player.playbackState == Player.STATE_READY) {
                            activeError = null
                        }
                        publishAll(player)
                    } else if (events.contains(Player.EVENT_POSITION_DISCONTINUITY)) {
                        publishPosition(player)
                    }
                }
            }

        init {
            scheduleConnect(delayMs = 0L)
        }

        override fun play(
            tracks: List<Track>,
            startIndex: Int,
            startPositionMs: Long,
        ) {
            if (tracks.isEmpty() || startIndex !in tracks.indices) return
            val clampedStartMs = startPositionMs.coerceAtLeast(0L)
            dispatchOrQueue { p ->
                activeError = null
                p.setMediaItems(tracks.map { it.toMediaItem() }, startIndex, clampedStartMs)
                p.prepare()
                p.play()
            }
        }

        override fun togglePlayPause() {
            dispatchOrQueue { p ->
                if (p.mediaItemCount == 0) return@dispatchOrQueue
                when {
                    p.isPlaying -> p.pause()
                    p.playbackState == Player.STATE_ENDED -> {
                        activeError = null
                        p.seekTo(0, 0L)
                        p.play()
                    }
                    p.playbackState == Player.STATE_IDLE -> {
                        activeError = null
                        p.prepare()
                        p.play()
                    }
                    else -> p.play()
                }
            }
        }

        override fun next() {
            dispatchOrQueue { p ->
                if (p.hasNextMediaItem()) {
                    p.seekToNextMediaItem()
                }
            }
        }

        override fun previous() {
            dispatchOrQueue { p ->
                p.seekToPrevious()
            }
        }

        override fun seekTo(positionMs: Long) {
            dispatchOrQueue { p ->
                val duration = p.duration
                val target =
                    if (duration > 0L) {
                        positionMs.coerceIn(0L, duration)
                    } else {
                        0L
                    }
                p.seekTo(target)
                publishPosition(p)
            }
        }

        override fun setRepeatMode(mode: RepeatMode) {
            dispatchOrQueue { p ->
                p.repeatMode = mode.toPlayerRepeatMode()
            }
        }

        override fun setShuffleEnabled(enabled: Boolean) {
            dispatchOrQueue { p ->
                p.shuffleModeEnabled = enabled
            }
        }

        private fun dispatchOrQueue(action: (Player) -> Unit) {
            val activePlayer = player
            if (activePlayer != null) {
                action(activePlayer)
            } else {
                pendingAction = action
                if (connectJob?.isActive != true) {
                    scheduleConnect(delayMs = 0L)
                }
            }
        }

        private fun scheduleConnect(delayMs: Long) {
            if (connectJob?.isActive == true) return
            connectJob =
                scope.launch {
                    if (delayMs > 0L) {
                        delay(delayMs)
                    }
                    connectInternal()
                }
        }

        private suspend fun connectInternal() {
            try {
                val connected = connector.connect(sessionCallbacks)
                connected.addListener(playerListener)
                player = connected
                publishQueue(connected)
                publishAll(connected)
                val queued = pendingAction
                pendingAction = null
                queued?.invoke(connected)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                Timber.w(error, "Failed to connect MediaController; retrying")
                scheduleConnect(delayMs = RECONNECT_DELAY_MS)
            }
        }

        private fun handleDisconnected() {
            player?.removeListener(playerListener)
            player = null
            tickJob?.cancel()
            tickJob = null
            _state.value =
                _state.value.copy(
                    status = PlaybackState.Status.Idle,
                    isPlaying = false,
                    playWhenReady = false,
                )
            scheduleConnect(delayMs = RECONNECT_DELAY_MS)
        }

        private fun publishQueue(p: Player) {
            val items =
                buildList(p.mediaItemCount) {
                    for (index in 0 until p.mediaItemCount) {
                        p.getMediaItemAt(index).toTrackOrNull()?.let(::add)
                    }
                }
            _queue.value = items
        }

        private fun publishAll(p: Player) {
            _state.value = p.toPlaybackState(error = activeError)
            _currentTrack.value = p.currentMediaItem?.toTrackOrNull()
            publishPosition(p)
            tickJob?.cancel()
            tickJob =
                if (p.isPlaying) {
                    scope.launch {
                        while (isActive) {
                            delay(POSITION_TICK_MS)
                            publishPosition(p)
                        }
                    }
                } else {
                    null
                }
        }

        private fun publishPosition(p: Player) {
            _position.value = p.toPositionState()
        }
    }
