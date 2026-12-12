package com.amir.musicplayer.testing

import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.playback.PlaybackError
import com.amir.musicplayer.playback.PlaybackState
import com.amir.musicplayer.playback.PlayerController
import com.amir.musicplayer.playback.PositionState
import com.amir.musicplayer.playback.RepeatMode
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
    private val errorChannel = Channel<PlaybackError>(Channel.BUFFERED)

    override val state: StateFlow<PlaybackState> = stateFlow.asStateFlow()
    override val position: StateFlow<PositionState> = positionFlow.asStateFlow()
    override val currentTrack: StateFlow<Track?> = currentTrackFlow.asStateFlow()
    override val queue: StateFlow<List<Track>> = queueFlow.asStateFlow()
    override val errors: Flow<PlaybackError> = errorChannel.receiveAsFlow()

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
}
