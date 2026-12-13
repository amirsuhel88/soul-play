package com.amir.musicplayer.testing

import com.amir.musicplayer.domain.model.AudioEffectsCapabilities
import com.amir.musicplayer.domain.model.AudioEffectsState
import com.amir.musicplayer.domain.model.MAX_EFFECT_STRENGTH
import com.amir.musicplayer.domain.model.MAX_LOUDNESS_GAIN_MB
import com.amir.musicplayer.playback.dsp.AudioEffectsController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeAudioEffectsController(
    initialState: AudioEffectsState =
        AudioEffectsState(
            audioSessionId = 42,
            isAttached = true,
            capabilities =
                AudioEffectsCapabilities(
                    bandCount = 5,
                    minBandLevelMb = -1_500,
                    maxBandLevelMb = 1_500,
                    centerFrequenciesHz = listOf(60, 230, 910, 3_600, 14_000),
                    systemPresets = listOf("Flat", "Rock", "Pop"),
                    equalizerSupported = true,
                    bassBoostSupported = true,
                    virtualizerSupported = true,
                    loudnessEnhancerSupported = true,
                ),
        ),
) : AudioEffectsController {
    val mutableState = MutableStateFlow(initialState)
    override val state: StateFlow<AudioEffectsState> = mutableState.asStateFlow()

    override fun attachAudioSession(audioSessionId: Int) {
        mutableState.value = mutableState.value.copy(audioSessionId = audioSessionId, isAttached = audioSessionId > 0)
    }

    override fun reapplyOnRouteChange() = Unit

    override fun release() {
        mutableState.value = mutableState.value.copy(audioSessionId = 0, isAttached = false)
    }

    override fun setEffectsEnabled(enabled: Boolean) {
        mutableState.value = mutableState.value.copy(isEffectsEnabled = enabled)
    }

    override fun setEqualizerEnabled(enabled: Boolean) {
        mutableState.value = mutableState.value.copy(isEqualizerEnabled = enabled)
    }

    override fun setBandLevel(
        bandIndex: Int,
        levelMb: Int,
    ) {
        val current = mutableState.value
        if (bandIndex !in current.bandLevelsMb.indices) return
        val clamped = levelMb.coerceIn(current.capabilities.minBandLevelMb, current.capabilities.maxBandLevelMb)
        val updated = current.bandLevelsMb.toMutableList().apply { this[bandIndex] = clamped }
        mutableState.value = current.copy(bandLevelsMb = updated, activeSystemPresetIndex = null)
    }

    override fun resetBandsToFlat() {
        val current = mutableState.value
        mutableState.value =
            current.copy(
                bandLevelsMb = List(current.bandLevelsMb.size) { 0 },
                activeSystemPresetIndex = null,
            )
    }

    override fun setBassBoostEnabled(enabled: Boolean) {
        mutableState.value = mutableState.value.copy(bassBoostEnabled = enabled)
    }

    override fun setBassBoostStrength(strength: Int) {
        mutableState.value = mutableState.value.copy(bassBoostStrength = strength.coerceIn(0, MAX_EFFECT_STRENGTH))
    }

    override fun setVirtualizerEnabled(enabled: Boolean) {
        mutableState.value = mutableState.value.copy(virtualizerEnabled = enabled)
    }

    override fun setVirtualizerStrength(strength: Int) {
        mutableState.value = mutableState.value.copy(virtualizerStrength = strength.coerceIn(0, MAX_EFFECT_STRENGTH))
    }

    override fun setLoudnessEnhancerEnabled(enabled: Boolean) {
        mutableState.value = mutableState.value.copy(loudnessEnhancerEnabled = enabled)
    }

    override fun setLoudnessGainMb(gainMb: Int) {
        mutableState.value = mutableState.value.copy(loudnessGainMb = gainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB))
    }

    override fun selectSystemPreset(presetIndex: Int) {
        mutableState.value = mutableState.value.copy(activeSystemPresetIndex = presetIndex)
    }
}
