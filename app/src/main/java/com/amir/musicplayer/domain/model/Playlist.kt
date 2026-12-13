package com.amir.musicplayer.domain.model

/**
 * Domain model representing a user-created playlist and its summary artwork metadata.
 */
data class Playlist(
    val id: Long,
    val title: String,
    val createdAtEpochMs: Long,
    val artworkUri: String,
    val trackCount: Int,
    val firstTrackAlbumId: Long? = null,
    val firstTrackUri: String? = null,
)
