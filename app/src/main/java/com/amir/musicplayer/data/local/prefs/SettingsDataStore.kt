package com.amir.musicplayer.data.local.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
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
        /** Emits the minimum track duration threshold in milliseconds (defaults to 30 seconds). */
        val minDurationMs: Flow<Long> =
            dataStore.data
                .catch { exception ->
                    if (exception is IOException) {
                        Timber.w(exception, "Failed to read settings preferences; using defaults")
                        emit(emptyPreferences())
                    } else {
                        throw exception
                    }
                }.map { prefs -> prefs[Keys.MIN_DURATION_MS] ?: DEFAULT_MIN_DURATION_MS }

        /** Persists a new minimum track duration threshold in milliseconds. */
        suspend fun setMinDurationMs(durationMs: Long) {
            require(durationMs >= 0L) { "Minimum duration must be non-negative" }
            dataStore.edit { prefs ->
                prefs[Keys.MIN_DURATION_MS] = durationMs
            }
        }

        object Keys {
            val MIN_DURATION_MS = longPreferencesKey("min_duration_ms")
        }

        companion object {
            const val DEFAULT_MIN_DURATION_MS = 30_000L
        }
    }
