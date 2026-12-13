package com.amir.musicplayer.playback.dsp

import com.amir.musicplayer.di.MainApplicationScope
import com.amir.musicplayer.domain.model.AudioEffectsCapabilities
import com.amir.musicplayer.domain.model.AudioEffectsState
import com.amir.musicplayer.domain.model.CustomEqPreset
import com.amir.musicplayer.domain.model.MAX_EFFECT_STRENGTH
import com.amir.musicplayer.domain.model.MAX_LOUDNESS_GAIN_MB
import com.amir.musicplayer.domain.model.PersistedAudioEffectsConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val PERSIST_DEBOUNCE_MS = 150L

/**
 * Service-owned [AudioEffectsController] that binds native DSP nodes to ExoPlayer's active
 * `audioSessionId`, re-applies user DSP settings across output route switches and resets, and
 * persists configurations and custom presets via [AudioEffectsStore].
 */
@Singleton
class ServiceAudioEffectsController
    @Inject
    constructor(
        private val backendFactory: AudioEffectsBackendFactory,
        private val audioEffectsStore: AudioEffectsStore,
        @param:MainApplicationScope private val scope: CoroutineScope,
    ) : AudioEffectsController,
        AudioEffectsSessionBinder {
        private val lock = Any()
        private val _state = MutableStateFlow(AudioEffectsState())
        override val state: StateFlow<AudioEffectsState> = _state.asStateFlow()

        private var backend: AudioEffectsBackend? = null
        private var hasLocalModification: Boolean = false
        private var persistJob: Job? = null

        init {
            scope.launch {
                val restored =
                    try {
                        audioEffectsStore.readConfig()
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (ioException: IOException) {
                        Timber.w(ioException, "Unable to load persisted audio effects config")
                        null
                    }
                if (restored != null) {
                    applyRestoredConfig(restored)
                }
            }
        }

        override fun attachAudioSession(audioSessionId: Int) {
            synchronized(lock) {
                if (audioSessionId <= 0) {
                    if (backend != null) {
                        releaseLocked()
                    }
                    return
                }
                val current = _state.value
                if (current.audioSessionId == audioSessionId && backend != null) {
                    return
                }
                backend?.release()
                val newBackend = backendFactory.create(audioSessionId)
                backend = newBackend
                val capabilities = newBackend.capabilities
                val reconciledBands = reconcileBandLevels(current.bandLevelsMb, capabilities)
                val validSystemPreset =
                    current.activeSystemPresetIndex?.takeIf {
                        it in capabilities.systemPresets.indices
                    }
                val updated =
                    current.copy(
                        audioSessionId = audioSessionId,
                        isAttached = true,
                        bandLevelsMb = reconciledBands,
                        activeSystemPresetIndex = validSystemPreset,
                        capabilities = capabilities,
                    )
                applyAllToBackend(newBackend, updated)
                _state.value = updated
                Timber.d(
                    "Attached DSP session id=%d bands=%d presets=%d",
                    audioSessionId,
                    capabilities.bandCount,
                    capabilities.systemPresets.size,
                )
            }
        }

        override fun reapplyOnRouteChange() {
            synchronized(lock) {
                val activeBackend = backend ?: return
                applyAllToBackend(activeBackend, _state.value)
            }
        }

        override fun release() {
            synchronized(lock) {
                releaseLocked()
            }
        }

        override fun setEffectsEnabled(enabled: Boolean) {
            val snapshot =
                synchronized(lock) {
                    hasLocalModification = true
                    val updated = _state.value.copy(isEffectsEnabled = enabled)
                    _state.value = updated
                    backend?.let { applyAllToBackend(it, updated) }
                    updated
                }
            schedulePersist(snapshot, immediate = true)
        }

        override fun setEqualizerEnabled(enabled: Boolean) {
            val snapshot =
                synchronized(lock) {
                    hasLocalModification = true
                    val updated = _state.value.copy(isEqualizerEnabled = enabled)
                    _state.value = updated
                    backend?.setEqualizerEnabled(updated.isEffectsEnabled && enabled)
                    updated
                }
            schedulePersist(snapshot, immediate = true)
        }

        override fun setBandLevel(
            bandIndex: Int,
            levelMb: Int,
        ) {
            val snapshot =
                synchronized(lock) {
                    val current = _state.value
                    if (bandIndex !in current.bandLevelsMb.indices) return
                    hasLocalModification = true
                    val clamped =
                        levelMb.coerceIn(
                            current.capabilities.minBandLevelMb,
                            current.capabilities.maxBandLevelMb,
                        )
                    val updatedBands =
                        current.bandLevelsMb.toMutableList().apply {
                            this[bandIndex] = clamped
                        }
                    val updated =
                        current.copy(
                            bandLevelsMb = updatedBands,
                            activeSystemPresetIndex = null,
                            activeCustomPresetId = null,
                        )
                    _state.value = updated
                    backend?.setBandLevel(bandIndex, clamped)
                    updated
                }
            schedulePersist(snapshot, immediate = false)
        }

        override fun resetBandsToFlat() {
            val snapshot =
                synchronized(lock) {
                    hasLocalModification = true
                    val current = _state.value
                    val flatBands = List(current.bandLevelsMb.size) { 0 }
                    val updated =
                        current.copy(
                            bandLevelsMb = flatBands,
                            activeSystemPresetIndex = null,
                            activeCustomPresetId = null,
                        )
                    _state.value = updated
                    backend?.let { activeBackend ->
                        flatBands.forEachIndexed { index, level ->
                            activeBackend.setBandLevel(index, level)
                        }
                    }
                    updated
                }
            schedulePersist(snapshot, immediate = true)
        }

        override fun setBassBoostEnabled(enabled: Boolean) {
            val snapshot =
                synchronized(lock) {
                    hasLocalModification = true
                    val updated = _state.value.copy(bassBoostEnabled = enabled)
                    _state.value = updated
                    backend?.setBassBoostEnabled(updated.isEffectsEnabled && enabled)
                    updated
                }
            schedulePersist(snapshot, immediate = true)
        }

        override fun setBassBoostStrength(strength: Int) {
            val snapshot =
                synchronized(lock) {
                    hasLocalModification = true
                    val clamped = strength.coerceIn(0, MAX_EFFECT_STRENGTH)
                    val updated = _state.value.copy(bassBoostStrength = clamped)
                    _state.value = updated
                    backend?.setBassBoostStrength(clamped)
                    updated
                }
            schedulePersist(snapshot, immediate = false)
        }

        override fun setVirtualizerEnabled(enabled: Boolean) {
            val snapshot =
                synchronized(lock) {
                    hasLocalModification = true
                    val updated = _state.value.copy(virtualizerEnabled = enabled)
                    _state.value = updated
                    backend?.setVirtualizerEnabled(updated.isEffectsEnabled && enabled)
                    updated
                }
            schedulePersist(snapshot, immediate = true)
        }

        override fun setVirtualizerStrength(strength: Int) {
            val snapshot =
                synchronized(lock) {
                    hasLocalModification = true
                    val clamped = strength.coerceIn(0, MAX_EFFECT_STRENGTH)
                    val updated = _state.value.copy(virtualizerStrength = clamped)
                    _state.value = updated
                    backend?.setVirtualizerStrength(clamped)
                    updated
                }
            schedulePersist(snapshot, immediate = false)
        }

        override fun setLoudnessEnhancerEnabled(enabled: Boolean) {
            val snapshot =
                synchronized(lock) {
                    hasLocalModification = true
                    val updated = _state.value.copy(loudnessEnhancerEnabled = enabled)
                    _state.value = updated
                    backend?.setLoudnessEnhancerEnabled(updated.isEffectsEnabled && enabled)
                    updated
                }
            schedulePersist(snapshot, immediate = true)
        }

        override fun setLoudnessGainMb(gainMb: Int) {
            val snapshot =
                synchronized(lock) {
                    hasLocalModification = true
                    val clamped = gainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
                    val updated = _state.value.copy(loudnessGainMb = clamped)
                    _state.value = updated
                    backend?.setLoudnessGainMb(clamped)
                    updated
                }
            schedulePersist(snapshot, immediate = false)
        }

        override fun selectSystemPreset(presetIndex: Int) {
            val snapshot =
                synchronized(lock) {
                    val current = _state.value
                    if (presetIndex !in current.capabilities.systemPresets.indices) return
                    hasLocalModification = true
                    val appliedLevels = backend?.useSystemPreset(presetIndex)
                    val nextBands =
                        if (appliedLevels != null) {
                            reconcileBandLevels(appliedLevels, current.capabilities)
                        } else {
                            current.bandLevelsMb
                        }
                    val updated =
                        current.copy(
                            bandLevelsMb = nextBands,
                            activeSystemPresetIndex = presetIndex,
                            activeCustomPresetId = null,
                        )
                    _state.value = updated
                    updated
                }
            schedulePersist(snapshot, immediate = true)
        }

        override fun saveCustomPreset(name: String) {
            val trimmedName = name.trim()
            if (trimmedName.isEmpty()) return
            val snapshot =
                synchronized(lock) {
                    hasLocalModification = true
                    val current = _state.value
                    val existing = current.customPresets.firstOrNull { it.name.equals(trimmedName, ignoreCase = true) }
                    val newPreset =
                        CustomEqPreset(
                            id = existing?.id ?: UUID.randomUUID().toString(),
                            name = trimmedName,
                            bandLevelsMb = current.bandLevelsMb,
                            bassBoostEnabled = current.bassBoostEnabled,
                            bassBoostStrength = current.bassBoostStrength,
                            virtualizerEnabled = current.virtualizerEnabled,
                            virtualizerStrength = current.virtualizerStrength,
                            loudnessEnabled = current.loudnessEnhancerEnabled,
                            loudnessGainMb = current.loudnessGainMb,
                        )
                    val updatedPresets =
                        if (existing != null) {
                            current.customPresets.map { if (it.id == existing.id) newPreset else it }
                        } else {
                            current.customPresets + newPreset
                        }
                    val updated =
                        current.copy(
                            customPresets = updatedPresets,
                            activeCustomPresetId = newPreset.id,
                            activeSystemPresetIndex = null,
                        )
                    _state.value = updated
                    updated
                }
            schedulePersist(snapshot, immediate = true)
        }

        override fun selectCustomPreset(presetId: String) {
            val snapshot =
                synchronized(lock) {
                    val current = _state.value
                    val preset = current.customPresets.firstOrNull { it.id == presetId } ?: return
                    hasLocalModification = true
                    val reconciledBands = reconcileBandLevels(preset.bandLevelsMb, current.capabilities)
                    val updated =
                        current.copy(
                            bandLevelsMb = reconciledBands,
                            bassBoostEnabled = preset.bassBoostEnabled,
                            bassBoostStrength = preset.bassBoostStrength.coerceIn(0, MAX_EFFECT_STRENGTH),
                            virtualizerEnabled = preset.virtualizerEnabled,
                            virtualizerStrength = preset.virtualizerStrength.coerceIn(0, MAX_EFFECT_STRENGTH),
                            loudnessEnhancerEnabled = preset.loudnessEnabled,
                            loudnessGainMb = preset.loudnessGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB),
                            activeCustomPresetId = preset.id,
                            activeSystemPresetIndex = null,
                        )
                    _state.value = updated
                    backend?.let { applyAllToBackend(it, updated) }
                    updated
                }
            schedulePersist(snapshot, immediate = true)
        }

        override fun deleteCustomPreset(presetId: String) {
            val snapshot =
                synchronized(lock) {
                    val current = _state.value
                    val updatedPresets = current.customPresets.filterNot { it.id == presetId }
                    if (updatedPresets.size == current.customPresets.size) return
                    hasLocalModification = true
                    val updated =
                        current.copy(
                            customPresets = updatedPresets,
                            activeCustomPresetId = current.activeCustomPresetId.takeUnless { it == presetId },
                        )
                    _state.value = updated
                    updated
                }
            schedulePersist(snapshot, immediate = true)
        }

        private fun applyRestoredConfig(restored: PersistedAudioEffectsConfig) {
            synchronized(lock) {
                val current = _state.value
                if (hasLocalModification) {
                    _state.value = current.copy(customPresets = restored.customPresets)
                    return
                }
                val reconciledBands = reconcileBandLevels(restored.bandLevelsMb, current.capabilities)
                val validSystemPreset =
                    restored.activeSystemPresetIndex?.takeIf { index ->
                        !current.isAttached || index in current.capabilities.systemPresets.indices
                    }
                val validCustomPreset =
                    restored.activeCustomPresetId?.takeIf { id ->
                        restored.customPresets.any { it.id == id }
                    }
                val updated =
                    current.copy(
                        isEffectsEnabled = restored.isEffectsEnabled,
                        isEqualizerEnabled = restored.isEqualizerEnabled,
                        bandLevelsMb = reconciledBands,
                        bassBoostEnabled = restored.bassBoostEnabled,
                        bassBoostStrength = restored.bassBoostStrength.coerceIn(0, MAX_EFFECT_STRENGTH),
                        virtualizerEnabled = restored.virtualizerEnabled,
                        virtualizerStrength = restored.virtualizerStrength.coerceIn(0, MAX_EFFECT_STRENGTH),
                        loudnessEnhancerEnabled = restored.loudnessEnhancerEnabled,
                        loudnessGainMb = restored.loudnessGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB),
                        activeSystemPresetIndex = validSystemPreset,
                        activeCustomPresetId = validCustomPreset,
                        customPresets = restored.customPresets,
                    )
                _state.value = updated
                backend?.let { applyAllToBackend(it, updated) }
            }
        }

        private fun schedulePersist(
            snapshot: AudioEffectsState,
            immediate: Boolean,
        ) {
            val config = snapshot.toPersistedConfig()
            persistJob?.cancel()
            persistJob =
                scope.launch {
                    if (!immediate) {
                        delay(PERSIST_DEBOUNCE_MS)
                    }
                    try {
                        audioEffectsStore.saveConfig(config)
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (ioException: IOException) {
                        Timber.w(ioException, "Failed to persist audio effects config")
                    }
                }
        }

        private fun releaseLocked() {
            backend?.release()
            backend = null
            _state.value =
                _state.value.copy(
                    audioSessionId = 0,
                    isAttached = false,
                )
        }

        private fun applyAllToBackend(
            target: AudioEffectsBackend,
            snapshot: AudioEffectsState,
        ) {
            target.setEqualizerEnabled(snapshot.isEffectsEnabled && snapshot.isEqualizerEnabled)
            snapshot.bandLevelsMb.forEachIndexed { index, level ->
                target.setBandLevel(index, level)
            }
            target.setBassBoostEnabled(snapshot.isEffectsEnabled && snapshot.bassBoostEnabled)
            target.setBassBoostStrength(snapshot.bassBoostStrength)
            target.setVirtualizerEnabled(snapshot.isEffectsEnabled && snapshot.virtualizerEnabled)
            target.setVirtualizerStrength(snapshot.virtualizerStrength)
            target.setLoudnessEnhancerEnabled(snapshot.isEffectsEnabled && snapshot.loudnessEnhancerEnabled)
            target.setLoudnessGainMb(snapshot.loudnessGainMb)
        }

        private fun reconcileBandLevels(
            existing: List<Int>,
            capabilities: AudioEffectsCapabilities,
        ): List<Int> =
            List(capabilities.bandCount) { index ->
                existing
                    .getOrElse(index) { 0 }
                    .coerceIn(capabilities.minBandLevelMb, capabilities.maxBandLevelMb)
            }
    }

private fun AudioEffectsState.toPersistedConfig(): PersistedAudioEffectsConfig =
    PersistedAudioEffectsConfig(
        isEffectsEnabled = isEffectsEnabled,
        isEqualizerEnabled = isEqualizerEnabled,
        bandLevelsMb = bandLevelsMb,
        bassBoostEnabled = bassBoostEnabled,
        bassBoostStrength = bassBoostStrength,
        virtualizerEnabled = virtualizerEnabled,
        virtualizerStrength = virtualizerStrength,
        loudnessEnhancerEnabled = loudnessEnhancerEnabled,
        loudnessGainMb = loudnessGainMb,
        activeSystemPresetIndex = activeSystemPresetIndex,
        activeCustomPresetId = activeCustomPresetId,
        customPresets = customPresets,
    )
