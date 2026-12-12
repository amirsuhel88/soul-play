package com.amir.musicplayer.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.amir.musicplayer.data.local.db.entity.FavoriteEntity

/**
 * Room DAO for user favorite track IDs stored independently of MediaStore rescans.
 */
@Dao
interface FavoriteDao {
    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE trackId = :trackId)")
    suspend fun isFavorite(trackId: Long): Boolean

    @Upsert
    suspend fun upsert(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE trackId = :trackId")
    suspend fun deleteByTrackId(trackId: Long)

    /** Toggles favorite membership for [trackId] and returns the resulting favorite state. */
    @Transaction
    suspend fun toggle(
        trackId: Long,
        nowEpochMs: Long,
    ): Boolean {
        val currentlyFavorite = isFavorite(trackId)
        if (currentlyFavorite) {
            deleteByTrackId(trackId)
        } else {
            upsert(FavoriteEntity(trackId = trackId, addedAtEpochMs = nowEpochMs))
        }
        return !currentlyFavorite
    }
}
