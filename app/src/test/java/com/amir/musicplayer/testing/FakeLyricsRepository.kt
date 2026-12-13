package com.amir.musicplayer.testing

import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.model.TrackLyrics
import com.amir.musicplayer.domain.repository.LyricsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeLyricsRepository(
    initialLyrics: Map<Long, TrackLyrics> = emptyMap(),
) : LyricsRepository {
    val lyricsMapFlow = MutableStateFlow(initialLyrics)
    var remoteFetchOutcome: Outcome<TrackLyrics>? = null
    var lastImportedTrackId: Long? = null

    override fun observeTrackLyrics(track: Track): Flow<TrackLyrics> =
        lyricsMapFlow.map { it[track.id] ?: TrackLyrics.Unavailable }

    override suspend fun importLrcLyrics(
        trackId: Long,
        rawLrc: String,
    ): Outcome<TrackLyrics> {
        lastImportedTrackId = trackId
        val result = lyricsMapFlow.value[trackId] ?: return Outcome.Failure(AppError.InvalidInput)
        return Outcome.Success(result)
    }

    override suspend fun fetchOnlineLyrics(
        track: Track,
        forceRefresh: Boolean,
    ): Outcome<TrackLyrics> {
        val override = remoteFetchOutcome
        if (override != null) {
            if (override is Outcome.Success) {
                lyricsMapFlow.value = lyricsMapFlow.value + (track.id to override.value)
            }
            return override
        }
        return Outcome.Success(lyricsMapFlow.value[track.id] ?: TrackLyrics.Unavailable)
    }

    override suspend fun clearCachedLyrics(trackId: Long): Outcome<Unit> {
        lyricsMapFlow.value = lyricsMapFlow.value - trackId
        return Outcome.Success(Unit)
    }
}
