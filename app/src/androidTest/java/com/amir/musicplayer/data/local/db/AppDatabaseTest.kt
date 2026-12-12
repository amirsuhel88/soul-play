package com.amir.musicplayer.data.local.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amir.musicplayer.data.local.db.entity.TrackEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun upsertIdempotencyDeleteNotSeenAndAggregationWorkCleanly() =
        runTest {
            val trackDao = database.trackDao()
            val libraryDao = database.libraryDao()

            val track1 = testTrack(id = 1L, albumId = 10L, artistId = 100L, lastSeenScanId = 1L)
            val track2 = testTrack(id = 2L, albumId = 10L, artistId = 100L, lastSeenScanId = 1L)
            trackDao.upsertAll(listOf(track1, track2))
            trackDao.upsertAll(listOf(track1, track2))
            libraryDao.rebuildAlbumsAndArtists()

            assertEquals(2, trackDao.observeAll().first().size)
            val albums = libraryDao.observeAlbums().first()
            assertEquals(1, albums.size)
            assertEquals(2, albums.first().trackCount)
            val artists = libraryDao.observeArtists().first()
            assertEquals(1, artists.size)
            assertEquals(1, artists.first().albumCount)
            assertEquals(2, artists.first().trackCount)

            trackDao.touchSeen(ids = listOf(1L), scanId = 2L)
            trackDao.deleteNotSeen(scanId = 2L)
            libraryDao.rebuildAlbumsAndArtists()

            val remaining = trackDao.observeAll().first()
            assertEquals(1, remaining.size)
            assertEquals(1L, remaining.first().track.id)
            assertEquals(
                1,
                libraryDao
                    .observeAlbums()
                    .first()
                    .first()
                    .trackCount,
            )
        }

    @Test
    fun favoritesSurviveTrackUpdatesAndTemporaryDeletion() =
        runTest {
            val trackDao = database.trackDao()
            val favoriteDao = database.favoriteDao()

            val original = testTrack(id = 7L, title = "Echoes", lastSeenScanId = 1L)
            trackDao.upsertAll(listOf(original))
            assertTrue(favoriteDao.toggle(trackId = 7L, nowEpochMs = 1_000L))
            assertTrue(
                trackDao
                    .observeAll()
                    .first()
                    .first()
                    .isFavorite,
            )

            trackDao.upsertAll(listOf(original.copy(title = "Echoes (Remastered)", lastSeenScanId = 2L)))
            assertTrue(
                trackDao
                    .observeAll()
                    .first()
                    .first()
                    .isFavorite,
            )

            trackDao.deleteNotSeen(scanId = 99L)
            assertTrue(trackDao.observeAll().first().isEmpty())

            trackDao.upsertAll(listOf(original.copy(lastSeenScanId = 100L)))
            assertTrue(
                trackDao
                    .observeAll()
                    .first()
                    .first()
                    .isFavorite,
            )

            assertFalse(favoriteDao.toggle(trackId = 7L, nowEpochMs = 2_000L))
            assertFalse(
                trackDao
                    .observeAll()
                    .first()
                    .first()
                    .isFavorite,
            )
        }

    @Test
    fun touchSeenChunksMoreThan999IdsWithoutHittingSqliteLimit() =
        runTest {
            val trackDao = database.trackDao()
            val tracks =
                (1L..1_250L).map { id ->
                    testTrack(id = id, lastSeenScanId = 1L)
                }
            trackDao.upsertAll(tracks)
            trackDao.touchSeen(ids = tracks.map { it.id }, scanId = 2L)
            trackDao.deleteNotSeen(scanId = 2L)

            assertEquals(1_250, trackDao.observeAll().first().size)
        }

    private fun testTrack(
        id: Long,
        title: String = "Track $id",
        albumId: Long = 10L,
        artistId: Long = 100L,
        lastSeenScanId: Long = 1L,
    ) = TrackEntity(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artistId = artistId,
        artistName = "Artist $artistId",
        albumId = albumId,
        albumTitle = "Album $albumId",
        durationMs = 180_000L,
        trackNumber = id.toInt(),
        discNumber = 1,
        year = 2024,
        mimeType = "audio/mpeg",
        sizeBytes = 3_000_000L,
        dateAddedSec = 1_700_000_000L,
        dateModifiedSec = 1_700_000_000L,
        lastSeenScanId = lastSeenScanId,
    )
}
