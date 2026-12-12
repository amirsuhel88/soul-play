package com.amir.musicplayer.domain.model

/**
 * Aggregated album summary derived from indexed tracks in Room.
 */
data class Album(
    val id: Long,
    val title: String,
    val artistName: String,
    val trackCount: Int,
    val firstYear: Int,
    val sampleTrackUri: String,
)
