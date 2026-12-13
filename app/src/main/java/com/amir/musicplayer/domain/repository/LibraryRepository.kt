package com.amir.musicplayer.domain.repository

import com.amir.musicplayer.domain.model.Album
import com.amir.musicplayer.domain.model.Artist
import com.amir.musicplayer.domain.model.FolderSummary
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.ScanState
import com.amir.musicplayer.domain.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Single source of truth for the local music library backed by Room and synchronized from MediaStore.
 */
interface LibraryRepository {
    /** Observable scan progress and error state. */
    val scanState: StateFlow<ScanState>

    /** Emits all indexed tracks sorted by title with joined favorite state. */
    fun observeTracks(): Flow<List<Track>>

    /** Emits all favorited tracks ordered by most recently favorited first. */
    fun observeFavoriteTracks(): Flow<List<Track>>

    /** Emits tracks belonging to [albumId] ordered by disc and track number. */
    fun observeTracksByAlbum(albumId: Long): Flow<List<Track>>

    /** Emits tracks belonging to [artistId] ordered by album, disc, and track number. */
    fun observeTracksByArtist(artistId: Long): Flow<List<Track>>

    /** Emits tracks stored inside [folderPath] sorted by title. */
    fun observeTracksByFolder(folderPath: String): Flow<List<Track>>

    /** Emits all aggregated albums sorted by title. */
    fun observeAlbums(): Flow<List<Album>>

    /** Emits all aggregated artists sorted by name. */
    fun observeArtists(): Flow<List<Artist>>

    /** Emits all aggregated audio folders sorted by folder name. */
    fun observeFolders(): Flow<List<FolderSummary>>

    /** Emits tracks matching the case-insensitive query [query]. */
    fun searchTracks(query: String): Flow<List<Track>>

    /** Loads a single track by [trackId], or `null` if it no longer exists in the library. */
    suspend fun getTrack(trackId: Long): Track?

    /** Loads tracks matching [trackIds] keyed by track ID, omitting unknown IDs. */
    suspend fun getTracksByIds(trackIds: List<Long>): Map<Long, Track>

    /** Triggers an incremental MediaStore-to-Room synchronization pass. */
    suspend fun rescan(): Outcome<Unit>

    /** Toggles favorite status for [trackId] in persistent storage. */
    suspend fun toggleFavorite(trackId: Long): Outcome<Boolean>
}
