package com.amir.musicplayer.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.amir.musicplayer.data.local.db.entity.AlbumEntity
import com.amir.musicplayer.data.local.db.entity.ArtistEntity
import kotlinx.coroutines.flow.Flow

/**
 * Room DAO for aggregated album and artist tables rebuilt via SQL inside sync transactions.
 */
@Dao
interface LibraryDao {
    @Query("SELECT * FROM albums ORDER BY title COLLATE NOCASE ASC")
    fun observeAlbums(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE ASC")
    fun observeArtists(): Flow<List<ArtistEntity>>

    @Query("DELETE FROM albums")
    suspend fun clearAlbums()

    @Query(
        """
        INSERT INTO albums (id, title, artistName, trackCount, firstYear, sampleTrackUri)
        SELECT
            albumId,
            MIN(albumTitle),
            MIN(artistName),
            COUNT(*),
            COALESCE(MIN(CASE WHEN year > 0 THEN year ELSE NULL END), 0),
            MIN(uri)
        FROM tracks
        GROUP BY albumId
        """,
    )
    suspend fun insertAggregatedAlbums()

    @Query("DELETE FROM artists")
    suspend fun clearArtists()

    @Query(
        """
        INSERT INTO artists (id, name, trackCount, albumCount)
        SELECT
            artistId,
            MIN(artistName),
            COUNT(*),
            COUNT(DISTINCT albumId)
        FROM tracks
        GROUP BY artistId
        """,
    )
    suspend fun insertAggregatedArtists()

    /** Rebuilds derived album and artist summaries from the current tracks table. */
    @Transaction
    suspend fun rebuildAlbumsAndArtists() {
        clearAlbums()
        insertAggregatedAlbums()
        clearArtists()
        insertAggregatedArtists()
    }
}
