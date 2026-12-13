package com.amir.musicplayer.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.amir.musicplayer.data.local.db.entity.TrackLyricsEntity
import kotlinx.coroutines.flow.Flow

/**
 * Room DAO for user-imported and cached remote track lyrics.
 */
@Dao
interface LyricsDao {
    @Query("SELECT * FROM track_lyrics WHERE trackId = :trackId LIMIT 1")
    fun observeByTrackId(trackId: Long): Flow<TrackLyricsEntity?>

    @Query("SELECT * FROM track_lyrics WHERE trackId = :trackId LIMIT 1")
    suspend fun getByTrackId(trackId: Long): TrackLyricsEntity?

    @Upsert
    suspend fun upsert(entity: TrackLyricsEntity)

    @Query("DELETE FROM track_lyrics WHERE trackId = :trackId")
    suspend fun deleteByTrackId(trackId: Long)
}
