package com.amir.musicplayer.data.repository

import com.amir.musicplayer.data.local.prefs.SettingsDataStore
import com.amir.musicplayer.playback.PlaybackResumptionStore
import com.amir.musicplayer.playback.SavedPlaybackQueue
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Preferences DataStore implementation of [PlaybackResumptionStore].
 */
@Singleton
class DataStorePlaybackResumptionStore
    @Inject
    constructor(
        private val settingsDataStore: SettingsDataStore,
    ) : PlaybackResumptionStore {
        override suspend fun read(): SavedPlaybackQueue? = settingsDataStore.readPlaybackQueue()

        override suspend fun save(queue: SavedPlaybackQueue) {
            settingsDataStore.savePlaybackQueue(queue)
        }

        override suspend fun clear() {
            settingsDataStore.clearPlaybackQueue()
        }
    }
