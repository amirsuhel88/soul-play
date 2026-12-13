package com.amir.musicplayer.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.amir.musicplayer.data.local.db.entity.PlaylistEntity
import com.amir.musicplayer.data.local.db.entity.PlaylistSummaryRow
import com.amir.musicplayer.data.local.db.entity.PlaylistTrackCrossRef
import com.amir.musicplayer.data.local.db.entity.TrackWithFavorite
import kotlinx.coroutines.flow.Flow

/**
 * Room DAO for user playlists and ordered playlist-track relationships.
 */
@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT
            p.*,
            (
                SELECT COUNT(*)
                FROM playlist_tracks pt
                INNER JOIN tracks t ON pt.trackId = t.id
                WHERE pt.playlistId = p.id
            ) AS trackCount,
            (
                SELECT t.albumId
                FROM playlist_tracks pt
                INNER JOIN tracks t ON pt.trackId = t.id
                WHERE pt.playlistId = p.id
                ORDER BY pt.position ASC
                LIMIT 1
            ) AS firstTrackAlbumId,
            (
                SELECT t.uri
                FROM playlist_tracks pt
                INNER JOIN tracks t ON pt.trackId = t.id
                WHERE pt.playlistId = p.id
                ORDER BY pt.position ASC
                LIMIT 1
            ) AS firstTrackUri
        FROM playlists p
        ORDER BY p.createdAtEpochMs DESC, p.id DESC
        """,
    )
    fun observePlaylistsWithSummaries(): Flow<List<PlaylistSummaryRow>>

    @Query(
        """
        SELECT
            p.*,
            (
                SELECT COUNT(*)
                FROM playlist_tracks pt
                INNER JOIN tracks t ON pt.trackId = t.id
                WHERE pt.playlistId = p.id
            ) AS trackCount,
            (
                SELECT t.albumId
                FROM playlist_tracks pt
                INNER JOIN tracks t ON pt.trackId = t.id
                WHERE pt.playlistId = p.id
                ORDER BY pt.position ASC
                LIMIT 1
            ) AS firstTrackAlbumId,
            (
                SELECT t.uri
                FROM playlist_tracks pt
                INNER JOIN tracks t ON pt.trackId = t.id
                WHERE pt.playlistId = p.id
                ORDER BY pt.position ASC
                LIMIT 1
            ) AS firstTrackUri
        FROM playlists p
        WHERE p.id = :playlistId
        LIMIT 1
        """,
    )
    fun observePlaylistWithSummary(playlistId: Long): Flow<PlaylistSummaryRow?>

    @Query(
        """
        SELECT tracks.*, CASE WHEN favorites.trackId IS NOT NULL THEN 1 ELSE 0 END AS isFavorite
        FROM playlist_tracks
        INNER JOIN tracks ON playlist_tracks.trackId = tracks.id
        LEFT JOIN favorites ON tracks.id = favorites.trackId
        WHERE playlist_tracks.playlistId = :playlistId
        ORDER BY playlist_tracks.position ASC
        """,
    )
    fun observePlaylistTracks(playlistId: Long): Flow<List<TrackWithFavorite>>

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET title = :newTitle WHERE id = :playlistId")
    suspend fun renamePlaylist(
        playlistId: Long,
        newTitle: String,
    )

    @Query(
        """
        UPDATE playlists
        SET artworkUri = COALESCE(
            (
                SELECT t.uri
                FROM playlist_tracks pt
                INNER JOIN tracks t ON pt.trackId = t.id
                WHERE pt.playlistId = :playlistId
                ORDER BY pt.position ASC
                LIMIT 1
            ),
            ''
        )
        WHERE id = :playlistId AND artworkUri = ''
        """,
    )
    suspend fun fillBlankArtworkFromFirstTrack(playlistId: Long)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT trackId FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getTrackIdsInOrder(playlistId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTrackRefs(refs: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun deleteTrackRef(
        playlistId: Long,
        trackId: Long,
    )

    @Query(
        """
        UPDATE playlist_tracks
        SET position = :position
        WHERE playlistId = :playlistId AND trackId = :trackId
        """,
    )
    suspend fun updateTrackPosition(
        playlistId: Long,
        trackId: Long,
        position: Int,
    )

    /** Creates a playlist and inserts optional [initialTrackIds] with contiguous positions. */
    @Transaction
    suspend fun createPlaylistWithTracks(
        title: String,
        initialTrackIds: List<Long>,
        nowEpochMs: Long,
    ): Long {
        val distinctIds = initialTrackIds.distinct()
        val playlistId =
            insertPlaylist(
                PlaylistEntity(
                    title = title,
                    createdAtEpochMs = nowEpochMs,
                    artworkUri = "",
                ),
            )
        if (distinctIds.isNotEmpty()) {
            val refs =
                distinctIds.mapIndexed { index, trackId ->
                    PlaylistTrackCrossRef(
                        playlistId = playlistId,
                        trackId = trackId,
                        position = index,
                        addedAtEpochMs = nowEpochMs,
                    )
                }
            insertTrackRefs(refs)
            fillBlankArtworkFromFirstTrack(playlistId)
        }
        return playlistId
    }

    /** Appends [trackIds] that are not already present in [playlistId] at the end of the playlist. */
    @Transaction
    suspend fun addTracks(
        playlistId: Long,
        trackIds: List<Long>,
        nowEpochMs: Long,
    ) {
        val existing = getTrackIdsInOrder(playlistId)
        val existingSet = existing.toHashSet()
        val toAdd = trackIds.distinct().filter { it !in existingSet }
        if (toAdd.isEmpty()) return

        var nextPosition = existing.size
        val refs =
            toAdd.map { trackId ->
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackId = trackId,
                    position = nextPosition++,
                    addedAtEpochMs = nowEpochMs,
                )
            }
        insertTrackRefs(refs)
        fillBlankArtworkFromFirstTrack(playlistId)
    }

    /** Removes [trackId] from [playlistId] and compacts remaining positions to `0..n-1`. */
    @Transaction
    suspend fun removeTrackAndReindex(
        playlistId: Long,
        trackId: Long,
    ) {
        deleteTrackRef(playlistId = playlistId, trackId = trackId)
        val remaining = getTrackIdsInOrder(playlistId)
        remaining.forEachIndexed { index, remainingTrackId ->
            updateTrackPosition(playlistId = playlistId, trackId = remainingTrackId, position = index)
        }
    }

    /** Applies [orderedTrackIds] to [playlistId] while keeping any unmentioned entries at the end. */
    @Transaction
    suspend fun reorderTracks(
        playlistId: Long,
        orderedTrackIds: List<Long>,
    ) {
        val current = getTrackIdsInOrder(playlistId)
        val currentSet = current.toHashSet()
        val validOrdered = orderedTrackIds.distinct().filter { it in currentSet }
        val remaining = current.filter { it !in validOrdered.toHashSet() }
        val finalOrder = validOrdered + remaining
        finalOrder.forEachIndexed { index, trackId ->
            updateTrackPosition(playlistId = playlistId, trackId = trackId, position = index)
        }
    }
}
