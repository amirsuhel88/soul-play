package com.amir.musicplayer.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Persistent user preferences controlling library scanning and playback behavior.
 */
interface SettingsRepository {
    /** Minimum track duration in milliseconds required to include an audio file in the library. */
    fun observeMinDurationMs(): Flow<Long>

    /** Emits whether hardware audio offload is enabled for playback. */
    fun observeAudioOffloadEnabled(): Flow<Boolean>

    /** Persists whether hardware audio offload should be enabled. */
    suspend fun setAudioOffloadEnabled(enabled: Boolean)
}
