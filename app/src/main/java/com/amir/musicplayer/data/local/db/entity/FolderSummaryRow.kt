package com.amir.musicplayer.data.local.db.entity

/**
 * Aggregated folder projection returned by [com.amir.musicplayer.data.local.db.dao.TrackDao.observeFolders].
 */
data class FolderSummaryRow(
    val folderPath: String,
    val folderName: String,
    val trackCount: Int,
    val sampleAlbumId: Long,
    val sampleTrackUri: String,
)
