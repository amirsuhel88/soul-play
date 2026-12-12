package com.amir.musicplayer.ui.theme

import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.data.local.artwork.AlbumArtBitmapLoader
import com.amir.musicplayer.domain.model.ThemeMode
import com.amir.musicplayer.domain.repository.SettingsRepository
import com.amir.musicplayer.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

private const val THEME_SEED_CACHE_SIZE = 64
private const val THEME_ARTWORK_SIZE_PX = 128
private const val RAPID_SKIP_DEBOUNCE_MS = 150L
private const val STATE_TIMEOUT_MS = 5_000L

/**
 * Immutable UI state driving whole-app and Now Playing dynamic theming.
 */
@Immutable
data class ThemeUiState(
    val seed: Int = FALLBACK_THEME_SEED,
    val themeMode: ThemeMode = ThemeMode.ALBUM_ART,
    val themeOnlyOnNowPlaying: Boolean = false,
    val forceDarkNowPlaying: Boolean = false,
)

/**
 * Extracts and caches album-art seed colors from the currently playing track with rapid-skip debounce.
 */
@HiltViewModel
class ThemeViewModel
    @Inject
    constructor(
        playerController: PlayerController,
        private val artLoader: AlbumArtBitmapLoader,
        private val seedExtractor: SeedColorExtractor,
        private val settingsRepository: SettingsRepository,
    ) : ViewModel() {
        private val seedCache = LruCache<Long, Int>(THEME_SEED_CACHE_SIZE)

        @OptIn(ExperimentalCoroutinesApi::class)
        private val seedFlow: StateFlow<Int> =
            playerController.currentTrack
                .distinctUntilChangedBy { it?.albumId }
                .mapLatest { track ->
                    if (track == null) {
                        settingsRepository.observeLastThemeSeed().first()
                    } else {
                        seedCache[track.albumId] ?: run {
                            delay(RAPID_SKIP_DEBOUNCE_MS)
                            val art =
                                AlbumArt(
                                    albumId = track.albumId,
                                    trackUri = track.uri,
                                    albumTitle = track.albumTitle,
                                )
                            val extracted =
                                artLoader
                                    .load(albumArt = art, sizePx = THEME_ARTWORK_SIZE_PX)
                                    ?.let { bitmap -> seedExtractor.extractSeed(bitmap).seed }
                                    ?: FALLBACK_THEME_SEED
                            seedCache.put(track.albumId, extracted)
                            settingsRepository.setLastThemeSeed(extracted)
                            extracted
                        }
                    }
                }.stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STATE_TIMEOUT_MS),
                    initialValue = FALLBACK_THEME_SEED,
                )

        /** Combined theme seed and user theme preferences. */
        val uiState: StateFlow<ThemeUiState> =
            combine(
                seedFlow,
                settingsRepository.observeThemeMode(),
                settingsRepository.observeThemeOnlyOnNowPlaying(),
                settingsRepository.observeForceDarkNowPlaying(),
            ) { seed, mode, onlyNowPlaying, forceDarkNowPlaying ->
                ThemeUiState(
                    seed = seed,
                    themeMode = mode,
                    themeOnlyOnNowPlaying = onlyNowPlaying,
                    forceDarkNowPlaying = forceDarkNowPlaying,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = ThemeUiState(),
            )
    }
