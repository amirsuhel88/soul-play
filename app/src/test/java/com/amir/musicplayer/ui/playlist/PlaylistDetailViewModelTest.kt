package com.amir.musicplayer.ui.playlist

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.testing.FakeLibraryRepository
import com.amir.musicplayer.testing.FakePlayerController
import com.amir.musicplayer.testing.FakePlaylistRepository
import com.amir.musicplayer.testing.MainDispatcherRule
import com.amir.musicplayer.testing.aTrack
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaylistDetailViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `loads playlist tracks, reorders, removes, plays, and deletes`() =
        runTest {
            val t1 = aTrack(id = 1L, title = "Alpha")
            val t2 = aTrack(id = 2L, title = "Beta")
            val libraryRepo =
                FakeLibraryRepository().apply {
                    tracksFlow.value = listOf(t1, t2)
                }
            val playlistRepo =
                FakePlaylistRepository().apply {
                    availableTracks = listOf(t1, t2)
                }
            playlistRepo.createPlaylist(title = "Focus", initialTrackIds = listOf(1L, 2L))
            val player = FakePlayerController()
            val viewModel =
                PlaylistDetailViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("playlistId" to 1L)),
                    playlistRepository = playlistRepo,
                    toggleFavorite = ToggleFavoriteUseCase(libraryRepo),
                    playerController = player,
                )

            viewModel.uiState.test {
                val content = awaitItem() as PlaylistDetailUiState.Content
                assertEquals("Focus", content.title)
                assertEquals(listOf(1L, 2L), content.tracks.map { it.id })

                viewModel.playAll()
                assertEquals(listOf(t1, t2), player.lastPlayTracks)
                assertEquals(false, player.lastShuffleEnabled)
                val playing = awaitItem() as PlaylistDetailUiState.Content
                assertEquals(1L, playing.activeTrackId)

                viewModel.shufflePlay()
                assertEquals(true, player.lastShuffleEnabled)

                viewModel.moveTrackDown(0)
                val reordered = awaitItem() as PlaylistDetailUiState.Content
                assertEquals(listOf(2L, 1L), reordered.tracks.map { it.id })

                viewModel.removeTrack(2L)
                val removed = awaitItem() as PlaylistDetailUiState.Content
                assertEquals(listOf(1L), removed.tracks.map { it.id })

                var deletedCalled = false
                viewModel.deletePlaylist { deletedCalled = true }
                val missing = awaitItem()
                assertTrue(deletedCalled)
                assertTrue(missing is PlaylistDetailUiState.Missing)

                cancelAndIgnoreRemainingEvents()
            }
        }
}
