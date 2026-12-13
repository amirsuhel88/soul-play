package com.amir.musicplayer.playback

import android.os.SystemClock
import androidx.media3.common.PlaybackParameters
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
private const val SLEEP_TIMER_TICK_MS = 1_000L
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
        private val _sleepTimerState = MutableStateFlow<SleepTimerState>(SleepTimerState.Off)

        override val state: StateFlow<PlaybackState> = _state.asStateFlow()
        override val position: StateFlow<PositionState> = _position.asStateFlow()
        override val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()
        override val queue: StateFlow<List<Track>> = _queue.asStateFlow()
        override val errors: Flow<PlaybackError> = _errors.receiveAsFlow()
        override val sleepTimerState: StateFlow<SleepTimerState> = _sleepTimerState.asStateFlow()

        private var player: Player? = null
        private var connectJob: Job? = null
        private var tickJob: Job? = null
        private var sleepTimerTickJob: Job? = null
        private var pendingAction: ((Player) -> Unit)? = null
        private var activeError: PlaybackError? = null
        private var isApplyingQueueMutation: Boolean = false
        private val queueMachine = QueueStateMachine()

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

                override fun onPermissionDenied() {
                    activeError = PlaybackError.PermissionDenied
                    _state.value = _state.value.copy(error = PlaybackError.PermissionDenied)
                    _errors.trySend(PlaybackError.PermissionDenied)
                }

                override fun onQueueMetadataUpdated(
                    shuffleEnabled: Boolean,
                    originalTrackIds: List<Long>,
                ) {
                    val activePlayer = player ?: return
                    val activeTracks =
                        buildList(activePlayer.mediaItemCount) {
                            for (index in 0 until activePlayer.mediaItemCount) {
                                activePlayer.getMediaItemAt(index).toTrackOrNull()?.let(::add)
                            }
                        }
                    queueMachine.applyRestoredMetadata(
                        activeTracks = activeTracks,
                        shuffleEnabled = shuffleEnabled,
                        originalTrackIds = originalTrackIds,
                        currentIndex = activePlayer.currentMediaItemIndex,
                        repeatMode = activePlayer.repeatMode.toAppRepeatMode(),
                    )
                    _queue.value = activeTracks
                    publishAll(activePlayer)
                }

                override fun onSleepTimerChanged(state: SleepTimerState) {
                    applySleepTimerState(state)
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
                        publishQueue(player, syncMachineIfExternal = !isApplyingQueueMutation)
                    }
                    if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                        queueMachine.onPlayerIndexChanged(player.currentMediaItemIndex)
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
                runQueueMutation {
                    val snapshot = queueMachine.setQueue(tracks = tracks, startIndex = startIndex)
                    p.setMediaItems(
                        snapshot.activeQueue.map { it.toMediaItem() },
                        snapshot.currentIndex,
                        clampedStartMs,
                    )
                    p.prepare()
                    p.play()
                }
            }
        }

        override fun playNext(track: Track) {
            dispatchOrQueue { p ->
                runQueueMutation {
                    when (val mutation = queueMachine.playNext(track)) {
                        is QueueStateMachine.EnqueueMutation.ReplaceQueue -> {
                            activeError = null
                            p.setMediaItems(
                                mutation.tracks.map { it.toMediaItem() },
                                mutation.startIndex,
                                0L,
                            )
                            p.prepare()
                            p.play()
                        }
                        is QueueStateMachine.EnqueueMutation.InsertAt -> {
                            p.addMediaItem(mutation.index, mutation.track.toMediaItem())
                            publishQueue(p, syncMachineIfExternal = false)
                            publishAll(p)
                        }
                        is QueueStateMachine.EnqueueMutation.Append -> {
                            p.addMediaItem(mutation.track.toMediaItem())
                            publishQueue(p, syncMachineIfExternal = false)
                            publishAll(p)
                        }
                    }
                }
            }
        }

        override fun addToQueue(track: Track) {
            dispatchOrQueue { p ->
                runQueueMutation {
                    when (val mutation = queueMachine.addToQueue(track)) {
                        is QueueStateMachine.EnqueueMutation.ReplaceQueue -> {
                            activeError = null
                            p.setMediaItems(
                                mutation.tracks.map { it.toMediaItem() },
                                mutation.startIndex,
                                0L,
                            )
                            p.prepare()
                            p.play()
                        }
                        is QueueStateMachine.EnqueueMutation.InsertAt -> {
                            p.addMediaItem(mutation.index, mutation.track.toMediaItem())
                            publishQueue(p, syncMachineIfExternal = false)
                            publishAll(p)
                        }
                        is QueueStateMachine.EnqueueMutation.Append -> {
                            p.addMediaItem(mutation.track.toMediaItem())
                            publishQueue(p, syncMachineIfExternal = false)
                            publishAll(p)
                        }
                    }
                }
            }
        }

        override fun moveQueueItem(
            fromIndex: Int,
            toIndex: Int,
        ) {
            dispatchOrQueue { p ->
                runQueueMutation {
                    if (queueMachine.moveItem(fromIndex = fromIndex, toIndex = toIndex)) {
                        p.moveMediaItem(fromIndex, toIndex)
                        publishQueue(p, syncMachineIfExternal = false)
                        publishAll(p)
                    }
                }
            }
        }

        override fun removeQueueItem(index: Int) {
            dispatchOrQueue { p ->
                runQueueMutation {
                    if (queueMachine.removeItem(index)) {
                        p.removeMediaItem(index)
                        publishQueue(p, syncMachineIfExternal = false)
                        publishAll(p)
                    }
                }
            }
        }

        override fun reshuffleQueue() {
            dispatchOrQueue { p ->
                runQueueMutation {
                    val newTail = queueMachine.reshuffleUpcoming() ?: return@runQueueMutation
                    val currentIdx = queueMachine.state.currentIndex
                    if (currentIdx in 0 until p.mediaItemCount) {
                        p.replaceMediaItems(
                            currentIdx + 1,
                            p.mediaItemCount,
                            newTail.map { it.toMediaItem() },
                        )
                        publishQueue(p, syncMachineIfExternal = false)
                        publishAll(p)
                    }
                }
            }
        }

        override fun selectQueueIndex(index: Int) {
            dispatchOrQueue { p ->
                if (index !in 0 until p.mediaItemCount) return@dispatchOrQueue
                queueMachine.onPlayerIndexChanged(index)
                p.seekTo(index, 0L)
                if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) {
                    p.prepare()
                }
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
                queueMachine.onPlayerIndexChanged(p.currentMediaItemIndex)
                val targetIndex = queueMachine.resolveNextIndexForUserAction()
                if (targetIndex != null && targetIndex in 0 until p.mediaItemCount) {
                    queueMachine.onPlayerIndexChanged(targetIndex)
                    p.seekTo(targetIndex, 0L)
                }
            }
        }

        override fun previous() {
            dispatchOrQueue { p ->
                queueMachine.onPlayerIndexChanged(p.currentMediaItemIndex)
                when (val action = queueMachine.resolvePreviousActionForUserAction(p.currentPosition)) {
                    QueueStateMachine.PreviousAction.None -> Unit
                    QueueStateMachine.PreviousAction.RestartCurrent -> p.seekTo(0L)
                    is QueueStateMachine.PreviousAction.SeekToIndex -> {
                        if (action.index in 0 until p.mediaItemCount) {
                            queueMachine.onPlayerIndexChanged(action.index)
                            p.seekTo(action.index, 0L)
                        }
                    }
                }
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
                queueMachine.setRepeatMode(mode)
                p.repeatMode = mode.toPlayerRepeatMode()
                publishAll(p)
            }
        }

        override fun setShuffleEnabled(enabled: Boolean) {
            dispatchOrQueue { p ->
                runQueueMutation {
                    val transition = queueMachine.setShuffleEnabled(enabled)
                    if (transition is QueueStateMachine.ShuffleTransition.Updated) {
                        applyShuffledOrderKeepingCurrentPlaying(
                            player = p,
                            targetQueue = transition.activeQueue,
                            targetIndex = transition.currentIndex,
                        )
                        publishQueue(p, syncMachineIfExternal = false)
                    }
                    publishAll(p)
                }
            }
        }

        override fun setSleepTimer(target: SleepTimerTarget) {
            when (target) {
                is SleepTimerTarget.Countdown -> {
                    if (target.durationMs > 0L) {
                        dispatchOrQueue { connector.setSleepTimerCountdown(target.durationMs) }
                    }
                }
                SleepTimerTarget.EndOfTrack -> dispatchOrQueue { connector.setSleepTimerEndOfTrack() }
                SleepTimerTarget.Off -> dispatchOrQueue { connector.cancelSleepTimer() }
            }
        }

        override fun setPlaybackParameters(
            speed: Float,
            pitch: Float,
        ) {
            val safeSpeed = TransitionFadeEngine.clampPlaybackSpeed(speed)
            val safePitch = TransitionFadeEngine.clampPlaybackPitch(pitch)
            dispatchOrQueue { p ->
                p.playbackParameters = PlaybackParameters(safeSpeed, safePitch)
                publishAll(p)
            }
        }

        private fun applySleepTimerState(state: SleepTimerState) {
            sleepTimerTickJob?.cancel()
            sleepTimerTickJob = null
            _sleepTimerState.value = state
            if (state is SleepTimerState.Countdown) {
                sleepTimerTickJob =
                    scope.launch {
                        while (isActive) {
                            delay(SLEEP_TIMER_TICK_MS)
                            val remaining = (state.endAtElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                            if (remaining <= 0L) {
                                _sleepTimerState.value = SleepTimerState.Off
                                break
                            }
                            _sleepTimerState.value = state.copy(remainingMs = remaining)
                        }
                    }
            }
        }

        private inline fun runQueueMutation(block: () -> Unit) {
            isApplyingQueueMutation = true
            try {
                block()
                syncQueueMetadataToService()
            } finally {
                isApplyingQueueMutation = false
            }
        }

        private fun syncQueueMetadataToService() {
            val machineState = queueMachine.state
            connector.sendQueueMetadata(
                shuffleEnabled = machineState.shuffleEnabled,
                originalTrackIds = machineState.originalOrder.map { it.id },
            )
        }

        private fun applyShuffledOrderKeepingCurrentPlaying(
            player: Player,
            targetQueue: List<Track>,
            targetIndex: Int,
        ) {
            val newItems = targetQueue.map { it.toMediaItem() }
            val oldIndex = player.currentMediaItemIndex
            if (oldIndex !in 0 until player.mediaItemCount) {
                player.setMediaItems(newItems, targetIndex, 0L)
                return
            }
            if (oldIndex != 0) {
                player.moveMediaItem(oldIndex, 0)
            }
            if (player.mediaItemCount > 1) {
                player.removeMediaItems(1, player.mediaItemCount)
            }
            if (targetIndex > 0) {
                player.addMediaItems(0, newItems.subList(0, targetIndex))
            }
            if (targetIndex + 1 < newItems.size) {
                player.addMediaItems(targetIndex + 1, newItems.subList(targetIndex + 1, newItems.size))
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
                publishQueue(connected, syncMachineIfExternal = true)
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

        private fun publishQueue(
            p: Player,
            syncMachineIfExternal: Boolean = false,
        ) {
            val items =
                buildList(p.mediaItemCount) {
                    for (index in 0 until p.mediaItemCount) {
                        p.getMediaItemAt(index).toTrackOrNull()?.let(::add)
                    }
                }
            if (syncMachineIfExternal && items.map { it.id } != queueMachine.state.activeQueue.map { it.id }) {
                queueMachine.syncFromPlayer(
                    tracks = items,
                    currentIndex = p.currentMediaItemIndex,
                    repeatMode = p.repeatMode.toAppRepeatMode(),
                )
            }
            _queue.value = items
        }

        private fun publishAll(p: Player) {
            val mapped = p.toPlaybackState(error = activeError)
            queueMachine.setRepeatMode(mapped.repeatMode)
            queueMachine.onPlayerIndexChanged(mapped.currentIndex)
            val machineState = queueMachine.state
            _state.value =
                if (machineState.activeQueue.isNotEmpty()) {
                    mapped.copy(
                        shuffleEnabled = machineState.shuffleEnabled,
                        canSkipNext = queueMachine.canSkipNext(),
                        canSkipPrevious = queueMachine.canSkipPrevious(),
                    )
                } else {
                    mapped.copy(shuffleEnabled = machineState.shuffleEnabled)
                }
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
