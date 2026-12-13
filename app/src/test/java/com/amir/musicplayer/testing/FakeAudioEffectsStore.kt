package com.amir.musicplayer.testing

import com.amir.musicplayer.domain.model.PersistedAudioEffectsConfig
import com.amir.musicplayer.playback.dsp.AudioEffectsStore

class FakeAudioEffectsStore(
    initialConfig: PersistedAudioEffectsConfig? = null,
) : AudioEffectsStore {
    var storedConfig: PersistedAudioEffectsConfig? = initialConfig
        private set
    var saveCount: Int = 0
        private set

    override suspend fun readConfig(): PersistedAudioEffectsConfig? = storedConfig

    override suspend fun saveConfig(config: PersistedAudioEffectsConfig) {
        storedConfig = config
        saveCount += 1
    }
}
