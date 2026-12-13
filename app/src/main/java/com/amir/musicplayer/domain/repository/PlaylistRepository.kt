package com.amir.musicplayer.domain.repository

import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.Playlist
import com.amir.musicplayer.domain.model.Track
import kotlinx.coroutines.flow.Flow

/**
 * Repository contract for user-created playlists and their ordered tracks.
 */
interface PlaylistRepository {
    /** Emits all user playlists ordered by creation time descending. */
    fun observePlaylists(): Flow<List<Playlist>>

    /** Emits metadata for a single playlist, or `null` if it was deleted. */
    fun observePlaylist(playlistId: Long): Flow<Playlist?>

    /** Emits tracks belonging to [playlistId] ordered by user-defined playlist position. */
    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>>

    /** Creates a new playlist with [title] and optional [initialTrackIds], returning its row ID. */
    suspend fun createPlaylist(
        title: String,
        initialTrackIds: List<Long> = emptyList(),
    ): Outcome<Long>

    /** Renames [playlistId] to [title]. */
    suspend fun renamePlaylist(
        playlistId: Long,
        title: String,
    ): Outcome<Unit>

    /** Deletes [playlistId] and all of its track associations. */
    suspend fun deletePlaylist(playlistId: Long): Outcome<Unit>

    /** Appends [trackIds] not already present in [playlistId]. */
    suspend fun addTracks(
        playlistId: Long,
        trackIds: List<Long>,
    ): Outcome<Unit>

    /** Removes [trackId] from [playlistId] and compacts remaining ordering indices. */
    suspend fun removeTrack(
        playlistId: Long,
        trackId: Long,
    ): Outcome<Unit>

    /** Persists a new [orderedTrackIds] order for [playlistId]. */
    suspend fun reorderTracks(
        playlistId: Long,
        orderedTrackIds: List<Long>,
    ): Outcome<Unit>
}
