package com.amir.musicplayer.testing

import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.Playlist
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.PlaylistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakePlaylistRepository : PlaylistRepository {
    val playlistsFlow = MutableStateFlow<List<Playlist>>(emptyList())
    val playlistTracksFlow = MutableStateFlow<Map<Long, List<Track>>>(emptyMap())
    var availableTracks: List<Track> = emptyList()
    var nextId: Long = 1L
    var forcedFailure: Outcome.Failure? = null

    override fun observePlaylists(): Flow<List<Playlist>> = playlistsFlow

    override fun observePlaylist(playlistId: Long): Flow<Playlist?> =
        playlistsFlow.map { playlists -> playlists.firstOrNull { it.id == playlistId } }

    override fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> =
        playlistTracksFlow.map { map -> map[playlistId].orEmpty() }

    override suspend fun createPlaylist(
        title: String,
        initialTrackIds: List<Long>,
    ): Outcome<Long> {
        val trimmed = title.trim()
        return forcedFailure
            ?: if (trimmed.isEmpty()) {
                Outcome.Failure(AppError.InvalidInput)
            } else {
                val id = nextId++
                val initialTracks =
                    initialTrackIds.distinct().mapNotNull { trackId ->
                        availableTracks.firstOrNull { it.id == trackId }
                    }
                val playlist =
                    Playlist(
                        id = id,
                        title = trimmed,
                        createdAtEpochMs = id * 1_000L,
                        artworkUri = initialTracks.firstOrNull()?.uri.orEmpty(),
                        trackCount = initialTracks.size,
                        firstTrackAlbumId = initialTracks.firstOrNull()?.albumId,
                        firstTrackUri = initialTracks.firstOrNull()?.uri,
                    )
                playlistsFlow.value = listOf(playlist) + playlistsFlow.value
                playlistTracksFlow.value = playlistTracksFlow.value + (id to initialTracks)
                Outcome.Success(id)
            }
    }

    override suspend fun renamePlaylist(
        playlistId: Long,
        title: String,
    ): Outcome<Unit> {
        val trimmed = title.trim()
        return forcedFailure
            ?: if (trimmed.isEmpty()) {
                Outcome.Failure(AppError.InvalidInput)
            } else {
                playlistsFlow.value =
                    playlistsFlow.value.map { playlist ->
                        if (playlist.id == playlistId) playlist.copy(title = trimmed) else playlist
                    }
                Outcome.Success(Unit)
            }
    }

    override suspend fun deletePlaylist(playlistId: Long): Outcome<Unit> {
        forcedFailure?.let { return it }
        playlistsFlow.value = playlistsFlow.value.filterNot { it.id == playlistId }
        playlistTracksFlow.value = playlistTracksFlow.value - playlistId
        return Outcome.Success(Unit)
    }

    override suspend fun addTracks(
        playlistId: Long,
        trackIds: List<Long>,
    ): Outcome<Unit> {
        forcedFailure?.let { return it }
        val current = playlistTracksFlow.value[playlistId].orEmpty()
        val existingIds = current.map { it.id }.toHashSet()
        val added =
            trackIds
                .distinct()
                .filter { it !in existingIds }
                .mapNotNull { id -> availableTracks.firstOrNull { it.id == id } }
        val updated = current + added
        playlistTracksFlow.value = playlistTracksFlow.value + (playlistId to updated)
        syncPlaylistSummary(playlistId, updated)
        return Outcome.Success(Unit)
    }

    override suspend fun removeTrack(
        playlistId: Long,
        trackId: Long,
    ): Outcome<Unit> {
        forcedFailure?.let { return it }
        val updated = playlistTracksFlow.value[playlistId].orEmpty().filterNot { it.id == trackId }
        playlistTracksFlow.value = playlistTracksFlow.value + (playlistId to updated)
        syncPlaylistSummary(playlistId, updated)
        return Outcome.Success(Unit)
    }

    override suspend fun reorderTracks(
        playlistId: Long,
        orderedTrackIds: List<Long>,
    ): Outcome<Unit> {
        forcedFailure?.let { return it }
        val current = playlistTracksFlow.value[playlistId].orEmpty()
        val byId = current.associateBy { it.id }
        val reordered = orderedTrackIds.distinct().mapNotNull { byId[it] }
        playlistTracksFlow.value = playlistTracksFlow.value + (playlistId to reordered)
        syncPlaylistSummary(playlistId, reordered)
        return Outcome.Success(Unit)
    }

    private fun syncPlaylistSummary(
        playlistId: Long,
        tracks: List<Track>,
    ) {
        playlistsFlow.value =
            playlistsFlow.value.map { playlist ->
                if (playlist.id == playlistId) {
                    playlist.copy(
                        trackCount = tracks.size,
                        firstTrackAlbumId = tracks.firstOrNull()?.albumId,
                        firstTrackUri = tracks.firstOrNull()?.uri,
                    )
                } else {
                    playlist
                }
            }
    }
}
