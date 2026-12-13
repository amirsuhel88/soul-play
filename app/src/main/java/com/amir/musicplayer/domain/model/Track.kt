package com.amir.musicplayer.domain.model

/**
 * Domain representation of an audio track indexed from MediaStore and stored in Room.
 */
data class Track(
    val id: Long,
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
    val albumArtUri: String,
    val isFavorite: Boolean = false,
    val folderPath: String = "",
    val folderName: String = "",
)
