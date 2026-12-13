package com.amir.musicplayer.testing

import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.playback.PlaybackError
import com.amir.musicplayer.playback.PlaybackState
import com.amir.musicplayer.playback.PlayerController
import com.amir.musicplayer.playback.PositionState
import com.amir.musicplayer.playback.RepeatMode
import com.amir.musicplayer.playback.SleepTimerState
import com.amir.musicplayer.playback.SleepTimerTarget
import com.amir.musicplayer.playback.TransitionFadeEngine
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

class FakePlayerController : PlayerController {
    val stateFlow = MutableStateFlow(PlaybackState())
    val positionFlow = MutableStateFlow(PositionState())
    val currentTrackFlow = MutableStateFlow<Track?>(null)
    val queueFlow = MutableStateFlow<List<Track>>(emptyList())
    val sleepTimerStateFlow = MutableStateFlow<SleepTimerState>(SleepTimerState.Off)
    private val errorChannel = Channel<PlaybackError>(Channel.BUFFERED)

    override val state: StateFlow<PlaybackState> = stateFlow.asStateFlow()
    override val position: StateFlow<PositionState> = positionFlow.asStateFlow()
    override val currentTrack: StateFlow<Track?> = currentTrackFlow.asStateFlow()
    override val queue: StateFlow<List<Track>> = queueFlow.asStateFlow()
    override val errors: Flow<PlaybackError> = errorChannel.receiveAsFlow()
    override val sleepTimerState: StateFlow<SleepTimerState> = sleepTimerStateFlow.asStateFlow()

    var lastPlayTracks: List<Track>? = null
        private set
    var lastPlayIndex: Int? = null
        private set
    var lastPlayPositionMs: Long? = null
        private set
    var togglePlayPauseCalls: Int = 0
        private set
    var nextCalls: Int = 0
        private set
    var previousCalls: Int = 0
        private set
    var lastSeekMs: Long? = null
        private set
    var lastRepeatMode: RepeatMode? = null
        private set
    var lastShuffleEnabled: Boolean? = null
        private set
    var playNextTracks: MutableList<Track> = mutableListOf()
        private set
    var addedToQueueTracks: MutableList<Track> = mutableListOf()
        private set
    var lastMovedIndices: Pair<Int, Int>? = null
        private set
    var lastRemovedIndex: Int? = null
        private set
    var reshuffleCalls: Int = 0
        private set
    var lastSelectedQueueIndex: Int? = null
        private set
    var lastSleepTimerDurationMs: Long? = null
        private set
    var cancelSleepTimerCalls: Int = 0
        private set
    var lastPlaybackParameters: Pair<Float, Float>? = null
        private set

    fun emitError(error: PlaybackError) {
        errorChannel.trySend(error)
    }

    override fun play(
        tracks: List<Track>,
        startIndex: Int,
        startPositionMs: Long,
    ) {
        lastPlayTracks = tracks
        lastPlayIndex = startIndex
        lastPlayPositionMs = startPositionMs
        queueFlow.value = tracks
        currentTrackFlow.value = tracks.getOrNull(startIndex)
        stateFlow.value =
            stateFlow.value.copy(
                status = PlaybackState.Status.Ready,
                isPlaying = true,
                playWhenReady = true,
                currentIndex = startIndex,
                queueSize = tracks.size,
            )
    }

    override fun togglePlayPause() {
        togglePlayPauseCalls += 1
        val nextPlaying = !stateFlow.value.playWhenReady
        stateFlow.value =
            stateFlow.value.copy(
                isPlaying = nextPlaying,
                playWhenReady = nextPlaying,
            )
    }

    override fun next() {
        nextCalls += 1
    }

    override fun previous() {
        previousCalls += 1
    }

    override fun seekTo(positionMs: Long) {
        lastSeekMs = positionMs
        positionFlow.value = positionFlow.value.copy(positionMs = positionMs)
    }

    override fun setRepeatMode(mode: RepeatMode) {
        lastRepeatMode = mode
        stateFlow.value = stateFlow.value.copy(repeatMode = mode)
    }

    override fun setShuffleEnabled(enabled: Boolean) {
        lastShuffleEnabled = enabled
        stateFlow.value = stateFlow.value.copy(shuffleEnabled = enabled)
    }

    override fun playNext(track: Track) {
        playNextTracks += track
        val current = queueFlow.value.toMutableList()
        if (current.isEmpty()) {
            play(listOf(track), startIndex = 0)
        } else {
            val insertAt = (stateFlow.value.currentIndex + 1).coerceIn(0, current.size)
            current.add(insertAt, track)
            queueFlow.value = current
            stateFlow.value = stateFlow.value.copy(queueSize = current.size)
        }
    }

    override fun addToQueue(track: Track) {
        addedToQueueTracks += track
        val current = queueFlow.value.toMutableList()
        if (current.isEmpty()) {
            play(listOf(track), startIndex = 0)
        } else {
            current.add(track)
            queueFlow.value = current
            stateFlow.value = stateFlow.value.copy(queueSize = current.size)
        }
    }

    override fun moveQueueItem(
        fromIndex: Int,
        toIndex: Int,
    ) {
        lastMovedIndices = fromIndex to toIndex
        val current = queueFlow.value.toMutableList()
        if (fromIndex in current.indices && toIndex in current.indices && fromIndex != toIndex) {
            val moved = current.removeAt(fromIndex)
            current.add(toIndex, moved)
            queueFlow.value = current
        }
    }

    override fun removeQueueItem(index: Int) {
        lastRemovedIndex = index
        val current = queueFlow.value.toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            queueFlow.value = current
            stateFlow.value = stateFlow.value.copy(queueSize = current.size)
        }
    }

    override fun reshuffleQueue() {
        reshuffleCalls += 1
    }

    override fun selectQueueIndex(index: Int) {
        lastSelectedQueueIndex = index
        val current = queueFlow.value
        if (index in current.indices) {
            currentTrackFlow.value = current[index]
            stateFlow.value = stateFlow.value.copy(currentIndex = index)
        }
    }

    override fun setSleepTimer(target: SleepTimerTarget) {
        when (target) {
            is SleepTimerTarget.Countdown -> {
                lastSleepTimerDurationMs = target.durationMs
                sleepTimerStateFlow.value =
                    SleepTimerState.Countdown(
                        remainingMs = target.durationMs,
                        totalMs = target.durationMs,
                        endAtElapsedMs = target.durationMs,
                    )
            }
            SleepTimerTarget.EndOfTrack -> {
                sleepTimerStateFlow.value = SleepTimerState.EndOfTrack
            }
            SleepTimerTarget.Off -> {
                cancelSleepTimerCalls += 1
                sleepTimerStateFlow.value = SleepTimerState.Off
            }
        }
    }

    override fun setPlaybackParameters(
        speed: Float,
        pitch: Float,
    ) {
        val safeSpeed = TransitionFadeEngine.clampPlaybackSpeed(speed)
        val safePitch = TransitionFadeEngine.clampPlaybackPitch(pitch)
        lastPlaybackParameters = safeSpeed to safePitch
        stateFlow.value =
            stateFlow.value.copy(
                playbackSpeed = safeSpeed,
                playbackPitch = safePitch,
            )
    }
}
