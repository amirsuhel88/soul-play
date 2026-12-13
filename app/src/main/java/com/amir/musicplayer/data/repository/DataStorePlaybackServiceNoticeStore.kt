package com.amir.musicplayer.data.repository

import com.amir.musicplayer.data.local.prefs.SettingsDataStore
import com.amir.musicplayer.playback.PlaybackServiceNoticeStore
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * DataStore-backed implementation of [PlaybackServiceNoticeStore].
 */
@Singleton
class DataStorePlaybackServiceNoticeStore
    @Inject
    constructor(
        private val settingsDataStore: SettingsDataStore,
    ) : PlaybackServiceNoticeStore {
        override fun observeForegroundServiceRestricted(): Flow<Boolean> = settingsDataStore.foregroundServiceRestricted

        override suspend fun setForegroundServiceRestricted(restricted: Boolean) {
            settingsDataStore.setForegroundServiceRestricted(restricted)
        }

        override fun observeNotificationPromptShown(): Flow<Boolean> = settingsDataStore.notificationPromptShown

        override suspend fun setNotificationPromptShown(shown: Boolean) {
            settingsDataStore.setNotificationPromptShown(shown)
        }
    }
