package com.amir.musicplayer.ui.library

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.ui.navigation.AppLayout
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `renders songs, album grid navigation, and search input callbacks`() {
        var clickedAlbumId = -1L
        var lastQuery = ""

        composeRule.setContent {
            TestLibraryHost(
                onAlbumClick = { clickedAlbumId = it },
                onQueryChanged = { lastQuery = it },
            )
        }

        composeRule.onNodeWithText("Midnight Echo").assertIsDisplayed()
        composeRule.onNodeWithText("Albums").performClick()
        composeRule.onNodeWithText("Horizon").performClick()
        assertEquals(10L, clickedAlbumId)

        composeRule.onNodeWithContentDescription("Search songs").performClick()
        composeRule.onNodeWithText("Search songs or artists…").performTextInput("Midnight")
        assertEquals("Midnight", lastQuery)
    }

    @Composable
    private fun TestLibraryHost(
        onAlbumClick: (Long) -> Unit,
        onQueryChanged: (String) -> Unit,
    ) {
        SoulPlayTheme {
            var selectedTab by remember { mutableStateOf(LibraryTab.SONGS) }
            var searchExpanded by remember { mutableStateOf(false) }
            var query by remember { mutableStateOf("") }
            LibraryScreen(
                uiState =
                    LibraryUiState.Ready(
                        tracks = sampleTracks(),
                        albums = sampleAlbums(),
                        artists = emptyList(),
                        selectedTab = selectedTab,
                        minDurationSeconds = 30,
                        scanBanner = ScanBannerState.Hidden,
                        searchQuery = query,
                        isSearchExpanded = searchExpanded,
                    ),
                appLayout = AppLayout(isCompactWidth = true),
                bottomContentPadding = 0.dp,
                snackbarHostState = remember { SnackbarHostState() },
                onSelectTab = { selectedTab = it },
                onSearchQueryChange = {
                    query = it
                    onQueryChanged(it)
                },
                onSearchExpandedChange = { searchExpanded = it },
                onRescan = {},
                onToggleFavorite = {},
                onTrackClick = {},
                onAlbumClick = onAlbumClick,
                onArtistClick = {},
                onOpenSettings = {},
            )
        }
    }

    private fun sampleTracks(): List<TrackUiModel> =
        listOf(
            TrackUiModel(
                id = 1L,
                title = "Midnight Echo",
                artistName = "Aether",
                albumTitle = "Horizon",
                formattedDuration = "3:41",
                albumArt = AlbumArt(10L, "", "Horizon"),
                isFavorite = false,
            ),
        )

    private fun sampleAlbums(): List<AlbumUiModel> =
        listOf(
            AlbumUiModel(
                id = 10L,
                title = "Horizon",
                artistName = "Aether",
                trackCount = 8,
                albumArt = AlbumArt(10L, "", "Horizon"),
            ),
        )
}
