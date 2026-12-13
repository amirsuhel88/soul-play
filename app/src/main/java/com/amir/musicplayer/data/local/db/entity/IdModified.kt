package com.amir.musicplayer.data.local.db.entity

/**
 * Lightweight projection for incremental MediaStore-to-Room diffing.
 */
data class IdModified(
    val id: Long,
    val dateModifiedSec: Long,
    val folderName: String = "",
)
