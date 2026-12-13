package com.amir.musicplayer.data.repository

import com.amir.musicplayer.data.local.db.dao.PlaylistDao
import com.amir.musicplayer.data.local.db.mapper.toDomain
import com.amir.musicplayer.di.IoDispatcher
import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.Playlist
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.PlaylistRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed [PlaylistRepository] executing writes safely on [ioDispatcher].
 */
@Singleton
class RoomPlaylistRepository
    @Inject
    constructor(
        private val playlistDao: PlaylistDao,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : PlaylistRepository {
        override fun observePlaylists(): Flow<List<Playlist>> =
            playlistDao
                .observePlaylistsWithSummaries()
                .map { rows -> rows.map { it.toDomain() } }

        override fun observePlaylist(playlistId: Long): Flow<Playlist?> =
            playlistDao
                .observePlaylistWithSummary(playlistId)
                .map { row -> row?.toDomain() }

        override fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> =
            playlistDao
                .observePlaylistTracks(playlistId)
                .map { rows -> rows.map { it.toDomain() } }

        override suspend fun createPlaylist(
            title: String,
            initialTrackIds: List<Long>,
        ): Outcome<Long> {
            val trimmed = title.trim()
            if (trimmed.isEmpty()) return Outcome.Failure(AppError.InvalidInput)
            return runStorageCall("create playlist") {
                playlistDao.createPlaylistWithTracks(
                    title = trimmed,
                    initialTrackIds = initialTrackIds,
                    nowEpochMs = System.currentTimeMillis(),
                )
            }
        }

        override suspend fun renamePlaylist(
            playlistId: Long,
            title: String,
        ): Outcome<Unit> {
            val trimmed = title.trim()
            if (trimmed.isEmpty()) return Outcome.Failure(AppError.InvalidInput)
            return runStorageCall("rename playlist") {
                playlistDao.renamePlaylist(playlistId = playlistId, newTitle = trimmed)
            }
        }

        override suspend fun deletePlaylist(playlistId: Long): Outcome<Unit> =
            runStorageCall("delete playlist") {
                playlistDao.deletePlaylist(playlistId)
            }

        override suspend fun addTracks(
            playlistId: Long,
            trackIds: List<Long>,
        ): Outcome<Unit> =
            runStorageCall("add tracks to playlist") {
                playlistDao.addTracks(
                    playlistId = playlistId,
                    trackIds = trackIds,
                    nowEpochMs = System.currentTimeMillis(),
                )
            }

        override suspend fun removeTrack(
            playlistId: Long,
            trackId: Long,
        ): Outcome<Unit> =
            runStorageCall("remove track from playlist") {
                playlistDao.removeTrackAndReindex(playlistId = playlistId, trackId = trackId)
            }

        override suspend fun reorderTracks(
            playlistId: Long,
            orderedTrackIds: List<Long>,
        ): Outcome<Unit> =
            runStorageCall("reorder playlist tracks") {
                playlistDao.reorderTracks(playlistId = playlistId, orderedTrackIds = orderedTrackIds)
            }

        private suspend fun <T> runStorageCall(
            operation: String,
            block: suspend () -> T,
        ): Outcome<T> =
            withContext(ioDispatcher) {
                try {
                    Outcome.Success(block())
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (
                    @Suppress("TooGenericExceptionCaught") error: Exception,
                ) {
                    Timber.e(error, "Failed to %s", operation)
                    Outcome.Failure(AppError.StorageFailed)
                }
            }
    }
