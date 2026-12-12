package com.amir.musicplayer.domain.model

/**
 * Lifecycle state of the MediaStore-to-Room library synchronization engine.
 */
sealed interface ScanState {
    /** No scan is currently running. */
    data object Idle : ScanState

    /** A scan is actively syncing [done] of [total] discovered tracks. */
    data class Scanning(
        val done: Int,
        val total: Int,
    ) : ScanState

    /** The most recent scan ended with [error]. */
    data class Failed(
        val error: AppError,
    ) : ScanState
}
