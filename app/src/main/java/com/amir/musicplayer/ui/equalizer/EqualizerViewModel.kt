package com.amir.musicplayer.ui.equalizer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amir.musicplayer.domain.model.AudioEffectsState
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

        /** Enables or bypasses the equalizer and DSP effects chain. */
        fun onEffectsEnabledChanged(enabled: Boolean) {
            audioEffectsController.setEffectsEnabled(enabled)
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

        /** Resets all equalizer bands to 0 dB (flat response). */
        fun onResetFlat() {
            audioEffectsController.resetBandsToFlat()
        }
    }

private fun AudioEffectsState.toEqualizerUiState(): EqualizerUiState {
    val bands =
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
    return EqualizerUiState(
        isEffectsEnabled = isEffectsEnabled,
        isSessionAttached = isAttached,
        isEqualizerSupported = !isAttached || capabilities.equalizerSupported,
        minBandLevelMb = capabilities.minBandLevelMb,
        maxBandLevelMb = capabilities.maxBandLevelMb,
        bands = bands,
    )
}
