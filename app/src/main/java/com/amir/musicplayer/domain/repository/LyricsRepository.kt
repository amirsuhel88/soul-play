package com.amir.musicplayer.domain.repository

import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.model.TrackLyrics
import kotlinx.coroutines.flow.Flow

/**
 * Resolves, imports, caches, and observes lyrics for audio tracks.
 */
interface LyricsRepository {
    /**
     * Observes the best available [TrackLyrics] for [track], reactively updating when local
     * imported/cached lyrics or online-fetch preferences change.
     */
    fun observeTrackLyrics(track: Track): Flow<TrackLyrics>

    /**
     * Parses and persists a user-imported `.lrc` text payload for [trackId].
     */
    suspend fun importLrcLyrics(
        trackId: Long,
        rawLrc: String,
    ): Outcome<TrackLyrics>

    /**
     * Fetches lyrics for [track] from the optional online provider (LRCLIB) and caches them
     * locally in Room.
     */
    suspend fun fetchOnlineLyrics(
        track: Track,
        forceRefresh: Boolean = false,
    ): Outcome<TrackLyrics>

    /**
     * Removes any imported or cached lyrics stored in Room for [trackId].
     */
    suspend fun clearCachedLyrics(trackId: Long): Outcome<Unit>
}
