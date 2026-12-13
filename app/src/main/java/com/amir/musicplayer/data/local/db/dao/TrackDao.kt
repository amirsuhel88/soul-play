package com.amir.musicplayer.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.amir.musicplayer.data.local.db.entity.FolderSummaryRow
import com.amir.musicplayer.data.local.db.entity.IdModified
import com.amir.musicplayer.data.local.db.entity.TrackEntity
import com.amir.musicplayer.data.local.db.entity.TrackWithFavorite
import kotlinx.coroutines.flow.Flow

/**
 * Room DAO for track queries and incremental MediaStore synchronization writes.
 */
@Dao
interface TrackDao {
    @Query(
        """
        SELECT tracks.*, CASE WHEN favorites.trackId IS NOT NULL THEN 1 ELSE 0 END AS isFavorite
        FROM tracks
        LEFT JOIN favorites ON tracks.id = favorites.trackId
        ORDER BY tracks.title COLLATE NOCASE ASC
        """,
    )
    fun observeAll(): Flow<List<TrackWithFavorite>>

    @Query(
        """
        SELECT tracks.*, 1 AS isFavorite
        FROM tracks
        INNER JOIN favorites ON tracks.id = favorites.trackId
        ORDER BY favorites.addedAtEpochMs DESC
        """,
    )
    fun observeFavorites(): Flow<List<TrackWithFavorite>>

    @Query(
        """
        SELECT tracks.*, CASE WHEN favorites.trackId IS NOT NULL THEN 1 ELSE 0 END AS isFavorite
        FROM tracks
        LEFT JOIN favorites ON tracks.id = favorites.trackId
        WHERE tracks.albumId = :albumId
        ORDER BY tracks.discNumber ASC, tracks.trackNumber ASC
        """,
    )
    fun observeByAlbum(albumId: Long): Flow<List<TrackWithFavorite>>

    @Query(
        """
        SELECT tracks.*, CASE WHEN favorites.trackId IS NOT NULL THEN 1 ELSE 0 END AS isFavorite
        FROM tracks
        LEFT JOIN favorites ON tracks.id = favorites.trackId
        WHERE tracks.artistId = :artistId
        ORDER BY tracks.albumTitle COLLATE NOCASE ASC, tracks.discNumber ASC, tracks.trackNumber ASC
        """,
    )
    fun observeByArtist(artistId: Long): Flow<List<TrackWithFavorite>>

    @Query(
        """
        SELECT tracks.*, CASE WHEN favorites.trackId IS NOT NULL THEN 1 ELSE 0 END AS isFavorite
        FROM tracks
        LEFT JOIN favorites ON tracks.id = favorites.trackId
        WHERE tracks.folderPath = :folderPath
        ORDER BY tracks.title COLLATE NOCASE ASC
        """,
    )
    fun observeByFolder(folderPath: String): Flow<List<TrackWithFavorite>>

    @Query(
        """
        SELECT
            folderPath,
            folderName,
            COUNT(*) AS trackCount,
            MIN(albumId) AS sampleAlbumId,
            MIN(uri) AS sampleTrackUri
        FROM tracks
        GROUP BY folderPath
        ORDER BY folderName COLLATE NOCASE ASC
        """,
    )
    fun observeFolders(): Flow<List<FolderSummaryRow>>

    @Query(
        """
        SELECT tracks.*, CASE WHEN favorites.trackId IS NOT NULL THEN 1 ELSE 0 END AS isFavorite
        FROM tracks
        LEFT JOIN favorites ON tracks.id = favorites.trackId
        WHERE tracks.title LIKE '%' || :query || '%'
           OR tracks.artistName LIKE '%' || :query || '%'
           OR tracks.albumTitle LIKE '%' || :query || '%'
        ORDER BY tracks.title COLLATE NOCASE ASC
        LIMIT 100
        """,
    )
    fun search(query: String): Flow<List<TrackWithFavorite>>

    @Query(
        """
        SELECT tracks.*, CASE WHEN favorites.trackId IS NOT NULL THEN 1 ELSE 0 END AS isFavorite
        FROM tracks
        LEFT JOIN favorites ON tracks.id = favorites.trackId
        WHERE tracks.id = :trackId
        LIMIT 1
        """,
    )
    suspend fun getById(trackId: Long): TrackWithFavorite?

    @Query(
        """
        SELECT tracks.*, CASE WHEN favorites.trackId IS NOT NULL THEN 1 ELSE 0 END AS isFavorite
        FROM tracks
        LEFT JOIN favorites ON tracks.id = favorites.trackId
        WHERE tracks.id IN (:ids)
        """,
    )
    suspend fun getByIdsChunk(ids: List<Long>): List<TrackWithFavorite>

    /**
     * Loads tracks matching [ids] while staying under SQLite's bind parameter limit.
     */
    suspend fun getByIds(ids: List<Long>): List<TrackWithFavorite> {
        if (ids.isEmpty()) return emptyList()
        return ids.distinct().chunked(SQLITE_BIND_CHUNK_SIZE).flatMap { chunk ->
            getByIdsChunk(chunk)
        }
    }

    @Query("SELECT id, dateModifiedSec, folderName FROM tracks")
    suspend fun idsWithModified(): List<IdModified>

    @Upsert
    suspend fun upsertAll(items: List<TrackEntity>)

    @Query("UPDATE tracks SET lastSeenScanId = :scanId WHERE id IN (:ids)")
    suspend fun touchSeenChunk(
        ids: List<Long>,
        scanId: Long,
    )

    /**
     * Marks unchanged [ids] as seen in [scanId] while staying well under SQLite's 999 bind limit.
     */
    suspend fun touchSeen(
        ids: List<Long>,
        scanId: Long,
    ) {
        if (ids.isEmpty()) return
        ids.chunked(SQLITE_BIND_CHUNK_SIZE).forEach { chunk ->
            touchSeenChunk(ids = chunk, scanId = scanId)
        }
    }

    @Query("DELETE FROM tracks WHERE lastSeenScanId != :scanId")
    suspend fun deleteNotSeen(scanId: Long)

    private companion object {
        const val SQLITE_BIND_CHUNK_SIZE = 500
    }
}
