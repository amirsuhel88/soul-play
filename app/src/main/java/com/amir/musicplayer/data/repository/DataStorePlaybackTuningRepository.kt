package com.amir.musicplayer.data.repository

import com.amir.musicplayer.data.local.prefs.SettingsDataStore
import com.amir.musicplayer.domain.model.PlaybackTuning
import com.amir.musicplayer.domain.repository.PlaybackTuningRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [PlaybackTuningRepository] backed by [SettingsDataStore].
 */
@Singleton
class DataStorePlaybackTuningRepository
    @Inject
    constructor(
        private val settingsDataStore: SettingsDataStore,
    ) : PlaybackTuningRepository {
        override fun observePlaybackTuning(): Flow<PlaybackTuning> =
            combine(
                settingsDataStore.playbackSpeed,
                settingsDataStore.playbackPitch,
                settingsDataStore.crossfadeSeconds,
            ) { speed, pitch, crossfadeSeconds ->
                PlaybackTuning(
                    speed = speed,
                    pitch = pitch,
                    crossfadeSeconds = crossfadeSeconds,
                )
            }

        override suspend fun setPlaybackParameters(
            speed: Float,
            pitch: Float,
        ) {
            settingsDataStore.setPlaybackSpeed(speed)
            settingsDataStore.setPlaybackPitch(pitch)
        }

        override suspend fun setCrossfadeSeconds(seconds: Int) {
            settingsDataStore.setCrossfadeSeconds(seconds)
        }
    }
