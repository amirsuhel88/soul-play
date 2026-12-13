package com.amir.musicplayer.ui.nowplaying

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.amir.musicplayer.domain.model.LyricLine
import com.amir.musicplayer.domain.model.LyricWord
import com.amir.musicplayer.domain.model.LyricsSource
import com.amir.musicplayer.domain.model.TrackLyrics
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LyricsPanelUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `highlights active karaoke word line and seeks on line tap`() {
        val synced =
            TrackLyrics.Synchronized(
                source = LyricsSource.IMPORTED_LRC,
                lines =
                    listOf(
                        LyricLine(timestampMs = 1_000L, text = "Intro line"),
                        LyricLine(
                            timestampMs = 4_000L,
                            text = "Sing along now",
                            words =
                                listOf(
                                    LyricWord(4_000L, "Sing "),
                                    LyricWord(4_500L, "along "),
                                    LyricWord(5_000L, "now"),
                                ),
                        ),
                        LyricLine(timestampMs = 9_000L, text = "Bridge line"),
                    ),
            )
        val seekFlow = MutableStateFlow(SeekUiState(positionMs = 4_750L, durationMs = 60_000L))
        var seekedMs: Long? = null

        composeRule.setContent {
            SoulPlayTheme {
                Surface {
                    LyricsPanel(
                        lyricsState = LyricsUiState(trackId = 1L, lyrics = synced),
                        seekFlow = seekFlow,
                        interactive = true,
                        onSeekToTimestamp = { seekedMs = it },
                        onImportLrcText = {},
                        onSearchOnline = {},
                        onClearCachedLyrics = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Imported .lrc").assertIsDisplayed()
        composeRule.onNodeWithText("Sing along now").assertIsSelected()
        composeRule.onNodeWithText("Bridge line").performClick()
        assertEquals(9_000L, seekedMs)
    }

    @Test
    fun `shows unsynchronized view and unavailable actions cleanly`() {
        val seekFlow = MutableStateFlow(SeekUiState())
        var searchClicks = 0

        composeRule.setContent {
            SoulPlayTheme {
                Surface {
                    LyricsPanel(
                        lyricsState = LyricsUiState(trackId = 2L, lyrics = TrackLyrics.Unavailable),
                        seekFlow = seekFlow,
                        interactive = true,
                        onSeekToTimestamp = {},
                        onImportLrcText = {},
                        onSearchOnline = { searchClicks++ },
                        onClearCachedLyrics = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("No lyrics found").assertIsDisplayed()
        composeRule.onNodeWithText("Search online").performClick()
        assertEquals(1, searchClicks)
    }
}
