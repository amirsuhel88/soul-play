package com.amir.musicplayer.ui.settings

import app.cash.turbine.test
import com.amir.musicplayer.domain.model.ThemeMode
import com.amir.musicplayer.domain.usecase.RescanLibraryUseCase
import com.amir.musicplayer.testing.FakeLibraryRepository
import com.amir.musicplayer.testing.FakeSettingsRepository
import com.amir.musicplayer.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `updates theme, playback, visualizer, and duration settings and triggers rescan`() =
        runTest {
            val libraryRepo = FakeLibraryRepository()
            val settingsRepo = FakeSettingsRepository()
            val vm =
                SettingsViewModel(
                    settingsRepository = settingsRepo,
                    lyricsPreferencesRepository = settingsRepo,
                    playbackTuningRepository = settingsRepo,
                    rescanLibrary = RescanLibraryUseCase(libraryRepo),
                )

            vm.uiState.test {
                val initial = awaitItem()
                assertEquals(ThemeMode.ALBUM_ART, initial.themeMode)
                assertEquals(30, initial.minDurationSeconds)
                assertTrue(initial.audioOffloadEnabled)
                assertTrue(initial.visualizerEnabled)
                assertFalse(initial.onlineLyricsEnabled)

                vm.onThemeModeSelected(ThemeMode.STATIC)
                assertEquals(ThemeMode.STATIC, awaitItem().themeMode)

                vm.onThemeOnlyOnNowPlayingChanged(true)
                assertTrue(awaitItem().themeOnlyOnNowPlaying)

                vm.onForceDarkNowPlayingChanged(true)
                assertTrue(awaitItem().forceDarkNowPlaying)

                vm.onAudioOffloadChanged(false)
                assertFalse(awaitItem().audioOffloadEnabled)

                vm.onCrossfadeSecondsChanged(8)
                assertEquals(8, awaitItem().crossfadeSeconds)

                vm.onVisualizerEnabledChanged(false)
                assertFalse(awaitItem().visualizerEnabled)

                vm.onOnlineLyricsEnabledChanged(true)
                assertTrue(awaitItem().onlineLyricsEnabled)

                vm.onMinDurationSecondsSelected(15)
                assertEquals(15, awaitItem().minDurationSeconds)
                assertEquals(1, libraryRepo.rescanCalls)

                cancelAndIgnoreRemainingEvents()
            }
        }
}
