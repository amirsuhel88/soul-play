package com.amir.musicplayer.data.local.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.amir.musicplayer.domain.model.ThemeMode
import com.amir.musicplayer.playback.SavedPlaybackQueue
import com.amir.musicplayer.playback.TransitionFadeEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * DataStore-backed storage for user library, playback, and theming preferences.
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

        /** Emits the selected color [ThemeMode] (defaults to [ThemeMode.ALBUM_ART]). */
        val themeMode: Flow<ThemeMode> =
            safeData.map { prefs ->
                prefs[Keys.THEME_MODE]
                    ?.let { raw -> ThemeMode.entries.firstOrNull { it.name == raw } }
                    ?: ThemeMode.ALBUM_ART
            }

        /** Emits whether album-art theming applies only inside Now Playing (defaults to `false`). */
        val themeOnlyOnNowPlaying: Flow<Boolean> =
            safeData.map { prefs -> prefs[Keys.THEME_ONLY_ON_NOW_PLAYING] ?: false }

        /** Emits whether the expanded Now Playing sheet always uses a dark palette (defaults to `false`). */
        val forceDarkNowPlaying: Flow<Boolean> =
            safeData.map { prefs -> prefs[Keys.FORCE_DARK_NOW_PLAYING] ?: false }

        /** Emits whether the audio visualizer is enabled (defaults to `true`). */
        val visualizerEnabled: Flow<Boolean> =
            safeData.map { prefs -> prefs[Keys.VISUALIZER_ENABLED] ?: true }

        /** Emits the last extracted album-art seed color for cold-start continuity. */
        val lastThemeSeed: Flow<Int> =
            safeData.map { prefs -> prefs[Keys.LAST_THEME_SEED] ?: DEFAULT_THEME_SEED }

        /** Emits whether optional online lyrics lookup (LRCLIB) is enabled (defaults to `false`). */
        val onlineLyricsEnabled: Flow<Boolean> =
            safeData.map { prefs -> prefs[Keys.ONLINE_LYRICS_ENABLED] ?: false }

        /** Emits whether Android blocked a background foreground-service start since last check. */
        val foregroundServiceRestricted: Flow<Boolean> =
            safeData.map { prefs -> prefs[Keys.FOREGROUND_SERVICE_RESTRICTED] ?: false }

        /** Emits whether the post-notifications permission rationale has already been shown. */
        val notificationPromptShown: Flow<Boolean> =
            safeData.map { prefs -> prefs[Keys.NOTIFICATION_PROMPT_SHOWN] ?: false }

        /** Emits the persisted playback speed (`0.5f..2.0f`, default `1.0f`). */
        val playbackSpeed: Flow<Float> =
            safeData.map { prefs ->
                TransitionFadeEngine.clampPlaybackSpeed(
                    prefs[Keys.PLAYBACK_SPEED] ?: TransitionFadeEngine.DEFAULT_PLAYBACK_SPEED,
                )
            }

        /** Emits the persisted playback pitch (`0.5f..2.0f`, default `1.0f`). */
        val playbackPitch: Flow<Float> =
            safeData.map { prefs ->
                TransitionFadeEngine.clampPlaybackPitch(
                    prefs[Keys.PLAYBACK_PITCH] ?: TransitionFadeEngine.DEFAULT_PLAYBACK_PITCH,
                )
            }

        /** Emits the configured crossfade transition duration in seconds (`0..12`). */
        val crossfadeSeconds: Flow<Int> =
            safeData.map { prefs ->
                TransitionFadeEngine.clampCrossfadeSeconds(
                    prefs[Keys.CROSSFADE_SECONDS] ?: 0,
                )
            }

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

        /** Persists the selected [ThemeMode]. */
        suspend fun setThemeMode(mode: ThemeMode) {
            dataStore.edit { prefs ->
                prefs[Keys.THEME_MODE] = mode.name
            }
        }

        /** Persists whether album-art theming applies only inside Now Playing. */
        suspend fun setThemeOnlyOnNowPlaying(enabled: Boolean) {
            dataStore.edit { prefs ->
                prefs[Keys.THEME_ONLY_ON_NOW_PLAYING] = enabled
            }
        }

        /** Persists whether the expanded Now Playing sheet forces dark mode. */
        suspend fun setForceDarkNowPlaying(enabled: Boolean) {
            dataStore.edit { prefs ->
                prefs[Keys.FORCE_DARK_NOW_PLAYING] = enabled
            }
        }

        /** Persists whether the audio visualizer is enabled. */
        suspend fun setVisualizerEnabled(enabled: Boolean) {
            dataStore.edit { prefs ->
                prefs[Keys.VISUALIZER_ENABLED] = enabled
            }
        }

        /** Persists the last extracted album-art seed ARGB integer. */
        suspend fun setLastThemeSeed(seedArgb: Int) {
            dataStore.edit { prefs ->
                prefs[Keys.LAST_THEME_SEED] = seedArgb
            }
        }

        /** Persists whether optional online LRCLIB lyrics lookup is enabled. */
        suspend fun setOnlineLyricsEnabled(enabled: Boolean) {
            dataStore.edit { prefs ->
                prefs[Keys.ONLINE_LYRICS_ENABLED] = enabled
            }
        }

        /** Persists whether the system blocked a foreground service start. */
        suspend fun setForegroundServiceRestricted(restricted: Boolean) {
            dataStore.edit { prefs ->
                prefs[Keys.FOREGROUND_SERVICE_RESTRICTED] = restricted
            }
        }

        /** Persists whether the notification permission prompt has been shown once. */
        suspend fun setNotificationPromptShown(shown: Boolean) {
            dataStore.edit { prefs ->
                prefs[Keys.NOTIFICATION_PROMPT_SHOWN] = shown
            }
        }

        /** Persists playback speed (`0.5f..2.0f`). */
        suspend fun setPlaybackSpeed(speed: Float) {
            dataStore.edit { prefs ->
                prefs[Keys.PLAYBACK_SPEED] = TransitionFadeEngine.clampPlaybackSpeed(speed)
            }
        }

        /** Persists playback pitch (`0.5f..2.0f`). */
        suspend fun setPlaybackPitch(pitch: Float) {
            dataStore.edit { prefs ->
                prefs[Keys.PLAYBACK_PITCH] = TransitionFadeEngine.clampPlaybackPitch(pitch)
            }
        }

        /** Persists track-transition crossfade duration in seconds (`0..12`). */
        suspend fun setCrossfadeSeconds(seconds: Int) {
            dataStore.edit { prefs ->
                prefs[Keys.CROSSFADE_SECONDS] = TransitionFadeEngine.clampCrossfadeSeconds(seconds)
            }
        }

        /** Reads the saved playback queue snapshot for session resumption, or `null` if none exists. */
        suspend fun readPlaybackQueue(): SavedPlaybackQueue? {
            val prefs = safeData.first()
            val trackIds =
                prefs[Keys.RESUMPTION_TRACK_IDS]
                    .orEmpty()
                    .split(',')
                    .mapNotNull { it.toLongOrNull() }
            if (trackIds.isEmpty()) return null
            val startIndex = (prefs[Keys.RESUMPTION_START_INDEX] ?: 0).coerceIn(0, trackIds.lastIndex)
            val startPositionMs = (prefs[Keys.RESUMPTION_POSITION_MS] ?: 0L).coerceAtLeast(0L)
            return SavedPlaybackQueue(
                trackIds = trackIds,
                startIndex = startIndex,
                startPositionMs = startPositionMs,
            )
        }

        /** Persists the active playback queue snapshot for session resumption. */
        suspend fun savePlaybackQueue(queue: SavedPlaybackQueue) {
            if (queue.trackIds.isEmpty()) {
                clearPlaybackQueue()
                return
            }
            dataStore.edit { prefs ->
                prefs[Keys.RESUMPTION_TRACK_IDS] = queue.trackIds.joinToString(",")
                prefs[Keys.RESUMPTION_START_INDEX] = queue.startIndex.coerceIn(0, queue.trackIds.lastIndex)
                prefs[Keys.RESUMPTION_POSITION_MS] = queue.startPositionMs.coerceAtLeast(0L)
            }
        }

        /** Clears any saved playback resumption snapshot. */
        suspend fun clearPlaybackQueue() {
            dataStore.edit { prefs ->
                prefs.remove(Keys.RESUMPTION_TRACK_IDS)
                prefs.remove(Keys.RESUMPTION_START_INDEX)
                prefs.remove(Keys.RESUMPTION_POSITION_MS)
            }
        }

        object Keys {
            val MIN_DURATION_MS = longPreferencesKey("min_duration_ms")
            val AUDIO_OFFLOAD_ENABLED = booleanPreferencesKey("audio_offload_enabled")
            val THEME_MODE = stringPreferencesKey("theme_mode")
            val THEME_ONLY_ON_NOW_PLAYING = booleanPreferencesKey("theme_only_on_now_playing")
            val FORCE_DARK_NOW_PLAYING = booleanPreferencesKey("force_dark_now_playing")
            val VISUALIZER_ENABLED = booleanPreferencesKey("visualizer_enabled")
            val LAST_THEME_SEED = intPreferencesKey("last_theme_seed")
            val ONLINE_LYRICS_ENABLED = booleanPreferencesKey("online_lyrics_enabled")
            val FOREGROUND_SERVICE_RESTRICTED = booleanPreferencesKey("foreground_service_restricted")
            val NOTIFICATION_PROMPT_SHOWN = booleanPreferencesKey("notification_prompt_shown")
            val RESUMPTION_TRACK_IDS = stringPreferencesKey("resumption_track_ids")
            val RESUMPTION_START_INDEX = intPreferencesKey("resumption_start_index")
            val RESUMPTION_POSITION_MS = longPreferencesKey("resumption_position_ms")
            val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
            val PLAYBACK_PITCH = floatPreferencesKey("playback_pitch")
            val CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        }

        companion object {
            const val DEFAULT_MIN_DURATION_MS = 30_000L
            const val DEFAULT_AUDIO_OFFLOAD_ENABLED = true
            const val DEFAULT_THEME_SEED = 0xFF6750A4.toInt()
        }
    }
