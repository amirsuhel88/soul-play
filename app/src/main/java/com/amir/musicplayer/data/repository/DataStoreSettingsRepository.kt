package com.amir.musicplayer.data.repository

import com.amir.musicplayer.data.local.prefs.SettingsDataStore
import com.amir.musicplayer.domain.model.ThemeMode
import com.amir.musicplayer.domain.repository.LyricsPreferencesRepository
import com.amir.musicplayer.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [SettingsRepository] and [LyricsPreferencesRepository] backed by Jetpack Preferences DataStore.
 */
@Singleton
class DataStoreSettingsRepository
    @Inject
    constructor(
        private val settingsDataStore: SettingsDataStore,
    ) : SettingsRepository,
        LyricsPreferencesRepository {
        override fun observeMinDurationMs(): Flow<Long> = settingsDataStore.minDurationMs

        override suspend fun setMinDurationMs(durationMs: Long) {
            settingsDataStore.setMinDurationMs(durationMs)
        }

        override fun observeAudioOffloadEnabled(): Flow<Boolean> = settingsDataStore.audioOffloadEnabled

        override suspend fun setAudioOffloadEnabled(enabled: Boolean) {
            settingsDataStore.setAudioOffloadEnabled(enabled)
        }

        override fun observeThemeMode(): Flow<ThemeMode> = settingsDataStore.themeMode

        override suspend fun setThemeMode(mode: ThemeMode) {
            settingsDataStore.setThemeMode(mode)
        }

        override fun observeThemeOnlyOnNowPlaying(): Flow<Boolean> = settingsDataStore.themeOnlyOnNowPlaying

        override suspend fun setThemeOnlyOnNowPlaying(enabled: Boolean) {
            settingsDataStore.setThemeOnlyOnNowPlaying(enabled)
        }

        override fun observeForceDarkNowPlaying(): Flow<Boolean> = settingsDataStore.forceDarkNowPlaying

        override suspend fun setForceDarkNowPlaying(enabled: Boolean) {
            settingsDataStore.setForceDarkNowPlaying(enabled)
        }

        override fun observeVisualizerEnabled(): Flow<Boolean> = settingsDataStore.visualizerEnabled

        override suspend fun setVisualizerEnabled(enabled: Boolean) {
            settingsDataStore.setVisualizerEnabled(enabled)
        }

        override fun observeLastThemeSeed(): Flow<Int> = settingsDataStore.lastThemeSeed

        override suspend fun setLastThemeSeed(seedArgb: Int) {
            settingsDataStore.setLastThemeSeed(seedArgb)
        }

        override fun observeOnlineLyricsEnabled(): Flow<Boolean> = settingsDataStore.onlineLyricsEnabled

        override suspend fun setOnlineLyricsEnabled(enabled: Boolean) {
            settingsDataStore.setOnlineLyricsEnabled(enabled)
        }
    }
