package com.amir.musicplayer.data.repository

import androidx.datastore.core.DataStore
import com.amir.musicplayer.data.local.proto.AudioEffectsConfigProto
import com.amir.musicplayer.data.local.proto.CustomEqPresetProto
import com.amir.musicplayer.domain.model.CustomEqPreset
import com.amir.musicplayer.domain.model.PersistedAudioEffectsConfig
import com.amir.musicplayer.playback.dsp.AudioEffectsStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [AudioEffectsStore] backed by Jetpack Proto DataStore.
 */
@Singleton
class DataStoreAudioEffectsStore
    @Inject
    constructor(
        private val dataStore: DataStore<AudioEffectsConfigProto>,
    ) : AudioEffectsStore {
        override suspend fun readConfig(): PersistedAudioEffectsConfig? {
            val proto =
                dataStore.data
                    .catch { exception ->
                        if (exception is IOException) {
                            Timber.w(exception, "Failed to read audio effects config; using defaults")
                            emit(AudioEffectsConfigProto.getDefaultInstance())
                        } else {
                            throw exception
                        }
                    }.first()
            return if (!proto.initialized) {
                null
            } else {
                proto.toDomain()
            }
        }

        override suspend fun saveConfig(config: PersistedAudioEffectsConfig) {
            dataStore.updateData {
                config.toProto()
            }
        }
    }

private fun AudioEffectsConfigProto.toDomain(): PersistedAudioEffectsConfig =
    PersistedAudioEffectsConfig(
        isEffectsEnabled = isEffectsEnabled,
        isEqualizerEnabled = isEqualizerEnabled,
        bandLevelsMb = bandLevelsMbList.toList(),
        bassBoostEnabled = bassBoostEnabled,
        bassBoostStrength = bassBoostStrength,
        virtualizerEnabled = virtualizerEnabled,
        virtualizerStrength = virtualizerStrength,
        loudnessEnhancerEnabled = loudnessEnabled,
        loudnessGainMb = loudnessGainMb,
        activeSystemPresetIndex = activeSystemPresetIndex.takeIf { it >= 0 },
        activeCustomPresetId = activeCustomPresetId.takeIf { it.isNotBlank() },
        customPresets = customPresetsList.map { it.toDomain() },
    )

private fun CustomEqPresetProto.toDomain(): CustomEqPreset =
    CustomEqPreset(
        id = id,
        name = name,
        bandLevelsMb = bandLevelsMbList.toList(),
        bassBoostEnabled = bassBoostEnabled,
        bassBoostStrength = bassBoostStrength,
        virtualizerEnabled = virtualizerEnabled,
        virtualizerStrength = virtualizerStrength,
        loudnessEnabled = loudnessEnabled,
        loudnessGainMb = loudnessGainMb,
    )

private fun PersistedAudioEffectsConfig.toProto(): AudioEffectsConfigProto =
    AudioEffectsConfigProto
        .newBuilder()
        .setInitialized(true)
        .setIsEffectsEnabled(isEffectsEnabled)
        .setIsEqualizerEnabled(isEqualizerEnabled)
        .addAllBandLevelsMb(bandLevelsMb)
        .setBassBoostEnabled(bassBoostEnabled)
        .setBassBoostStrength(bassBoostStrength)
        .setVirtualizerEnabled(virtualizerEnabled)
        .setVirtualizerStrength(virtualizerStrength)
        .setLoudnessEnabled(loudnessEnhancerEnabled)
        .setLoudnessGainMb(loudnessGainMb)
        .setActiveSystemPresetIndex(activeSystemPresetIndex ?: -1)
        .setActiveCustomPresetId(activeCustomPresetId.orEmpty())
        .addAllCustomPresets(customPresets.map { it.toProto() })
        .build()

private fun CustomEqPreset.toProto(): CustomEqPresetProto =
    CustomEqPresetProto
        .newBuilder()
        .setId(id)
        .setName(name)
        .addAllBandLevelsMb(bandLevelsMb)
        .setBassBoostEnabled(bassBoostEnabled)
        .setBassBoostStrength(bassBoostStrength)
        .setVirtualizerEnabled(virtualizerEnabled)
        .setVirtualizerStrength(virtualizerStrength)
        .setLoudnessEnabled(loudnessEnabled)
        .setLoudnessGainMb(loudnessGainMb)
        .build()
