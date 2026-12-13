package com.amir.musicplayer.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room representation of an indexed audio file from MediaStore.
 * User-owned flags such as favorites live in [FavoriteEntity] so rescans never overwrite user data.
 */
@Entity(
    tableName = "tracks",
    indices = [
        Index("albumId"),
        Index("artistId"),
        Index("title"),
        Index("dateModifiedSec"),
        Index("lastSeenScanId"),
        Index("folderPath"),
    ],
)
data class TrackEntity(
    @PrimaryKey val id: Long,
    val uri: String,
    val title: String,
    val artistId: Long,
    val artistName: String,
    val albumId: Long,
    val albumTitle: String,
    val durationMs: Long,
    val trackNumber: Int,
    val discNumber: Int,
    val year: Int,
    val mimeType: String,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val lastSeenScanId: Long = 0L,
    @ColumnInfo(defaultValue = "") val folderPath: String = "",
    @ColumnInfo(defaultValue = "") val folderName: String = "",
)
