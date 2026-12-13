package com.amir.musicplayer.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Persistent preference controlling optional online lyrics fetching (LRCLIB).
 */
interface LyricsPreferencesRepository {
    /** Emits whether optional online LRCLIB lyrics lookup is enabled (defaults to `false`). */
    fun observeOnlineLyricsEnabled(): Flow<Boolean>

    /** Persists whether optional online LRCLIB lyrics lookup is enabled. */
    suspend fun setOnlineLyricsEnabled(enabled: Boolean)
}
