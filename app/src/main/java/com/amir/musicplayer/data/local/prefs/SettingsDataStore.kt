package com.amir.musicplayer.data.local.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * DataStore-backed storage for user library and playback preferences.
 */
@Singleton
class SettingsDataStore
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) {
        private val safeData: Flow<Preferences> =
            dataStore.data.catch { exception ->
                if (exception is IOException) {
                    Timber.w(exception, "Failed to read settings preferences; using defaults")
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }

        /** Emits the minimum track duration threshold in milliseconds (defaults to 30 seconds). */
        val minDurationMs: Flow<Long> =
            safeData.map { prefs -> prefs[Keys.MIN_DURATION_MS] ?: DEFAULT_MIN_DURATION_MS }

        /** Emits whether hardware audio offload should be enabled when supported (defaults to `true`). */
        val audioOffloadEnabled: Flow<Boolean> =
            safeData.map { prefs -> prefs[Keys.AUDIO_OFFLOAD_ENABLED] ?: DEFAULT_AUDIO_OFFLOAD_ENABLED }

        /** Persists a new minimum track duration threshold in milliseconds. */
        suspend fun setMinDurationMs(durationMs: Long) {
            require(durationMs >= 0L) { "Minimum duration must be non-negative" }
            dataStore.edit { prefs ->
                prefs[Keys.MIN_DURATION_MS] = durationMs
            }
        }

        /** Persists whether ExoPlayer hardware audio offload is enabled. */
        suspend fun setAudioOffloadEnabled(enabled: Boolean) {
            dataStore.edit { prefs ->
                prefs[Keys.AUDIO_OFFLOAD_ENABLED] = enabled
            }
        }

        object Keys {
            val MIN_DURATION_MS = longPreferencesKey("min_duration_ms")
            val AUDIO_OFFLOAD_ENABLED = booleanPreferencesKey("audio_offload_enabled")
        }

        companion object {
            const val DEFAULT_MIN_DURATION_MS = 30_000L
            const val DEFAULT_AUDIO_OFFLOAD_ENABLED = true
        }
    }
