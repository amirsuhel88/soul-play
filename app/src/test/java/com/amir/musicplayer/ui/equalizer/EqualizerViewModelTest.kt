package com.amir.musicplayer.ui.equalizer

import app.cash.turbine.test
import com.amir.musicplayer.testing.FakeAudioEffectsController
import com.amir.musicplayer.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EqualizerViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `maps band frequencies, decibel text, and clamps out-of-range levels`() =
        runTest {
            val controller = FakeAudioEffectsController()
            val viewModel = EqualizerViewModel(controller)

            viewModel.uiState.test {
                val initial = awaitItem()
                assertEquals(5, initial.bands.size)
                assertEquals("60 Hz", initial.bands[0].frequencyLabel)
                assertEquals("3.6 kHz", initial.bands[3].frequencyLabel)
                assertEquals("14 kHz", initial.bands[4].frequencyLabel)

                viewModel.onEffectsEnabledChanged(true)
                val enabledState = awaitItem()
                assertTrue(enabledState.isEffectsEnabled)

                viewModel.onBandLevelChanged(bandIndex = 0, levelMb = 9_999)
                val boosted = awaitItem()
                assertEquals(1_500, boosted.bands[0].levelMb)
                assertEquals("+15.0", boosted.bands[0].levelDbText)

                viewModel.onBandLevelChanged(bandIndex = 1, levelMb = -9_999)
                val cut = awaitItem()
                assertEquals(-1_500, cut.bands[1].levelMb)
                assertEquals("-15.0", cut.bands[1].levelDbText)

                viewModel.onResetFlat()
                val reset = awaitItem()
                assertTrue(reset.bands.all { it.levelMb == 0 })

                viewModel.onEqualizerEnabledChanged(false)
                assertEquals(false, awaitItem().isEqualizerEnabled)

                viewModel.onBassBoostEnabledChanged(true)
                assertTrue(awaitItem().bassBoostEnabled)
                viewModel.onBassBoostStrengthChanged(500)
                val bass = awaitItem()
                assertEquals(500, bass.bassBoostStrength)
                assertEquals("50%", bass.bassBoostPercentLabel)

                viewModel.onVirtualizerEnabledChanged(true)
                assertTrue(awaitItem().virtualizerEnabled)
                viewModel.onVirtualizerStrengthChanged(750)
                val virt = awaitItem()
                assertEquals(750, virt.virtualizerStrength)
                assertEquals("75%", virt.virtualizerPercentLabel)

                viewModel.onLoudnessEnabledChanged(true)
                assertTrue(awaitItem().loudnessEnabled)
                viewModel.onLoudnessGainChanged(1_200)
                val loud = awaitItem()
                assertEquals(1_200, loud.loudnessGainMb)
                assertEquals("+12.0 dB", loud.loudnessDbLabel)

                viewModel.onSystemPresetSelected(1)
                val sysPreset = awaitItem()
                assertTrue(sysPreset.presets.first { it.systemIndex == 1 }.selected)

                viewModel.onSaveCustomPreset("My Bass")
                val saved = awaitItem()
                val customChip = saved.presets.first { it.isCustom && it.label == "My Bass" }
                assertTrue(customChip.selected)

                viewModel.onDeleteCustomPreset(customChip.customId!!)
                val deleted = awaitItem()
                assertTrue(deleted.presets.none { it.isCustom })
            }
        }
}
