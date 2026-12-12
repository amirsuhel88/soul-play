package com.amir.musicplayer.data.repository

import com.amir.musicplayer.data.local.prefs.SettingsDataStore
import com.amir.musicplayer.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [SettingsRepository] backed by Jetpack Preferences DataStore.
 */
@Singleton
class DataStoreSettingsRepository
    @Inject
    constructor(
        private val settingsDataStore: SettingsDataStore,
    ) : SettingsRepository {
        override fun observeMinDurationMs(): Flow<Long> = settingsDataStore.minDurationMs

        override fun observeAudioOffloadEnabled(): Flow<Boolean> = settingsDataStore.audioOffloadEnabled

        override suspend fun setAudioOffloadEnabled(enabled: Boolean) {
            settingsDataStore.setAudioOffloadEnabled(enabled)
        }
    }
