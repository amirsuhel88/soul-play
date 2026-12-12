package com.amir.musicplayer.testing

import com.amir.musicplayer.domain.model.Album
import com.amir.musicplayer.domain.model.Artist
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.ScanState
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.amir.musicplayer.domain.repository.LibrarySyncController
import com.amir.musicplayer.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class FakeLibraryRepository : LibraryRepository {
    val tracksFlow = MutableStateFlow<List<Track>>(emptyList())
    val albumsFlow = MutableStateFlow<List<Album>>(emptyList())
    val artistsFlow = MutableStateFlow<List<Artist>>(emptyList())
    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    override val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    var nextRescanOutcome: Outcome<Unit> = Outcome.Success(Unit)
    var nextFavoriteOutcome: Outcome<Boolean>? = null
    var rescanCalls: Int = 0
        private set

    fun emitScanState(state: ScanState) {
        _scanState.value = state
    }

    override fun observeTracks(): Flow<List<Track>> = tracksFlow

    override fun observeTracksByAlbum(albumId: Long): Flow<List<Track>> =
        tracksFlow.map { tracks -> tracks.filter { it.albumId == albumId } }

    override fun observeAlbums(): Flow<List<Album>> = albumsFlow

    override fun observeArtists(): Flow<List<Artist>> = artistsFlow

    override fun searchTracks(query: String): Flow<List<Track>> =
        tracksFlow.map { tracks ->
            tracks.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artistName.contains(query, ignoreCase = true)
            }
        }

    override suspend fun getTrack(trackId: Long): Track? = tracksFlow.value.firstOrNull { it.id == trackId }

    override suspend fun getTracksByIds(trackIds: List<Long>): Map<Long, Track> {
        val idSet = trackIds.toSet()
        return tracksFlow.value
            .filter { it.id in idSet }
            .associateBy { it.id }
    }

    override suspend fun rescan(): Outcome<Unit> {
        rescanCalls += 1
        return nextRescanOutcome
    }

    override suspend fun toggleFavorite(trackId: Long): Outcome<Boolean> {
        nextFavoriteOutcome?.let { return it }
        var nowFav = false
        tracksFlow.value =
            tracksFlow.value.map { track ->
                if (track.id == trackId) {
                    nowFav = !track.isFavorite
                    track.copy(isFavorite = nowFav)
                } else {
                    track
                }
            }
        return Outcome.Success(nowFav)
    }
}

class FakeSettingsRepository(
    initialMinDurationMs: Long = 30_000L,
    initialAudioOffloadEnabled: Boolean = true,
) : SettingsRepository {
    val minDurationMsFlow = MutableStateFlow(initialMinDurationMs)
    val audioOffloadEnabledFlow = MutableStateFlow(initialAudioOffloadEnabled)

    override fun observeMinDurationMs(): Flow<Long> = minDurationMsFlow

    override fun observeAudioOffloadEnabled(): Flow<Boolean> = audioOffloadEnabledFlow

    override suspend fun setAudioOffloadEnabled(enabled: Boolean) {
        audioOffloadEnabledFlow.value = enabled
    }
}

class FakeLibrarySyncController : LibrarySyncController {
    var startedCount: Int = 0
        private set
    var stoppedCount: Int = 0
        private set

    override fun startIfNeeded() {
        startedCount += 1
    }

    override fun stop() {
        stoppedCount += 1
    }
}
