package com.amir.musicplayer.ui.nowplaying

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.domain.repository.SettingsRepository
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.playback.PcmSpectrumBridge
import com.amir.musicplayer.playback.PlaybackState
import com.amir.musicplayer.playback.PlayerController
import com.amir.musicplayer.playback.RepeatMode
import com.amir.musicplayer.ui.library.formatDurationMs
import com.amir.musicplayer.ui.library.toUiModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STATE_TIMEOUT_MS = 5_000L

/**
 * Provides separate low-frequency [ui] state and high-frequency [seek] state for the Now Playing sheet.
 */
@HiltViewModel
class NowPlayingViewModel
    @Inject
    constructor(
        private val player: PlayerController,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val spectrumBridge: PcmSpectrumBridge,
        settingsRepository: SettingsRepository,
    ) : ViewModel() {
        /** Low-frequency track metadata, queue, and transport button state. */
        val ui: StateFlow<NowPlayingUiState> =
            combine(
                player.state,
                player.currentTrack,
                player.queue,
                settingsRepository.observeVisualizerEnabled(),
            ) { playbackState, track, queue, visualizerEnabled ->
                NowPlayingUiState(
                    hasTrack = track != null || playbackState.queueSize > 0,
                    trackId = track?.id ?: 0L,
                    title = track?.title.orEmpty(),
                    artist = track?.artistName.orEmpty(),
                    album = track?.albumTitle.orEmpty(),
                    art =
                        track?.let {
                            AlbumArt(
                                albumId = it.albumId,
                                trackUri = it.uri,
                                albumTitle = it.albumTitle,
                            )
                        },
                    isPlaying = playbackState.playWhenReady,
                    isBuffering = playbackState.status == PlaybackState.Status.Buffering,
                    canSkipNext = playbackState.canSkipNext,
                    canSkipPrevious = playbackState.canSkipPrevious,
                    repeatMode = playbackState.repeatMode,
                    shuffleEnabled = playbackState.shuffleEnabled,
                    isFavorite = track?.isFavorite == true,
                    visualizerEnabled = visualizerEnabled,
                    queue = queue.map { it.toUiModel() },
                    activeQueueIndex = playbackState.currentIndex,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_TIMEOUT_MS),
                initialValue = NowPlayingUiState(),
            )

        /** High-frequency playback position state formatted for display. */
        val seek: StateFlow<SeekUiState> =
            player.position
                .map { pos ->
                    SeekUiState(
                        positionMs = pos.positionMs,
                        durationMs = pos.durationMs,
                        bufferedMs = pos.bufferedMs,
                        positionText = formatDurationMs(pos.positionMs),
                        durationText = formatDurationMs(pos.durationMs),
                    )
                }.stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STATE_TIMEOUT_MS),
                    initialValue = SeekUiState(),
                )

        fun onPlayPause() {
            player.togglePlayPause()
        }

        fun onNext() {
            player.next()
        }

        fun onPrevious() {
            player.previous()
        }

        fun onSeekFinished(fraction: Float) {
            val durationMs = seek.value.durationMs
            if (durationMs <= 0L) return
            val targetMs = (fraction.coerceIn(0f, 1f) * durationMs).toLong()
            player.seekTo(targetMs)
        }

        fun onToggleFavorite() {
            val trackId = ui.value.trackId
            if (trackId <= 0L) return
            viewModelScope.launch {
                toggleFavorite(trackId)
            }
        }

        fun onToggleShuffle() {
            player.setShuffleEnabled(!player.state.value.shuffleEnabled)
        }

        fun onCycleRepeatMode() {
            val next =
                when (player.state.value.repeatMode) {
                    RepeatMode.Off -> RepeatMode.All
                    RepeatMode.All -> RepeatMode.One
                    RepeatMode.One -> RepeatMode.Off
                }
            player.setRepeatMode(next)
        }

        fun onSelectQueueTrack(index: Int) {
            player.selectQueueIndex(index)
        }

        fun onMoveQueueItem(
            fromIndex: Int,
            toIndex: Int,
        ) {
            player.moveQueueItem(fromIndex = fromIndex, toIndex = toIndex)
        }

        fun onRemoveQueueItem(index: Int) {
            player.removeQueueItem(index)
        }

        fun onReshuffleQueue() {
            player.reshuffleQueue()
        }

        /** Copies latest live 64-band PCM FFT magnitudes into [destination]; returns false if offloaded/idle. */
        fun readSpectrumBands(destination: FloatArray): Boolean = spectrumBridge.readLatestBands(destination)
    }
