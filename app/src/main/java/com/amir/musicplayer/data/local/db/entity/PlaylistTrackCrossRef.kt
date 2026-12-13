package com.amir.musicplayer.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Ordered many-to-many junction linking [PlaylistEntity] rows to [TrackEntity] IDs.
 *
 * No foreign key is placed on [trackId] so playlist membership survives temporary MediaStore
 * disappearances or incremental rescans, matching [FavoriteEntity].
 */
@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("playlistId"),
        Index("trackId"),
        Index(value = ["playlistId", "position"]),
    ],
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: Long,
    val position: Int,
    val addedAtEpochMs: Long,
)
