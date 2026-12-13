package com.amir.musicplayer.ui.nowplaying

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amir.musicplayer.R
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.TrackLyrics
import com.amir.musicplayer.domain.repository.LyricsRepository
import com.amir.musicplayer.domain.repository.PlaybackTuningRepository
import com.amir.musicplayer.domain.repository.SettingsRepository
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.playback.PcmSpectrumBridge
import com.amir.musicplayer.playback.PlaybackState
import com.amir.musicplayer.playback.PlayerController
import com.amir.musicplayer.playback.RepeatMode
import com.amir.musicplayer.playback.SleepTimerTarget
import com.amir.musicplayer.ui.library.formatDurationMs
import com.amir.musicplayer.ui.library.toUiModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STATE_TIMEOUT_MS = 5_000L

/**
 * Provides separate low-frequency [ui] state, [lyrics] state, and high-frequency [seek] state
 * for the Now Playing sheet.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NowPlayingViewModel
    @Inject
    constructor(
        private val player: PlayerController,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val spectrumBridge: PcmSpectrumBridge,
        private val lyricsRepository: LyricsRepository,
        settingsRepository: SettingsRepository,
        private val playbackTuningRepository: PlaybackTuningRepository,
    ) : ViewModel() {
        private val isSearchingOnline = MutableStateFlow(false)
        private val lyricsMessageRes = MutableStateFlow<Int?>(null)

        /** Low-frequency track metadata, queue, and transport button state. */
        val ui: StateFlow<NowPlayingUiState> =
            combine(
                player.state,
                player.currentTrack,
                player.queue,
                settingsRepository.observeVisualizerEnabled(),
                player.sleepTimerState,
            ) { playbackState, track, queue, visualizerEnabled, sleepTimer ->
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
                    playbackSpeed = playbackState.playbackSpeed,
                    playbackPitch = playbackState.playbackPitch,
                    sleepTimerState = sleepTimer,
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

        /** Synchronized or unsynchronized lyrics for the currently active track. */
        val lyrics: StateFlow<LyricsUiState> =
            combine(
                player.currentTrack
                    .distinctUntilChangedBy { it?.id }
                    .flatMapLatest { track ->
                        if (track == null) {
                            flowOf(0L to TrackLyrics.Unavailable)
                        } else {
                            lyricsRepository.observeTrackLyrics(track).map { track.id to it }
                        }
                    },
                isSearchingOnline,
                lyricsMessageRes,
            ) { (trackId, trackLyrics), searching, message ->
                LyricsUiState(
                    trackId = trackId,
                    lyrics = trackLyrics,
                    isSearchingOnline = searching,
                    messageRes = message,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_TIMEOUT_MS),
                initialValue = LyricsUiState(),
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

        fun onSeekToTimestamp(positionMs: Long) {
            player.seekTo(positionMs.coerceAtLeast(0L))
        }

        fun onImportLrcLyrics(rawLrc: String) {
            val trackId = player.currentTrack.value?.id ?: return
            viewModelScope.launch {
                val outcome = lyricsRepository.importLrcLyrics(trackId = trackId, rawLrc = rawLrc)
                if (outcome is Outcome.Failure) {
                    lyricsMessageRes.value = outcome.error.toLyricsErrorRes()
                } else {
                    lyricsMessageRes.value = null
                }
            }
        }

        fun onFetchOnlineLyrics() {
            val track = player.currentTrack.value ?: return
            if (isSearchingOnline.value) return
            viewModelScope.launch {
                isSearchingOnline.value = true
                lyricsMessageRes.value = null
                try {
                    when (val outcome = lyricsRepository.fetchOnlineLyrics(track = track, forceRefresh = true)) {
                        is Outcome.Failure -> lyricsMessageRes.value = outcome.error.toLyricsErrorRes()
                        is Outcome.Success -> {
                            if (outcome.value is TrackLyrics.Unavailable) {
                                lyricsMessageRes.value = R.string.lyrics_unavailable_title
                            }
                        }
                    }
                } finally {
                    isSearchingOnline.value = false
                }
            }
        }

        fun onClearCachedLyrics() {
            val trackId = player.currentTrack.value?.id ?: return
            viewModelScope.launch {
                lyricsRepository.clearCachedLyrics(trackId)
                lyricsMessageRes.value = null
            }
        }

        fun onDismissLyricsMessage() {
            lyricsMessageRes.value = null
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

        fun onSetSleepTimer(target: SleepTimerTarget) {
            player.setSleepTimer(target)
        }

        fun onSetPlaybackParameters(
            speed: Float,
            pitch: Float,
        ) {
            player.setPlaybackParameters(speed = speed, pitch = pitch)
            viewModelScope.launch {
                playbackTuningRepository.setPlaybackParameters(speed = speed, pitch = pitch)
            }
        }

        /** Copies latest live 64-band PCM FFT magnitudes into [destination]; returns false if offloaded/idle. */
        fun readSpectrumBands(destination: FloatArray): Boolean = spectrumBridge.readLatestBands(destination)

        private fun AppError.toLyricsErrorRes(): Int =
            when (this) {
                AppError.NetworkFailed -> R.string.error_network_failed
                AppError.InvalidInput -> R.string.lyrics_import_failed
                AppError.StorageFailed -> R.string.error_storage_failed
                AppError.PermissionDenied -> R.string.error_permission_revoked
                AppError.ScanFailed -> R.string.error_scan_failed
            }
    }
