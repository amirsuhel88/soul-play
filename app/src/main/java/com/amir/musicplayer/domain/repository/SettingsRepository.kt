package com.amir.musicplayer.domain.repository

import com.amir.musicplayer.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

/**
 * Persistent user preferences controlling library scanning, playback, and theming behavior.
 */
interface SettingsRepository {
    /** Minimum track duration in milliseconds required to include an audio file in the library. */
    fun observeMinDurationMs(): Flow<Long>

    /** Persists a new minimum track duration threshold in milliseconds. */
    suspend fun setMinDurationMs(durationMs: Long)

    /** Emits whether hardware audio offload is enabled for playback. */
    fun observeAudioOffloadEnabled(): Flow<Boolean>

    /** Persists whether hardware audio offload should be enabled. */
    suspend fun setAudioOffloadEnabled(enabled: Boolean)

    /** Emits the selected color theming strategy. */
    fun observeThemeMode(): Flow<ThemeMode>

    /** Persists the selected [ThemeMode]. */
    suspend fun setThemeMode(mode: ThemeMode)

    /** Emits whether album-art theming should apply only inside the Now Playing surface. */
    fun observeThemeOnlyOnNowPlaying(): Flow<Boolean>

    /** Persists whether album-art theming is limited to the Now Playing surface. */
    suspend fun setThemeOnlyOnNowPlaying(enabled: Boolean)

    /** Emits whether the expanded Now Playing sheet always uses a dark theme. */
    fun observeForceDarkNowPlaying(): Flow<Boolean>

    /** Persists whether the expanded Now Playing sheet always uses a dark theme. */
    suspend fun setForceDarkNowPlaying(enabled: Boolean)

    /** Emits whether the live audio waveform visualizer is enabled. */
    fun observeVisualizerEnabled(): Flow<Boolean>

    /** Persists whether the live audio waveform visualizer is enabled. */
    suspend fun setVisualizerEnabled(enabled: Boolean)

    /** Emits the last extracted album-art theme seed ARGB value for instant cold-start theming. */
    fun observeLastThemeSeed(): Flow<Int>

    /** Persists the last extracted album-art theme seed ARGB value. */
    suspend fun setLastThemeSeed(seedArgb: Int)
}
