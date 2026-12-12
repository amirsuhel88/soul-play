package com.amir.musicplayer.ui.theme

import android.graphics.Bitmap
import android.graphics.Color
import app.cash.turbine.test
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.data.local.artwork.AlbumArtBitmapLoader
import com.amir.musicplayer.testing.FakePlayerController
import com.amir.musicplayer.testing.FakeSettingsRepository
import com.amir.musicplayer.testing.MainDispatcherRule
import com.amir.musicplayer.testing.aTrack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `changing track emits updated album art seed and caches per albumId`() =
        runTest {
            val player = FakePlayerController()
            val settings = FakeSettingsRepository()
            val redBitmap =
                Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(Color.rgb(220, 30, 50))
                }
            var loadCount = 0
            val loader =
                object : AlbumArtBitmapLoader {
                    override suspend fun load(
                        albumArt: AlbumArt,
                        sizePx: Int,
                    ): Bitmap? {
                        loadCount += 1
                        return if (albumArt.albumId == 10L) redBitmap else null
                    }
                }
            val vm =
                ThemeViewModel(
                    playerController = player,
                    artLoader = loader,
                    seedExtractor = SeedColorExtractor(UnconfinedTestDispatcher(testScheduler)),
                    settingsRepository = settings,
                )

            vm.uiState.test {
                assertEquals(FALLBACK_THEME_SEED, awaitItem().seed)

                player.currentTrackFlow.value = aTrack(id = 1L, albumId = 10L)
                advanceTimeBy(200L)
                runCurrent()
                val themed = awaitItem()
                assertTrue(hslSaturation(themed.seed) > 0.20f)
                assertEquals(1, loadCount)

                // Another track from the same album should hit cache without calling loader again.
                player.currentTrackFlow.value = aTrack(id = 2L, albumId = 10L)
                runCurrent()
                assertEquals(1, loadCount)

                // Track with missing art falls back to FALLBACK_THEME_SEED.
                player.currentTrackFlow.value = aTrack(id = 3L, albumId = 20L)
                advanceTimeBy(200L)
                runCurrent()
                assertEquals(FALLBACK_THEME_SEED, awaitItem().seed)

                cancelAndIgnoreRemainingEvents()
            }
        }
}
