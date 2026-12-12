package com.amir.musicplayer.domain.repository

/**
 * Controls the lifecycle of reactive background library synchronization after permission grant.
 */
interface LibrarySyncController {
    /** Starts observing external audio changes if not already running. */
    fun startIfNeeded()

    /** Stops observing external audio changes so a future grant can re-attach cleanly. */
    fun stop()
}
