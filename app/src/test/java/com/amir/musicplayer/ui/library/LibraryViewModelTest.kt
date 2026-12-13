package com.amir.musicplayer.ui.library

import app.cash.turbine.test
import com.amir.musicplayer.R
import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.ScanState
import com.amir.musicplayer.domain.usecase.ObserveLibraryUseCase
import com.amir.musicplayer.domain.usecase.RescanLibraryUseCase
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.playback.PlaybackError
import com.amir.musicplayer.playback.RepeatMode
import com.amir.musicplayer.testing.FakeLibraryRepository
import com.amir.musicplayer.testing.FakeLibrarySyncController
import com.amir.musicplayer.testing.FakePlaybackServiceNoticeStore
import com.amir.musicplayer.testing.FakePlayerController
import com.amir.musicplayer.testing.FakePlaylistRepository
import com.amir.musicplayer.testing.FakeSettingsRepository
import com.amir.musicplayer.testing.MainDispatcherRule
import com.amir.musicplayer.testing.aTrack
import com.amir.musicplayer.testing.anAlbum
import com.amir.musicplayer.testing.anArtist
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LibraryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `formats track duration into minutes and seconds`() {
        assertEquals("0:00", formatDurationMs(0L))
        assertEquals("0:00", formatDurationMs(-500L))
        assertEquals("0:09", formatDurationMs(9_000L))
        assertEquals("4:03", formatDurationMs(243_000L))
    }

    @Test
    fun `emits ready state and switches tabs cleanly`() =
        runTest {
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value = listOf(aTrack(id = 1L, title = "Aurora", durationMs = 243_000L))
                    albumsFlow.value = listOf(anAlbum(id = 100L, title = "Skyline", trackCount = 1))
                    artistsFlow.value = listOf(anArtist(id = 10L, name = "Aether", trackCount = 1))
                }
            val syncController = FakeLibrarySyncController()
            val viewModel = createViewModel(repo = repo, syncController = syncController)

            viewModel.uiState.test {
                val initial = awaitItem() as LibraryUiState.Ready
                assertEquals(1, initial.tracks.size)
                assertEquals("4:03", initial.tracks.first().formattedDuration)
                assertEquals(LibraryTab.SONGS, initial.selectedTab)
                assertEquals(30, initial.minDurationSeconds)

                viewModel.onPermissionGranted()
                assertEquals(1, syncController.startedCount)

                viewModel.selectTab(LibraryTab.ALBUMS)
                val albumsState = awaitItem() as LibraryUiState.Ready
                assertEquals(LibraryTab.ALBUMS, albumsState.selectedTab)
                assertEquals(1, albumsState.albums.size)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `rescan permission denial emits revocation event and error banner`() =
        runTest {
            val repo =
                FakeLibraryRepository().apply {
                    nextRescanOutcome = Outcome.Failure(AppError.PermissionDenied)
                }
            val viewModel = createViewModel(repo = repo)

            viewModel.uiState.test {
                awaitItem()
                viewModel.permissionRevokedEvents.test {
                    viewModel.onRescan()
                    assertEquals(Unit, awaitItem())
                }
                val errorState = awaitItem() as LibraryUiState.Ready
                val banner = errorState.scanBanner as ScanBannerState.Error
                assertEquals(R.string.error_permission_revoked, banner.messageRes)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `toggle favorite updates track state and surfaces storage failure`() =
        runTest {
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value = listOf(aTrack(id = 5L, isFavorite = false))
                }
            val viewModel = createViewModel(repo = repo)

            viewModel.uiState.test {
                val initial = awaitItem() as LibraryUiState.Ready
                assertEquals(false, initial.tracks.first().isFavorite)

                viewModel.onToggleFavorite(5L)
                val favorited = awaitItem() as LibraryUiState.Ready
                assertEquals(true, favorited.tracks.first().isFavorite)

                repo.nextFavoriteOutcome = Outcome.Failure(AppError.StorageFailed)
                viewModel.onToggleFavorite(5L)
                val failed = awaitItem() as LibraryUiState.Ready
                val banner = failed.scanBanner as ScanBannerState.Error
                assertEquals(R.string.error_storage_failed, banner.messageRes)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `scanning state maps to scanning banner and returns to hidden when idle`() =
        runTest {
            val repo = FakeLibraryRepository()
            val viewModel = createViewModel(repo = repo)

            viewModel.uiState.test {
                val idle = awaitItem() as LibraryUiState.Ready
                assertTrue(idle.scanBanner is ScanBannerState.Hidden)

                repo.emitScanState(ScanState.Scanning(done = 0, total = 25))
                val scanning = awaitItem() as LibraryUiState.Ready
                assertEquals(ScanBannerState.Scanning(discoveredCount = 25), scanning.scanBanner)

                repo.emitScanState(ScanState.Idle)
                val done = awaitItem() as LibraryUiState.Ready
                assertTrue(done.scanBanner is ScanBannerState.Hidden)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `tapping track plays visible list and transport controls delegate to player`() =
        runTest {
            val first = aTrack(id = 1L, title = "Track A")
            val second = aTrack(id = 2L, title = "Track B")
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value = listOf(first, second)
                }
            val player = FakePlayerController()
            val viewModel = createViewModel(repo = repo, playerController = player)

            viewModel.uiState.test {
                awaitItem()

                viewModel.onTrackSelected(1)
                assertEquals(listOf(first, second), player.lastPlayTracks)
                assertEquals(1, player.lastPlayIndex)

                viewModel.onTogglePlayPause()
                assertEquals(1, player.togglePlayPauseCalls)

                viewModel.onNext()
                assertEquals(1, player.nextCalls)

                viewModel.onPrevious()
                assertEquals(1, player.previousCalls)

                viewModel.onSeekTo(12_500L)
                assertEquals(12_500L, player.lastSeekMs)

                viewModel.onCycleRepeatMode()
                assertEquals(RepeatMode.All, player.lastRepeatMode)
                viewModel.onCycleRepeatMode()
                assertEquals(RepeatMode.One, player.lastRepeatMode)
                viewModel.onCycleRepeatMode()
                assertEquals(RepeatMode.Off, player.lastRepeatMode)

                viewModel.onToggleShuffle()
                assertEquals(true, player.lastShuffleEnabled)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `playback errors map to localized snackbar message resources`() =
        runTest {
            val player = FakePlayerController()
            val viewModel = createViewModel(repo = FakeLibraryRepository(), playerController = player)

            viewModel.playbackErrorEvents.test {
                player.emitError(PlaybackError.TrackUnplayable(trackId = 99L))
                assertEquals(R.string.playback_error_skipped_unplayable, awaitItem())

                player.emitError(PlaybackError.Generic)
                assertEquals(R.string.playback_error_generic, awaitItem())

                player.emitError(PlaybackError.PermissionDenied)
                assertEquals(R.string.error_permission_revoked, awaitItem())

                cancelAndIgnoreRemainingEvents()
            }

            viewModel.permissionRevokedEvents.test {
                assertEquals(Unit, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `playlist CRUD and favorites count update ui state and emit toast`() =
        runTest {
            val track = aTrack(id = 7L, title = "Solstice", isFavorite = true)
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value = listOf(track)
                }
            val playlistRepo =
                FakePlaylistRepository().apply {
                    availableTracks = listOf(track)
                }
            val viewModel = createViewModel(repo = repo, playlistRepo = playlistRepo)

            viewModel.uiState.test {
                val initial = awaitItem() as LibraryUiState.Ready
                assertEquals(1, initial.favoritesCount)
                assertTrue(initial.playlists.isEmpty())

                viewModel.playlistMessageEvents.test {
                    viewModel.onCreatePlaylist(title = "Roadtrip", initialTrackId = 7L)
                    val toast = awaitItem()
                    assertEquals(R.string.playlists_added_toast, toast.messageRes)
                    assertEquals("Roadtrip", toast.playlistTitle)
                }

                val created = awaitItem() as LibraryUiState.Ready
                assertEquals(1, created.playlists.size)
                assertEquals("Roadtrip", created.playlists.first().title)
                assertEquals(1, created.playlists.first().trackCount)

                val playlistId = created.playlists.first().id
                viewModel.onRenamePlaylist(playlistId = playlistId, title = "Night Drive")
                val renamed = awaitItem() as LibraryUiState.Ready
                assertEquals("Night Drive", renamed.playlists.first().title)

                viewModel.onDeletePlaylist(playlistId)
                val deleted = awaitItem() as LibraryUiState.Ready
                assertTrue(deleted.playlists.isEmpty())

                cancelAndIgnoreRemainingEvents()
            }
        }

    private fun createViewModel(
        repo: FakeLibraryRepository,
        playlistRepo: FakePlaylistRepository = FakePlaylistRepository(),
        syncController: FakeLibrarySyncController = FakeLibrarySyncController(),
        playerController: FakePlayerController = FakePlayerController(),
    ): LibraryViewModel =
        LibraryViewModel(
            observeLibrary = ObserveLibraryUseCase(repo),
            rescanLibrary = RescanLibraryUseCase(repo),
            toggleFavorite = ToggleFavoriteUseCase(repo),
            libraryRepository = repo,
            playlistRepository = playlistRepo,
            settingsRepository = FakeSettingsRepository(),
            syncController = syncController,
            playerController = playerController,
            serviceNoticeStore = FakePlaybackServiceNoticeStore(),
        )
}
