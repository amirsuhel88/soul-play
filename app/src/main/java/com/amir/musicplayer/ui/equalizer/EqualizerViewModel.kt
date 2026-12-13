package com.amir.musicplayer.ui.equalizer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amir.musicplayer.domain.model.AudioEffectsState
import com.amir.musicplayer.domain.model.MAX_EFFECT_STRENGTH
import com.amir.musicplayer.domain.model.MAX_LOUDNESS_GAIN_MB
import com.amir.musicplayer.playback.dsp.AudioEffectsController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

private const val STATE_SHARING_TIMEOUT_MS = 5_000L

/**
 * ViewModel exposing real-time equalizer band controls backed by the service-owned [AudioEffectsController].
 */
@HiltViewModel
class EqualizerViewModel
    @Inject
    constructor(
        private val audioEffectsController: AudioEffectsController,
    ) : ViewModel() {
        /** Reactive equalizer UI state synchronized with the active playback DSP session. */
        val uiState: StateFlow<EqualizerUiState> =
            audioEffectsController.state
                .map { it.toEqualizerUiState() }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STATE_SHARING_TIMEOUT_MS),
                    initialValue = audioEffectsController.state.value.toEqualizerUiState(),
                )

        /** Enables or bypasses the entire equalizer and DSP effects chain. */
        fun onEffectsEnabledChanged(enabled: Boolean) {
            audioEffectsController.setEffectsEnabled(enabled)
        }

        /** Enables or bypasses the multi-band equalizer node within the active DSP chain. */
        fun onEqualizerEnabledChanged(enabled: Boolean) {
            audioEffectsController.setEqualizerEnabled(enabled)
        }

        /** Updates gain in millibels for [bandIndex], clamped to hardware bounds. */
        fun onBandLevelChanged(
            bandIndex: Int,
            levelMb: Int,
        ) {
            val state = audioEffectsController.state.value
            val clamped =
                levelMb.coerceIn(
                    state.capabilities.minBandLevelMb,
                    state.capabilities.maxBandLevelMb,
                )
            audioEffectsController.setBandLevel(bandIndex = bandIndex, levelMb = clamped)
        }

        /** Enables or bypasses the Bass Boost node. */
        fun onBassBoostEnabledChanged(enabled: Boolean) {
            audioEffectsController.setBassBoostEnabled(enabled)
        }

        /** Updates Bass Boost strength (`0..1000`). */
        fun onBassBoostStrengthChanged(strength: Int) {
            audioEffectsController.setBassBoostStrength(strength.coerceIn(0, MAX_EFFECT_STRENGTH))
        }

        /** Enables or bypasses the Virtualizer node. */
        fun onVirtualizerEnabledChanged(enabled: Boolean) {
            audioEffectsController.setVirtualizerEnabled(enabled)
        }

        /** Updates Virtualizer strength (`0..1000`). */
        fun onVirtualizerStrengthChanged(strength: Int) {
            audioEffectsController.setVirtualizerStrength(strength.coerceIn(0, MAX_EFFECT_STRENGTH))
        }

        /** Enables or bypasses the Loudness Enhancer node. */
        fun onLoudnessEnabledChanged(enabled: Boolean) {
            audioEffectsController.setLoudnessEnhancerEnabled(enabled)
        }

        /** Updates Loudness Enhancer target gain in millibels (`0..3000`). */
        fun onLoudnessGainChanged(gainMb: Int) {
            audioEffectsController.setLoudnessGainMb(gainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB))
        }

        /** Resets all equalizer bands to 0 dB (flat response). */
        fun onResetFlat() {
            audioEffectsController.resetBandsToFlat()
        }

        /** Applies a hardware-provided preset by index. */
        fun onSystemPresetSelected(presetIndex: Int) {
            audioEffectsController.selectSystemPreset(presetIndex)
        }

        /** Applies a user-saved custom preset by ID. */
        fun onCustomPresetSelected(presetId: String) {
            audioEffectsController.selectCustomPreset(presetId)
        }

        /** Saves the current EQ curve and audio effects as a named custom preset. */
        fun onSaveCustomPreset(name: String) {
            audioEffectsController.saveCustomPreset(name)
        }

        /** Deletes a user-saved custom preset by ID. */
        fun onDeleteCustomPreset(presetId: String) {
            audioEffectsController.deleteCustomPreset(presetId)
        }
    }

private fun AudioEffectsState.toEqualizerUiState(): EqualizerUiState {
    val bands = buildBandItems()
    val presets = buildPresetChips()
    val clampedBass = bassBoostStrength.coerceIn(0, MAX_EFFECT_STRENGTH)
    val clampedVirt = virtualizerStrength.coerceIn(0, MAX_EFFECT_STRENGTH)
    val clampedLoudness = loudnessGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
    return EqualizerUiState(
        audioSessionId = audioSessionId,
        isEffectsEnabled = isEffectsEnabled,
        isEqualizerEnabled = isEqualizerEnabled,
        isSessionAttached = isAttached,
        isEqualizerSupported = !isAttached || capabilities.equalizerSupported,
        minBandLevelMb = capabilities.minBandLevelMb,
        maxBandLevelMb = capabilities.maxBandLevelMb,
        bands = bands,
        presets = presets,
        bassBoostSupported = !isAttached || capabilities.bassBoostSupported,
        bassBoostEnabled = bassBoostEnabled,
        bassBoostStrength = clampedBass,
        bassBoostPercentLabel = formatStrengthPercent(clampedBass),
        virtualizerSupported = !isAttached || capabilities.virtualizerSupported,
        virtualizerEnabled = virtualizerEnabled,
        virtualizerStrength = clampedVirt,
        virtualizerPercentLabel = formatStrengthPercent(clampedVirt),
        loudnessSupported = !isAttached || capabilities.loudnessEnhancerSupported,
        loudnessEnabled = loudnessEnhancerEnabled,
        loudnessGainMb = clampedLoudness,
        maxLoudnessGainMb = MAX_LOUDNESS_GAIN_MB,
        loudnessDbLabel = formatDecibels(clampedLoudness),
    )
}

private fun AudioEffectsState.buildBandItems(): List<EqualizerBandUi> =
    bandLevelsMb.mapIndexed { index, levelMb ->
        val clampedLevel =
            levelMb.coerceIn(
                capabilities.minBandLevelMb,
                capabilities.maxBandLevelMb,
            )
        val frequencyHz = capabilities.centerFrequenciesHz.getOrElse(index) { 0 }
        EqualizerBandUi(
            index = index,
            centerFrequencyHz = frequencyHz,
            frequencyLabel = formatFrequencyLabel(frequencyHz),
            levelMb = clampedLevel,
            levelDbText = formatCompactDecibels(clampedLevel),
        )
    }

private fun AudioEffectsState.buildPresetChips(): List<EqPresetChipUi> {
    val customChips =
        customPresets.map { preset ->
            EqPresetChipUi(
                key = "custom:${preset.id}",
                label = preset.name,
                selected = activeCustomPresetId == preset.id,
                isCustom = true,
                customId = preset.id,
            )
        }
    val systemChips =
        capabilities.systemPresets.mapIndexed { index, name ->
            EqPresetChipUi(
                key = "system:$index",
                label = name,
                selected = activeCustomPresetId == null && activeSystemPresetIndex == index,
                isCustom = false,
                systemIndex = index,
            )
        }
    return customChips + systemChips
}
