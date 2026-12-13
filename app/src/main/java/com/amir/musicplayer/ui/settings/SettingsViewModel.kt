package com.amir.musicplayer.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amir.musicplayer.domain.model.ThemeMode
import com.amir.musicplayer.domain.repository.LyricsPreferencesRepository
import com.amir.musicplayer.domain.repository.PlaybackTuningRepository
import com.amir.musicplayer.domain.repository.SettingsRepository
import com.amir.musicplayer.domain.usecase.RescanLibraryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STATE_TIMEOUT_MS = 5_000L
private const val MILLIS_PER_SECOND = 1_000L

/** Immutable UI state for the Settings screen. */
@Immutable
data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.ALBUM_ART,
    val themeOnlyOnNowPlaying: Boolean = false,
    val forceDarkNowPlaying: Boolean = false,
    val audioOffloadEnabled: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val minDurationSeconds: Int = 30,
    val visualizerEnabled: Boolean = true,
    val onlineLyricsEnabled: Boolean = false,
)

/**
 * Exposes persistent preferences and triggers rescanning when library filter thresholds change.
 */
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
        private val lyricsPreferencesRepository: LyricsPreferencesRepository,
        private val playbackTuningRepository: PlaybackTuningRepository,
        private val rescanLibrary: RescanLibraryUseCase,
    ) : ViewModel() {
        val uiState: StateFlow<SettingsUiState> =
            combine(
                combine(
                    settingsRepository.observeThemeMode(),
                    settingsRepository.observeThemeOnlyOnNowPlaying(),
                    settingsRepository.observeForceDarkNowPlaying(),
                ) { mode, onlyNowPlaying, forceDark ->
                    Triple(mode, onlyNowPlaying, forceDark)
                },
                combine(
                    settingsRepository.observeAudioOffloadEnabled(),
                    playbackTuningRepository.observePlaybackTuning(),
                ) { offload, tuning ->
                    offload to tuning.crossfadeSeconds
                },
                settingsRepository.observeMinDurationMs(),
                settingsRepository.observeVisualizerEnabled(),
                lyricsPreferencesRepository.observeOnlineLyricsEnabled(),
            ) { (mode, onlyNowPlaying, forceDark), (offload, crossfade), minDurationMs, visualizer, onlineLyrics ->
                SettingsUiState(
                    themeMode = mode,
                    themeOnlyOnNowPlaying = onlyNowPlaying,
                    forceDarkNowPlaying = forceDark,
                    audioOffloadEnabled = offload,
                    crossfadeSeconds = crossfade,
                    minDurationSeconds = (minDurationMs / MILLIS_PER_SECOND).toInt(),
                    visualizerEnabled = visualizer,
                    onlineLyricsEnabled = onlineLyrics,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_TIMEOUT_MS),
                initialValue = SettingsUiState(),
            )

        fun onThemeModeSelected(mode: ThemeMode) {
            viewModelScope.launch { settingsRepository.setThemeMode(mode) }
        }

        fun onThemeOnlyOnNowPlayingChanged(enabled: Boolean) {
            viewModelScope.launch { settingsRepository.setThemeOnlyOnNowPlaying(enabled) }
        }

        fun onForceDarkNowPlayingChanged(enabled: Boolean) {
            viewModelScope.launch { settingsRepository.setForceDarkNowPlaying(enabled) }
        }

        fun onAudioOffloadChanged(enabled: Boolean) {
            viewModelScope.launch { settingsRepository.setAudioOffloadEnabled(enabled) }
        }

        fun onCrossfadeSecondsChanged(seconds: Int) {
            viewModelScope.launch { playbackTuningRepository.setCrossfadeSeconds(seconds) }
        }

        fun onMinDurationSecondsSelected(seconds: Int) {
            viewModelScope.launch {
                settingsRepository.setMinDurationMs(seconds * MILLIS_PER_SECOND)
                rescanLibrary()
            }
        }

        fun onVisualizerEnabledChanged(enabled: Boolean) {
            viewModelScope.launch { settingsRepository.setVisualizerEnabled(enabled) }
        }

        fun onOnlineLyricsEnabledChanged(enabled: Boolean) {
            viewModelScope.launch { lyricsPreferencesRepository.setOnlineLyricsEnabled(enabled) }
        }

        fun onRescanLibrary() {
            viewModelScope.launch { rescanLibrary() }
        }
    }
