package com.amir.musicplayer.ui.nowplaying

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.amir.musicplayer.domain.model.ThemeMode
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.playback.PcmSpectrumBridge
import com.amir.musicplayer.playback.PositionState
import com.amir.musicplayer.testing.FakeLibraryRepository
import com.amir.musicplayer.testing.FakePlayerController
import com.amir.musicplayer.testing.FakeSettingsRepository
import com.amir.musicplayer.testing.aTrack
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import com.amir.musicplayer.ui.theme.ThemeUiState
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NowPlayingSheetUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `mini player appears when track loaded, expands on tap, and applies red green blue seeds`() {
        val track = aTrack(id = 1L, title = "Crimson Sky", artistName = "Solaris", albumTitle = "Prism")
        val repo = FakeLibraryRepository().apply { tracksFlow.value = listOf(track) }
        val player =
            FakePlayerController().apply {
                play(listOf(track), startIndex = 0)
                positionFlow.value = PositionState(positionMs = 45_000L, durationMs = 180_000L)
            }
        val vm =
            NowPlayingViewModel(
                player = player,
                toggleFavorite = ToggleFavoriteUseCase(repo),
                spectrumBridge = PcmSpectrumBridge(),
                settingsRepository = FakeSettingsRepository(),
            )

        // Drive frame clock manually because the live 60/120fps visualizer runs while playing.
        composeRule.mainClock.autoAdvance = false

        var activeSeed by mutableIntStateOf(Color.Red.toArgb())
        var observedPrimary by mutableIntStateOf(0)

        composeRule.setContent {
            SoulPlayTheme(
                themeState = ThemeUiState(seed = activeSeed, themeMode = ThemeMode.ALBUM_ART),
                darkTheme = true,
            ) {
                observedPrimary = MaterialTheme.colorScheme.primary.toArgb()
                NowPlayingSheet(
                    onOpenSettings = {},
                    onShowPlaceholderMessage = {},
                    viewModel = vm,
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(700L)
        val redPrimary = observedPrimary
        composeRule.onNodeWithText("Crimson Sky").assertIsDisplayed()
        composeRule.onNodeWithText("Solaris").assertIsDisplayed()

        composeRule.onNodeWithText("Crimson Sky").performClick()
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.onNodeWithContentDescription("Collapse player").assertIsDisplayed()
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).assertExists()

        activeSeed = Color.Green.toArgb()
        composeRule.mainClock.advanceTimeBy(700L)
        val greenPrimary = observedPrimary

        activeSeed = Color.Blue.toArgb()
        composeRule.mainClock.advanceTimeBy(700L)
        val bluePrimary = observedPrimary

        assertNotEquals(redPrimary, greenPrimary)
        assertNotEquals(greenPrimary, bluePrimary)
    }
}
