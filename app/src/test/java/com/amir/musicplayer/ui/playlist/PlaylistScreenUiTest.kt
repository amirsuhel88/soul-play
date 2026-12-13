package com.amir.musicplayer.ui.playlist

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.ui.library.LibraryPlaylistActions
import com.amir.musicplayer.ui.library.LibraryScreen
import com.amir.musicplayer.ui.library.LibraryTab
import com.amir.musicplayer.ui.library.LibraryUiState
import com.amir.musicplayer.ui.library.PlaylistUiModel
import com.amir.musicplayer.ui.library.ScanBannerState
import com.amir.musicplayer.ui.library.TrackUiModel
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
class PlaylistScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `playlists tab renders favorites smart playlist and user playlists`() {
        var clickedFavorites = false
        var clickedPlaylistId = -1L

        composeRule.setContent {
            SoulPlayTheme {
                LibraryScreen(
                    uiState =
                        LibraryUiState.Ready(
                            tracks = emptyList(),
                            albums = emptyList(),
                            artists = emptyList(),
                            selectedTab = LibraryTab.PLAYLISTS,
                            minDurationSeconds = 30,
                            scanBanner = ScanBannerState.Hidden,
                            playlists =
                                listOf(
                                    PlaylistUiModel(
                                        id = 42L,
                                        title = "Morning Run",
                                        trackCount = 5,
                                        albumArt = null,
                                    ),
                                ),
                            favoritesCount = 3,
                        ),
                    appLayout = AppLayout(isCompactWidth = true),
                    bottomContentPadding = 0.dp,
                    snackbarHostState = remember { SnackbarHostState() },
                    onSelectTab = {},
                    onSearchQueryChange = {},
                    onSearchExpandedChange = {},
                    onRescan = {},
                    onToggleFavorite = {},
                    onTrackClick = {},
                    onAlbumClick = {},
                    onArtistClick = {},
                    onOpenSettings = {},
                    playlistActions =
                        LibraryPlaylistActions(
                            onFavoritesClick = { clickedFavorites = true },
                            onPlaylistClick = { clickedPlaylistId = it },
                        ),
                )
            }
        }

        composeRule.onNodeWithText("Favorites").assertIsDisplayed().performClick()
        assertEquals(true, clickedFavorites)

        composeRule.onNodeWithText("Morning Run").assertIsDisplayed().performClick()
        assertEquals(42L, clickedPlaylistId)
    }

    @Test
    fun `playlist detail screen renders tracks and play controls`() {
        var playAllClicked = false
        var shuffleClicked = false

        composeRule.setContent {
            SoulPlayTheme {
                PlaylistDetailScreen(
                    uiState =
                        PlaylistDetailUiState.Content(
                            playlistId = 1L,
                            title = "Late Night",
                            albumArt = null,
                            tracks =
                                listOf(
                                    TrackUiModel(
                                        id = 9L,
                                        title = "Starlight",
                                        artistName = "Nova",
                                        albumTitle = "Orbit",
                                        formattedDuration = "4:12",
                                        albumArt = AlbumArt(1L, "", "Orbit"),
                                        isFavorite = true,
                                    ),
                                ),
                            activeTrackId = 9L,
                        ),
                    bottomContentPadding = 0.dp,
                    onBack = {},
                    onPlayAll = { playAllClicked = true },
                    onShufflePlay = { shuffleClicked = true },
                    onTrackClick = {},
                    onToggleFavorite = {},
                    onMoveTrackUp = {},
                    onMoveTrackDown = {},
                    onRemoveTrack = {},
                    onRenamePlaylist = {},
                    onDeletePlaylist = {},
                )
            }
        }

        composeRule.onAllNodesWithText("Late Night").assertCountEquals(2)
        composeRule.onNodeWithText("Starlight").assertIsDisplayed()
        composeRule.onNodeWithText("Play all").performClick()
        composeRule.onNodeWithText("Shuffle").performClick()
        assertEquals(true, playAllClicked)
        assertEquals(true, shuffleClicked)
    }
}
