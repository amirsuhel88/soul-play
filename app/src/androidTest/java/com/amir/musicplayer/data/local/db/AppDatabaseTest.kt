package com.amir.musicplayer.data.local.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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

    @Test
    fun playlistCrudReorderRemoveAndRescanSurvivalWorkCorrectly() =
        runTest {
            val trackDao = database.trackDao()
            val playlistDao = database.playlistDao()
            val favoriteDao = database.favoriteDao()

            val t1 = testTrack(id = 11L, title = "First", lastSeenScanId = 1L)
            val t2 = testTrack(id = 22L, title = "Second", lastSeenScanId = 1L)
            val t3 = testTrack(id = 33L, title = "Third", lastSeenScanId = 1L)
            trackDao.upsertAll(listOf(t1, t2, t3))
            favoriteDao.toggle(trackId = 22L, nowEpochMs = 5_000L)

            val favorites = trackDao.observeFavorites().first()
            assertEquals(listOf(22L), favorites.map { it.track.id })

            val playlistId =
                playlistDao.createPlaylistWithTracks(
                    title = "Workout",
                    initialTrackIds = listOf(11L, 22L),
                    nowEpochMs = 1_000L,
                )
            playlistDao.addTracks(playlistId = playlistId, trackIds = listOf(22L, 33L), nowEpochMs = 2_000L)

            val initialTracks = playlistDao.observePlaylistTracks(playlistId).first()
            assertEquals(listOf(11L, 22L, 33L), initialTracks.map { it.track.id })

            playlistDao.reorderTracks(playlistId = playlistId, orderedTrackIds = listOf(33L, 11L, 22L))
            val reordered = playlistDao.observePlaylistTracks(playlistId).first()
            assertEquals(listOf(33L, 11L, 22L), reordered.map { it.track.id })

            playlistDao.removeTrackAndReindex(playlistId = playlistId, trackId = 11L)
            val afterRemove = playlistDao.observePlaylistTracks(playlistId).first()
            assertEquals(listOf(33L, 22L), afterRemove.map { it.track.id })

            // Simulate rescan temporarily dropping t3, then restoring it.
            trackDao.touchSeen(ids = listOf(22L), scanId = 2L)
            trackDao.deleteNotSeen(scanId = 2L)
            assertEquals(listOf(22L), playlistDao.observePlaylistTracks(playlistId).first().map { it.track.id })

            trackDao.upsertAll(listOf(t3.copy(lastSeenScanId = 3L)))
            assertEquals(listOf(33L, 22L), playlistDao.observePlaylistTracks(playlistId).first().map { it.track.id })
        }

    @Test
    fun migrate1To2PreservesFavoritesAndCreatesPlaylistTables() {
        val helper =
            MigrationTestHelper(
                InstrumentationRegistry.getInstrumentation(),
                AppDatabase::class.java,
            )
        val dbName = "migration_1_2_test.db"
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL("INSERT INTO favorites (trackId, addedAtEpochMs) VALUES (42, 12345)")
        }

        val migrated = helper.runMigrationsAndValidate(dbName, 2, true, DatabaseMigrations.MIGRATION_1_2)
        migrated.query("SELECT trackId, addedAtEpochMs FROM favorites").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(42L, cursor.getLong(0))
            assertEquals(12345L, cursor.getLong(1))
        }
        migrated.close()
    }

    @Test
    fun migrate2To3CreatesTrackLyricsTable() {
        val helper =
            MigrationTestHelper(
                InstrumentationRegistry.getInstrumentation(),
                AppDatabase::class.java,
            )
        val dbName = "migration_2_3_test.db"
        helper.createDatabase(dbName, 2).close()

        val migrated = helper.runMigrationsAndValidate(dbName, 3, true, DatabaseMigrations.MIGRATION_2_3)
        migrated.execSQL(
            "INSERT INTO track_lyrics (trackId, rawLyrics, source, isSynced, updatedAtEpochMs) " +
                "VALUES (7, '[00:01.00]Hello', 'IMPORTED_LRC', 1, 999)",
        )
        migrated.query("SELECT trackId, rawLyrics FROM track_lyrics WHERE trackId = 7").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(7L, cursor.getLong(0))
            assertEquals("[00:01.00]Hello", cursor.getString(1))
        }
        migrated.close()
    }

    @Test
    fun migrate3To4AddsFolderColumnsAndPreservesTracks() {
        val helper =
            MigrationTestHelper(
                InstrumentationRegistry.getInstrumentation(),
                AppDatabase::class.java,
            )
        val dbName = "migration_3_4_test.db"
        helper.createDatabase(dbName, 3).use { db ->
            db.execSQL(
                "INSERT INTO tracks (id, uri, title, artistId, artistName, albumId, albumTitle, " +
                    "durationMs, trackNumber, discNumber, year, mimeType, sizeBytes, dateAddedSec, " +
                    "dateModifiedSec, lastSeenScanId) VALUES (5, 'content://audio/5', 'Sky', 1, " +
                    "'Artist', 2, 'Album', 120000, 1, 1, 2024, 'audio/mpeg', 1000, 100, 100, 1)",
            )
        }

        val migrated = helper.runMigrationsAndValidate(dbName, 4, true, DatabaseMigrations.MIGRATION_3_4)
        migrated.query("SELECT id, title, folderPath, folderName FROM tracks WHERE id = 5").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(5L, cursor.getLong(0))
            assertEquals("Sky", cursor.getString(1))
            assertEquals("", cursor.getString(2))
            assertEquals("", cursor.getString(3))
        }
        migrated.close()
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
