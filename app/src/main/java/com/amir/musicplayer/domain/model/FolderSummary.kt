package com.amir.musicplayer.domain.model

/**
 * Aggregated folder summary derived from indexed tracks in Room.
 */
data class FolderSummary(
    val path: String,
    val name: String,
    val trackCount: Int,
    val sampleAlbumId: Long,
    val sampleTrackUri: String,
)
