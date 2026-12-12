package com.amir.musicplayer.data.local.mediastore

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amir.musicplayer.data.local.db.AppDatabase
import com.amir.musicplayer.data.local.db.entity.TrackEntity
import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.ScanState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaStoreScannerTest {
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
    fun incrementalSyncHandlesThreeSnapshotsWhilePreservingFavorites() =
        runTest {
            val fakeSource = FakeAudioTrackSource()
            val scanner =
                MediaStoreScanner(
                    audioTrackSource = fakeSource,
                    database = database,
                    ioDispatcher = Dispatchers.IO,
                )

            val t1 = track(id = 1L, title = "Daylight", dateModifiedSec = 100L)
            val t2 = track(id = 2L, title = "Starlight", dateModifiedSec = 100L)

            // Snapshot 1: initial import + favorite track 1
            fakeSource.snapshot = listOf(t1, t2)
            assertTrue(scanner.scan(30_000L) is Outcome.Success)
            database.favoriteDao().toggle(trackId = 1L, nowEpochMs = 5_000L)
            assertEquals(
                2,
                database
                    .trackDao()
                    .observeAll()
                    .first()
                    .size,
            )

            // Snapshot 2: track 2 modified, track 3 added
            val t2Modified = t2.copy(title = "Starlight V2", dateModifiedSec = 200L)
            val t3 = track(id = 3L, title = "Moonlight", dateModifiedSec = 150L)
            fakeSource.snapshot = listOf(t1, t2Modified, t3)
            assertTrue(scanner.scan(30_000L) is Outcome.Success)

            val afterSnapshot2 =
                database
                    .trackDao()
                    .observeAll()
                    .first()
                    .associateBy { it.track.id }
            assertEquals(3, afterSnapshot2.size)
            assertEquals("Starlight V2", afterSnapshot2[2L]?.track?.title)
            assertEquals(true, afterSnapshot2[1L]?.isFavorite)

            // Snapshot 3: track 2 removed
            fakeSource.snapshot = listOf(t1, t3)
            assertTrue(scanner.scan(30_000L) is Outcome.Success)

            val afterSnapshot3 = database.trackDao().observeAll().first()
            assertEquals(listOf(1L, 3L), afterSnapshot3.map { it.track.id }.sorted())
            assertTrue(afterSnapshot3.first { it.track.id == 1L }.isFavorite)
            assertEquals(
                2,
                database
                    .libraryDao()
                    .observeAlbums()
                    .first()
                    .first()
                    .trackCount,
            )
        }

    @Test
    fun securityExceptionMapsToPermissionDeniedFailureAndScanState() =
        runTest {
            val scanner =
                MediaStoreScanner(
                    audioTrackSource =
                        object : AudioTrackSource {
                            override suspend fun queryTracks(minDurationMs: Long): List<TrackEntity> =
                                throw SecurityException("Permission revoked")
                        },
                    database = database,
                    ioDispatcher = Dispatchers.IO,
                )

            val result = scanner.scan(30_000L)
            assertEquals(Outcome.Failure(AppError.PermissionDenied), result)
            assertEquals(ScanState.Failed(AppError.PermissionDenied), scanner.state.value)
        }

    private class FakeAudioTrackSource : AudioTrackSource {
        var snapshot: List<TrackEntity> = emptyList()

        override suspend fun queryTracks(minDurationMs: Long): List<TrackEntity> = snapshot
    }

    private fun track(
        id: Long,
        title: String,
        dateModifiedSec: Long,
    ) = TrackEntity(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = title,
        artistId = 10L,
        artistName = "Artist",
        albumId = 20L,
        albumTitle = "Album",
        durationMs = 200_000L,
        trackNumber = id.toInt(),
        discNumber = 1,
        year = 2025,
        mimeType = "audio/mpeg",
        sizeBytes = 4_000_000L,
        dateAddedSec = 50L,
        dateModifiedSec = dateModifiedSec,
    )
}
