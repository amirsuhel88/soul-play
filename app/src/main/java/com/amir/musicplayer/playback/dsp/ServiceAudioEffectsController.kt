package com.amir.musicplayer.playback.dsp

import com.amir.musicplayer.domain.model.AudioEffectsCapabilities
import com.amir.musicplayer.domain.model.AudioEffectsState
import com.amir.musicplayer.domain.model.MAX_EFFECT_STRENGTH
import com.amir.musicplayer.domain.model.MAX_LOUDNESS_GAIN_MB
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Service-owned [AudioEffectsController] that binds native DSP nodes to ExoPlayer's active
 * `audioSessionId` and re-applies user DSP settings across output route switches and resets.
 */
@Singleton
class ServiceAudioEffectsController
    @Inject
    constructor(
        private val backendFactory: AudioEffectsBackendFactory,
    ) : AudioEffectsController {
        private val lock = Any()
        private val _state = MutableStateFlow(AudioEffectsState())
        override val state: StateFlow<AudioEffectsState> = _state.asStateFlow()

        private var backend: AudioEffectsBackend? = null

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
                val updated =
                    current.copy(
                        audioSessionId = audioSessionId,
                        isAttached = true,
                        bandLevelsMb = reconciledBands,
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
            synchronized(lock) {
                val updated = _state.value.copy(isEffectsEnabled = enabled)
                _state.value = updated
                backend?.let { applyAllToBackend(it, updated) }
            }
        }

        override fun setEqualizerEnabled(enabled: Boolean) {
            synchronized(lock) {
                val updated = _state.value.copy(isEqualizerEnabled = enabled)
                _state.value = updated
                backend?.setEqualizerEnabled(updated.isEffectsEnabled && enabled)
            }
        }

        override fun setBandLevel(
            bandIndex: Int,
            levelMb: Int,
        ) {
            synchronized(lock) {
                val current = _state.value
                if (bandIndex !in current.bandLevelsMb.indices) return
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
                    )
                _state.value = updated
                backend?.setBandLevel(bandIndex, clamped)
            }
        }

        override fun resetBandsToFlat() {
            synchronized(lock) {
                val current = _state.value
                val flatBands = List(current.bandLevelsMb.size) { 0 }
                _state.value =
                    current.copy(
                        bandLevelsMb = flatBands,
                        activeSystemPresetIndex = null,
                    )
                backend?.let { activeBackend ->
                    flatBands.forEachIndexed { index, level ->
                        activeBackend.setBandLevel(index, level)
                    }
                }
            }
        }

        override fun setBassBoostEnabled(enabled: Boolean) {
            synchronized(lock) {
                val updated = _state.value.copy(bassBoostEnabled = enabled)
                _state.value = updated
                backend?.setBassBoostEnabled(updated.isEffectsEnabled && enabled)
            }
        }

        override fun setBassBoostStrength(strength: Int) {
            synchronized(lock) {
                val clamped = strength.coerceIn(0, MAX_EFFECT_STRENGTH)
                val updated = _state.value.copy(bassBoostStrength = clamped)
                _state.value = updated
                backend?.setBassBoostStrength(clamped)
            }
        }

        override fun setVirtualizerEnabled(enabled: Boolean) {
            synchronized(lock) {
                val updated = _state.value.copy(virtualizerEnabled = enabled)
                _state.value = updated
                backend?.setVirtualizerEnabled(updated.isEffectsEnabled && enabled)
            }
        }

        override fun setVirtualizerStrength(strength: Int) {
            synchronized(lock) {
                val clamped = strength.coerceIn(0, MAX_EFFECT_STRENGTH)
                val updated = _state.value.copy(virtualizerStrength = clamped)
                _state.value = updated
                backend?.setVirtualizerStrength(clamped)
            }
        }

        override fun setLoudnessEnhancerEnabled(enabled: Boolean) {
            synchronized(lock) {
                val updated = _state.value.copy(loudnessEnhancerEnabled = enabled)
                _state.value = updated
                backend?.setLoudnessEnhancerEnabled(updated.isEffectsEnabled && enabled)
            }
        }

        override fun setLoudnessGainMb(gainMb: Int) {
            synchronized(lock) {
                val clamped = gainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
                val updated = _state.value.copy(loudnessGainMb = clamped)
                _state.value = updated
                backend?.setLoudnessGainMb(clamped)
            }
        }

        override fun selectSystemPreset(presetIndex: Int) {
            synchronized(lock) {
                val current = _state.value
                if (presetIndex !in current.capabilities.systemPresets.indices) return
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
                    )
                _state.value = updated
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
