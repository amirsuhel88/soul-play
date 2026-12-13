package com.amir.musicplayer.ui.equalizer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.amir.musicplayer.ui.theme.SoulPlayTheme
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
    fun `renders 5-band frequency labels, dB range, and triggers reset flat`() {
        var resetClicked = false
        composeRule.setContent {
            SoulPlayTheme {
                EqualizerScreen(
                    uiState =
                        EqualizerUiState(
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
                            bands =
                                listOf(
                                    EqualizerBandUi(0, 60, "60 Hz", 300, "+3.0"),
                                    EqualizerBandUi(1, 230, "230 Hz", 0, "0.0"),
                                    EqualizerBandUi(2, 910, "910 Hz", -200, "-2.0"),
                                    EqualizerBandUi(3, 3_600, "3.6 kHz", 100, "+1.0"),
                                    EqualizerBandUi(4, 14_000, "14 kHz", 400, "+4.0"),
                                ),
                        ),
                    bottomContentPadding = 0.dp,
                    onBack = {},
                    callbacks = EqualizerCallbacks(onResetFlat = { resetClicked = true }),
                )
            }
        }

        composeRule.onNodeWithText("5-band equalizer").assertIsDisplayed()
        composeRule.onNodeWithText("-15.0 dB to +15.0 dB").assertIsDisplayed()
        composeRule.onNodeWithText("60 Hz").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("3.6 kHz").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("14 kHz").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+3.0").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Bass boost"))
        composeRule.onNodeWithText("Bass boost").assertIsDisplayed()
        composeRule.onNodeWithText("50%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Virtualizer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Loudness enhancer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("+6.0 dB").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Reset").performClick()
        assertTrue(resetClicked)
    }
}
