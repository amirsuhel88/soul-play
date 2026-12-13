package com.amir.musicplayer.data.local.db.entity

import androidx.room.Embedded

/**
 * Projected playlist row combining [PlaylistEntity] with aggregated track count and fallback cover art.
 */
data class PlaylistSummaryRow(
    @Embedded val playlist: PlaylistEntity,
    val trackCount: Int,
    val firstTrackAlbumId: Long?,
    val firstTrackUri: String?,
)
