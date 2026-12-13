package com.amir.musicplayer.playback.dsp

import com.amir.musicplayer.domain.model.PersistedAudioEffectsConfig

/**
 * Persistent storage for DSP settings and user-defined equalizer presets.
 */
interface AudioEffectsStore {
    /** Reads the saved audio effects configuration, or `null` if none has been saved yet. */
    suspend fun readConfig(): PersistedAudioEffectsConfig?

    /** Persists the current audio effects configuration and custom presets. */
    suspend fun saveConfig(config: PersistedAudioEffectsConfig)
}
