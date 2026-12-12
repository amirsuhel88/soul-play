package com.amir.musicplayer.domain.model

/**
 * Aggregated artist summary derived from indexed tracks in Room.
 */
data class Artist(
    val id: Long,
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
)
