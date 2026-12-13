package com.amir.musicplayer.data.local.db

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.amir.musicplayer.data.local.db.dao.FavoriteDao
import com.amir.musicplayer.data.local.db.dao.LibraryDao
import com.amir.musicplayer.data.local.db.dao.LyricsDao
import com.amir.musicplayer.data.local.db.dao.PlaylistDao
import com.amir.musicplayer.data.local.db.dao.TrackDao
import com.amir.musicplayer.data.local.db.entity.TrackEntity
import com.amir.musicplayer.data.local.db.entity.TrackLyricsEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomDaosTest {
    private lateinit var database: AppDatabase
    private lateinit var trackDao: TrackDao
    private lateinit var libraryDao: LibraryDao
    private lateinit var favoriteDao: FavoriteDao
    private lateinit var playlistDao: PlaylistDao
    private lateinit var lyricsDao: LyricsDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        trackDao = database.trackDao()
        libraryDao = database.libraryDao()
        favoriteDao = database.favoriteDao()
        playlistDao = database.playlistDao()
        lyricsDao = database.lyricsDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `trackDao queries, search, chunked getByIds and incremental sync cleanup work accurately`() =
        runTest {
            val t1 = trackEntity(id = 1L, title = "Aurora", artistId = 10L, albumId = 100L, trackNumber = 2)
            val t2 = trackEntity(id = 2L, title = "Beacon", artistId = 10L, albumId = 100L, trackNumber = 1)
            val t3 = trackEntity(id = 3L, title = "Cascade", artistId = 20L, albumId = 200L, artistName = "Zero")
            trackDao.upsertAll(listOf(t1, t2, t3))
            favoriteDao.toggle(trackId = 2L, nowEpochMs = 5_000L)

            assertEquals(listOf("Aurora", "Beacon", "Cascade"), trackDao.observeAll().first().map { it.track.title })
            assertEquals(listOf(2L), trackDao.observeFavorites().first().map { it.track.id })
            assertEquals(listOf(2L, 1L), trackDao.observeByAlbum(100L).first().map { it.track.id })
            assertEquals(listOf(2L, 1L), trackDao.observeByArtist(10L).first().map { it.track.id })
            assertEquals(listOf(3L), trackDao.search("zero").first().map { it.track.id })
            assertEquals("Beacon", trackDao.getById(2L)?.track?.title)
            assertNull(trackDao.getById(999L))
            assertTrue(trackDao.getByIds(emptyList()).isEmpty())

            val manyTracks = (100L..750L).map { id -> trackEntity(id = id, lastSeenScanId = 2L) }
            trackDao.upsertAll(manyTracks)
            val loaded = trackDao.getByIds(manyTracks.map { it.id } + manyTracks.first().id)
            assertEquals(manyTracks.size, loaded.size)

            trackDao.touchSeen(ids = emptyList(), scanId = 3L)
            trackDao.touchSeen(ids = listOf(1L, 2L) + manyTracks.map { it.id }, scanId = 3L)
            trackDao.deleteNotSeen(scanId = 3L)

            val remainingIds = trackDao.idsWithModified().map { it.id }
            assertFalse(3L in remainingIds)
            assertTrue(1L in remainingIds)
            assertTrue(2L in remainingIds)
        }

    @Test
    fun `libraryDao aggregates albums and artists ignoring non-positive years and clearing stale entries`() =
        runTest {
            trackDao.upsertAll(
                listOf(
                    trackEntity(id = 1L, artistId = 10L, albumId = 100L, year = 0, lastSeenScanId = 1L),
                    trackEntity(id = 2L, artistId = 10L, albumId = 100L, year = 2021, lastSeenScanId = 1L),
                    trackEntity(id = 3L, artistId = 10L, albumId = 101L, year = 2024, lastSeenScanId = 1L),
                ),
            )
            libraryDao.rebuildAlbumsAndArtists()

            val albums = libraryDao.observeAlbums().first()
            assertEquals(2, albums.size)
            assertEquals(2021, albums.first { it.id == 100L }.firstYear)
            assertEquals(2, albums.first { it.id == 100L }.trackCount)

            val artists = libraryDao.observeArtists().first()
            assertEquals(1, artists.size)
            assertEquals(2, artists.first().albumCount)
            assertEquals(3, artists.first().trackCount)

            trackDao.deleteNotSeen(scanId = 99L)
            libraryDao.rebuildAlbumsAndArtists()
            assertTrue(libraryDao.observeAlbums().first().isEmpty())
            assertTrue(libraryDao.observeArtists().first().isEmpty())
        }

    @Test
    fun `playlistDao manages creation, deduplication, renaming, reordering, removal, and deletion`() =
        runTest {
            val t1 = trackEntity(id = 11L, title = "Alpha", albumId = 501L)
            val t2 = trackEntity(id = 22L, title = "Beta", albumId = 502L)
            val t3 = trackEntity(id = 33L, title = "Gamma", albumId = 503L)
            trackDao.upsertAll(listOf(t1, t2, t3))

            val playlistId =
                playlistDao.createPlaylistWithTracks(
                    title = "Focus",
                    initialTrackIds = listOf(11L, 11L, 22L),
                    nowEpochMs = 1_000L,
                )
            playlistDao.addTracks(playlistId = playlistId, trackIds = listOf(22L, 33L, 33L), nowEpochMs = 2_000L)
            playlistDao.renamePlaylist(playlistId = playlistId, newTitle = "Deep Focus")

            val summary = playlistDao.observePlaylistWithSummary(playlistId).first()
            assertEquals("Deep Focus", summary?.playlist?.title)
            assertEquals(3, summary?.trackCount)
            assertEquals(501L, summary?.firstTrackAlbumId)

            playlistDao.reorderTracks(playlistId = playlistId, orderedTrackIds = listOf(33L, 11L))
            assertEquals(
                listOf(33L, 11L, 22L),
                playlistDao.observePlaylistTracks(playlistId).first().map { it.track.id },
            )

            playlistDao.removeTrackAndReindex(playlistId = playlistId, trackId = 11L)
            assertEquals(
                listOf(33L, 22L),
                playlistDao.observePlaylistTracks(playlistId).first().map { it.track.id },
            )

            playlistDao.deletePlaylist(playlistId)
            assertNull(playlistDao.observePlaylistWithSummary(playlistId).first())
            assertTrue(playlistDao.observePlaylistsWithSummaries().first().isEmpty())
        }

    @Test
    fun `lyricsDao upserts, observes, and deletes cached track lyrics`() =
        runTest {
            val entity =
                TrackLyricsEntity(
                    trackId = 77L,
                    rawLyrics = "[00:01.00]Line",
                    source = "IMPORTED_LRC",
                    isSynced = true,
                    updatedAtEpochMs = 123L,
                )
            lyricsDao.upsert(entity)
            assertEquals(entity, lyricsDao.observeByTrackId(77L).first())

            lyricsDao.deleteByTrackId(77L)
            assertNull(lyricsDao.observeByTrackId(77L).first())
        }

    @Test
    fun `trackDao aggregates folders and filters tracks by folderPath`() =
        runTest {
            val t1 =
                trackEntity(id = 1L, title = "Alpha").copy(
                    folderPath = "Music/Ambient",
                    folderName = "Ambient",
                )
            val t2 =
                trackEntity(id = 2L, title = "Beta").copy(
                    folderPath = "Music/Ambient",
                    folderName = "Ambient",
                )
            val t3 =
                trackEntity(id = 3L, title = "Gamma").copy(
                    folderPath = "Downloads",
                    folderName = "Downloads",
                )
            trackDao.upsertAll(listOf(t1, t2, t3))

            val folders = trackDao.observeFolders().first()
            assertEquals(listOf("Ambient", "Downloads"), folders.map { it.folderName })
            assertEquals(2, folders.first { it.folderPath == "Music/Ambient" }.trackCount)
            assertEquals(1, folders.first { it.folderPath == "Downloads" }.trackCount)

            val ambientTracks = trackDao.observeByFolder("Music/Ambient").first()
            assertEquals(listOf("Alpha", "Beta"), ambientTracks.map { it.track.title })

            val modifiedMeta = trackDao.idsWithModified()
            assertEquals("Ambient", modifiedMeta.first { it.id == 1L }.folderName)
        }

    private fun trackEntity(
        id: Long,
        title: String = "Track $id",
        artistId: Long = 10L,
        artistName: String = "Artist $artistId",
        albumId: Long = 100L,
        albumTitle: String = "Album $albumId",
        trackNumber: Int = id.toInt(),
        year: Int = 2024,
        lastSeenScanId: Long = 1L,
    ) = TrackEntity(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artistId = artistId,
        artistName = artistName,
        albumId = albumId,
        albumTitle = albumTitle,
        durationMs = 180_000L,
        trackNumber = trackNumber,
        discNumber = 1,
        year = year,
        mimeType = "audio/mpeg",
        sizeBytes = 3_000_000L,
        dateAddedSec = 1_700_000_000L,
        dateModifiedSec = 1_700_000_000L,
        lastSeenScanId = lastSeenScanId,
    )
}
