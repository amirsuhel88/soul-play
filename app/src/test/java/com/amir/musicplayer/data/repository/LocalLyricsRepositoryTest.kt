package com.amir.musicplayer.data.repository

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.amir.musicplayer.data.local.db.AppDatabase
import com.amir.musicplayer.data.lyrics.EmbeddedLyricsExtractor
import com.amir.musicplayer.data.lyrics.LrcParser
import com.amir.musicplayer.data.lyrics.LrclibLyricsClient
import com.amir.musicplayer.data.lyrics.SidecarLyricsReader
import com.amir.musicplayer.domain.model.LyricsSource
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.TrackLyrics
import com.amir.musicplayer.testing.FakeSettingsRepository
import com.amir.musicplayer.testing.MainDispatcherRule
import com.amir.musicplayer.testing.aTrack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalLyricsRepositoryTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: AppDatabase
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        tempDir = File(context.cacheDir, "lyrics_repo_test").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
        tempDir.deleteRecursively()
    }

    @Test
    fun `imports lrc lyrics, prioritizes imported over sidecar, and clears cache cleanly`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Application>()
            val parser = LrcParser()
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val settings = FakeSettingsRepository(initialOnlineLyricsEnabled = false)
            val audioFile = File(tempDir, "song.mp3").apply { writeBytes(byteArrayOf(0, 1, 2)) }
            File(tempDir, "song.lrc").writeText("[00:01.00]Sidecar line")

            val repo =
                LocalLyricsRepository(
                    lyricsDao = database.lyricsDao(),
                    lrcParser = parser,
                    embeddedLyricsExtractor = EmbeddedLyricsExtractor(context.contentResolver, parser),
                    sidecarLyricsReader = SidecarLyricsReader(context.contentResolver, parser),
                    lrclibLyricsClient = LrclibLyricsClient(dispatcher),
                    lyricsPreferencesRepository = settings,
                    ioDispatcher = dispatcher,
                )

            val track = aTrack(id = 99L).copy(uri = "file://${audioFile.absolutePath}")
            repo.observeTrackLyrics(track).test {
                val initial = awaitItem()
                assertTrue(initial is TrackLyrics.Synchronized)
                assertEquals(LyricsSource.SIDECAR_LRC, (initial as TrackLyrics.Synchronized).source)

                val importedOutcome = repo.importLrcLyrics(99L, "[00:03.00]Imported override")
                assertTrue(importedOutcome is Outcome.Success)
                val updated = awaitItem() as TrackLyrics.Synchronized
                assertEquals(LyricsSource.IMPORTED_LRC, updated.source)
                assertEquals("Imported override", updated.lines.first().text)

                val cleared = repo.clearCachedLyrics(99L)
                assertTrue(cleared is Outcome.Success)
                val reverted = awaitItem() as TrackLyrics.Synchronized
                assertEquals(LyricsSource.SIDECAR_LRC, reverted.source)

                cancelAndIgnoreRemainingEvents()
            }
        }
}
