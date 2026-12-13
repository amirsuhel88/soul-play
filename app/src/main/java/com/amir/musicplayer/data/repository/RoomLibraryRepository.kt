package com.amir.musicplayer.data.repository

import com.amir.musicplayer.data.local.db.dao.FavoriteDao
import com.amir.musicplayer.data.local.db.dao.LibraryDao
import com.amir.musicplayer.data.local.db.dao.TrackDao
import com.amir.musicplayer.data.local.db.mapper.toDomain
import com.amir.musicplayer.data.local.mediastore.MediaStoreScanner
import com.amir.musicplayer.di.IoDispatcher
import com.amir.musicplayer.domain.model.Album
import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Artist
import com.amir.musicplayer.domain.model.FolderSummary
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.ScanState
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.amir.musicplayer.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed [LibraryRepository] synchronized incrementally from MediaStore.
 */
@Singleton
class RoomLibraryRepository
    @Inject
    constructor(
        private val trackDao: TrackDao,
        private val libraryDao: LibraryDao,
        private val favoriteDao: FavoriteDao,
        private val scanner: MediaStoreScanner,
        private val settingsRepository: SettingsRepository,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : LibraryRepository {
        override val scanState: StateFlow<ScanState> = scanner.state

        override fun observeTracks(): Flow<List<Track>> =
            trackDao
                .observeAll()
                .map { rows -> rows.map { it.toDomain() } }

        override fun observeFavoriteTracks(): Flow<List<Track>> =
            trackDao
                .observeFavorites()
                .map { rows -> rows.map { it.toDomain() } }

        override fun observeTracksByAlbum(albumId: Long): Flow<List<Track>> =
            trackDao
                .observeByAlbum(albumId)
                .map { rows -> rows.map { it.toDomain() } }

        override fun observeTracksByArtist(artistId: Long): Flow<List<Track>> =
            trackDao
                .observeByArtist(artistId)
                .map { rows -> rows.map { it.toDomain() } }

        override fun observeTracksByFolder(folderPath: String): Flow<List<Track>> =
            trackDao
                .observeByFolder(folderPath)
                .map { rows -> rows.map { it.toDomain() } }

        override fun observeAlbums(): Flow<List<Album>> =
            libraryDao
                .observeAlbums()
                .map { rows -> rows.map { it.toDomain() } }

        override fun observeArtists(): Flow<List<Artist>> =
            libraryDao
                .observeArtists()
                .map { rows -> rows.map { it.toDomain() } }

        override fun observeFolders(): Flow<List<FolderSummary>> =
            trackDao
                .observeFolders()
                .map { rows ->
                    rows.map { row ->
                        FolderSummary(
                            path = row.folderPath,
                            name = row.folderName,
                            trackCount = row.trackCount,
                            sampleAlbumId = row.sampleAlbumId,
                            sampleTrackUri = row.sampleTrackUri,
                        )
                    }
                }

        override fun searchTracks(query: String): Flow<List<Track>> =
            trackDao
                .search(query)
                .map { rows -> rows.map { it.toDomain() } }

        override suspend fun getTrack(trackId: Long): Track? =
            withContext(ioDispatcher) {
                trackDao.getById(trackId)?.toDomain()
            }

        override suspend fun getTracksByIds(trackIds: List<Long>): Map<Long, Track> =
            withContext(ioDispatcher) {
                trackDao
                    .getByIds(trackIds)
                    .associate { row -> row.track.id to row.toDomain() }
            }

        override suspend fun rescan(): Outcome<Unit> {
            val minDurationMs = settingsRepository.observeMinDurationMs().first()
            return scanner.scan(minDurationMs)
        }

        override suspend fun toggleFavorite(trackId: Long): Outcome<Boolean> =
            withContext(ioDispatcher) {
                try {
                    val nowFavorite =
                        favoriteDao.toggle(
                            trackId = trackId,
                            nowEpochMs = System.currentTimeMillis(),
                        )
                    Outcome.Success(nowFavorite)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (
                    @Suppress("TooGenericExceptionCaught") error: Exception,
                ) {
                    Timber.e(error, "Failed to update favorite state")
                    Outcome.Failure(AppError.StorageFailed)
                }
            }
    }
