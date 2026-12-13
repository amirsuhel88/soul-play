package com.amir.musicplayer.ui.nowplaying

import app.cash.turbine.test
import com.amir.musicplayer.domain.model.LyricLine
import com.amir.musicplayer.domain.model.LyricsSource
import com.amir.musicplayer.domain.model.TrackLyrics
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.playback.PcmSpectrumBridge
import com.amir.musicplayer.playback.PositionState
import com.amir.musicplayer.playback.RepeatMode
import com.amir.musicplayer.playback.SleepTimerState
import com.amir.musicplayer.playback.SleepTimerTarget
import com.amir.musicplayer.testing.FakeLibraryRepository
import com.amir.musicplayer.testing.FakeLyricsRepository
import com.amir.musicplayer.testing.FakePlayerController
import com.amir.musicplayer.testing.FakeSettingsRepository
import com.amir.musicplayer.testing.MainDispatcherRule
import com.amir.musicplayer.testing.aTrack
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NowPlayingViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `exposes separate ui and seek flows and delegates transport actions`() =
        runTest {
            val track1 = aTrack(id = 1L, title = "Aurora", durationMs = 200_000L, isFavorite = false)
            val track2 = aTrack(id = 2L, title = "Solstice", durationMs = 180_000L, isFavorite = true)
            val repo = FakeLibraryRepository().apply { tracksFlow.value = listOf(track1, track2) }
            val player = FakePlayerController()
            val vm = createViewModel(repo = repo, player = player)

            vm.ui.test {
                val initial = awaitItem()
                assertFalse(initial.hasTrack)

                player.play(listOf(track1, track2), startIndex = 0)
                val playing = expectMostRecentItem()
                assertTrue(playing.hasTrack)
                assertEquals("Aurora", playing.title)
                assertEquals(2, playing.queue.size)
                assertTrue(playing.isPlaying)

                vm.onPlayPause()
                assertEquals(1, player.togglePlayPauseCalls)
                assertFalse(expectMostRecentItem().isPlaying)

                vm.onCycleRepeatMode()
                assertEquals(RepeatMode.All, expectMostRecentItem().repeatMode)

                vm.onToggleShuffle()
                assertTrue(expectMostRecentItem().shuffleEnabled)

                vm.onSelectQueueTrack(1)
                val second = expectMostRecentItem()
                assertEquals("Solstice", second.title)

                vm.onNext()
                assertEquals(1, player.nextCalls)
                vm.onPrevious()
                assertEquals(1, player.previousCalls)

                vm.onMoveQueueItem(0, 1)
                assertEquals(0 to 1, player.lastMovedIndices)

                vm.onReshuffleQueue()
                assertEquals(1, player.reshuffleCalls)

                vm.onRemoveQueueItem(0)
                assertEquals(0, player.lastRemovedIndex)

                cancelAndIgnoreRemainingEvents()
            }

            vm.seek.test {
                player.positionFlow.value = PositionState(positionMs = 60_000L, durationMs = 200_000L)
                val updatedSeek = expectMostRecentItem()
                assertEquals("1:00", updatedSeek.positionText)
                assertEquals("3:20", updatedSeek.durationText)
                assertEquals(0.3f, updatedSeek.fraction, 0.01f)

                vm.onSeekFinished(0.5f)
                assertEquals(100_000L, player.lastSeekMs)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `observes track lyrics and supports timestamp seek and online lookup`() =
        runTest {
            val track1 = aTrack(id = 1L, title = "Aurora", durationMs = 200_000L)
            val repo = FakeLibraryRepository().apply { tracksFlow.value = listOf(track1) }
            val player = FakePlayerController()
            val lyricsRepo =
                FakeLyricsRepository(
                    initialLyrics =
                        mapOf(
                            1L to
                                TrackLyrics.Synchronized(
                                    lines = listOf(LyricLine(1_000L, "Aurora line")),
                                    source = LyricsSource.SIDECAR_LRC,
                                ),
                        ),
                )
            val settingsRepo = FakeSettingsRepository()
            val vm =
                NowPlayingViewModel(
                    player = player,
                    toggleFavorite = ToggleFavoriteUseCase(repo),
                    spectrumBridge = PcmSpectrumBridge(),
                    lyricsRepository = lyricsRepo,
                    settingsRepository = settingsRepo,
                    playbackTuningRepository = settingsRepo,
                )

            player.play(listOf(track1), startIndex = 0)
            vm.onSeekToTimestamp(12_345L)
            assertEquals(12_345L, player.lastSeekMs)

            vm.lyrics.test {
                val item = expectMostRecentItem()
                assertEquals(1L, item.trackId)
                assertTrue(item.lyrics is TrackLyrics.Synchronized)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `manages sleep timer presets, end-of-track, cancel, and speed-pitch persistence`() =
        runTest {
            val repo = FakeLibraryRepository()
            val player = FakePlayerController()
            val settingsRepo = FakeSettingsRepository()
            val vm = createViewModel(repo = repo, player = player, settingsRepo = settingsRepo)

            vm.ui.test {
                awaitItem()

                vm.onSetSleepTimer(SleepTimerTarget.Countdown(25 * 60_000L))
                assertEquals(25 * 60_000L, player.lastSleepTimerDurationMs)
                assertTrue(expectMostRecentItem().sleepTimerState is SleepTimerState.Countdown)

                vm.onSetSleepTimer(SleepTimerTarget.EndOfTrack)
                assertEquals(SleepTimerState.EndOfTrack, expectMostRecentItem().sleepTimerState)

                vm.onSetSleepTimer(SleepTimerTarget.Off)
                assertEquals(SleepTimerState.Off, expectMostRecentItem().sleepTimerState)

                vm.onSetPlaybackParameters(speed = 1.5f, pitch = 0.9f)
                val updated = expectMostRecentItem()
                assertEquals(1.5f, updated.playbackSpeed, 0.001f)
                assertEquals(0.9f, updated.playbackPitch, 0.001f)
                assertEquals(1.5f, settingsRepo.playbackTuningFlow.value.speed, 0.001f)
                assertEquals(0.9f, settingsRepo.playbackTuningFlow.value.pitch, 0.001f)

                cancelAndIgnoreRemainingEvents()
            }
        }

    private fun createViewModel(
        repo: FakeLibraryRepository,
        player: FakePlayerController,
        lyricsRepository: FakeLyricsRepository = FakeLyricsRepository(),
        settingsRepo: FakeSettingsRepository = FakeSettingsRepository(),
    ): NowPlayingViewModel =
        NowPlayingViewModel(
            player = player,
            toggleFavorite = ToggleFavoriteUseCase(repo),
            spectrumBridge = PcmSpectrumBridge(),
            lyricsRepository = lyricsRepository,
            settingsRepository = settingsRepo,
            playbackTuningRepository = settingsRepo,
        )
}
