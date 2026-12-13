package com.amir.musicplayer.ui.equalizer

import android.media.audiofx.AudioEffect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EqualizerScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `renders 5-band frequency labels, dB range, and auxiliary effects`() {
        setEqualizerContent()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("5-band equalizer"))
        composeRule.onNodeWithText("5-band equalizer").assertIsDisplayed()
        composeRule.onNodeWithText("-15.0 dB to +15.0 dB").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("60 Hz"))
        composeRule.onNodeWithText("60 Hz").assertIsDisplayed()
        composeRule.onNodeWithText("3.6 kHz").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("14 kHz").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+3.0").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Bass boost"))
        composeRule.onNodeWithText("Bass boost").assertIsDisplayed()
        composeRule.onNodeWithText("50%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Virtualizer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Loudness enhancer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+6.0 dB").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("System equalizer"))
        composeRule.onNodeWithText("System equalizer").assertIsDisplayed()
    }

    @Test
    fun `renders presets, opens save custom preset dialog, and triggers reset flat`() {
        var resetClicked = false
        var savedPresetName = ""
        setEqualizerContent(
            callbacks =
                EqualizerCallbacks(
                    onSaveCustomPreset = { savedPresetName = it },
                    onResetFlat = { resetClicked = true },
                ),
        )

        composeRule.onNodeWithText("Presets").assertIsDisplayed()
        composeRule.onNodeWithText("Custom Warm").assertIsDisplayed()
        composeRule.onNodeWithText("Rock").assertIsDisplayed()
        composeRule.onNodeWithText("Save preset").performClick()
        composeRule.onNodeWithText("Preset name").performTextInput("Studio")
        composeRule.onNodeWithText("Save").performClick()
        assertEquals("Studio", savedPresetName)

        composeRule.onNodeWithText("Reset").performClick()
        assertTrue(resetClicked)
    }

    @Test
    fun `builds system equalizer delegation intent with audio session and music content type`() {
        val intent = buildSystemEqualizerIntent(packageName = "com.amir.musicplayer", audioSessionId = 99)

        assertEquals(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL, intent.action)
        assertEquals("com.amir.musicplayer", intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME))
        assertEquals(AudioEffect.CONTENT_TYPE_MUSIC, intent.getIntExtra(AudioEffect.EXTRA_CONTENT_TYPE, -1))
        assertEquals(99, intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1))
    }

    private fun setEqualizerContent(callbacks: EqualizerCallbacks = EqualizerCallbacks()) {
        composeRule.setContent {
            SoulPlayTheme {
                EqualizerScreen(
                    uiState = sampleEqualizerUiState(),
                    bottomContentPadding = 0.dp,
                    onBack = {},
                    callbacks = callbacks,
                )
            }
        }
    }

    private fun sampleEqualizerUiState(): EqualizerUiState =
        EqualizerUiState(
            audioSessionId = 77,
            isEffectsEnabled = true,
            isSessionAttached = true,
            bassBoostEnabled = true,
            bassBoostStrength = 500,
            bassBoostPercentLabel = "50%",
            virtualizerEnabled = true,
            virtualizerStrength = 250,
            virtualizerPercentLabel = "25%",
            loudnessEnabled = true,
            loudnessGainMb = 600,
            loudnessDbLabel = "+6.0 dB",
            presets =
                listOf(
                    EqPresetChipUi("custom:1", "Custom Warm", selected = true, isCustom = true, customId = "1"),
                    EqPresetChipUi("system:0", "Rock", selected = false, isCustom = false, systemIndex = 0),
                ),
            bands =
                listOf(
                    EqualizerBandUi(0, 60, "60 Hz", 300, "+3.0"),
                    EqualizerBandUi(1, 230, "230 Hz", 0, "0.0"),
                    EqualizerBandUi(2, 910, "910 Hz", -200, "-2.0"),
                    EqualizerBandUi(3, 3_600, "3.6 kHz", 100, "+1.0"),
                    EqualizerBandUi(4, 14_000, "14 kHz", 400, "+4.0"),
                ),
        )
}
