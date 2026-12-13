package com.amir.musicplayer.playback

import kotlinx.coroutines.flow.Flow

/**
 * Persists transient system-level playback service notices across process restarts.
 */
interface PlaybackServiceNoticeStore {
    /** Emits whether Android recently blocked starting the playback foreground service. */
    fun observeForegroundServiceRestricted(): Flow<Boolean>

    /** Persists or clears the foreground-service restriction notice flag. */
    suspend fun setForegroundServiceRestricted(restricted: Boolean)

    /** Emits whether the first-playback notification permission prompt has already been shown. */
    fun observeNotificationPromptShown(): Flow<Boolean>

    /** Persists whether the first-playback notification permission prompt has been shown. */
    suspend fun setNotificationPromptShown(shown: Boolean)
}
