package com.amir.musicplayer.testing

import com.amir.musicplayer.domain.model.Album
import com.amir.musicplayer.domain.model.Artist
import com.amir.musicplayer.domain.model.FolderSummary
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.PlaybackTuning
import com.amir.musicplayer.domain.model.ScanState
import com.amir.musicplayer.domain.model.ThemeMode
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.amir.musicplayer.domain.repository.LibrarySyncController
import com.amir.musicplayer.domain.repository.LyricsPreferencesRepository
import com.amir.musicplayer.domain.repository.PlaybackTuningRepository
import com.amir.musicplayer.domain.repository.SettingsRepository
import com.amir.musicplayer.playback.PlaybackResumptionStore
import com.amir.musicplayer.playback.PlaybackServiceNoticeStore
import com.amir.musicplayer.playback.SavedPlaybackQueue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class FakeLibraryRepository : LibraryRepository {
    val tracksFlow = MutableStateFlow<List<Track>>(emptyList())
    val albumsFlow = MutableStateFlow<List<Album>>(emptyList())
    val artistsFlow = MutableStateFlow<List<Artist>>(emptyList())
    val foldersFlow = MutableStateFlow<List<FolderSummary>>(emptyList())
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

    override fun observeFavoriteTracks(): Flow<List<Track>> =
        tracksFlow.map { tracks -> tracks.filter { it.isFavorite } }

    override fun observeTracksByAlbum(albumId: Long): Flow<List<Track>> =
        tracksFlow.map { tracks -> tracks.filter { it.albumId == albumId } }

    override fun observeTracksByArtist(artistId: Long): Flow<List<Track>> =
        tracksFlow.map { tracks -> tracks.filter { it.artistId == artistId } }

    override fun observeTracksByFolder(folderPath: String): Flow<List<Track>> =
        tracksFlow.map { tracks -> tracks.filter { it.folderPath == folderPath } }

    override fun observeAlbums(): Flow<List<Album>> = albumsFlow

    override fun observeArtists(): Flow<List<Artist>> = artistsFlow

    override fun observeFolders(): Flow<List<FolderSummary>> =
        foldersFlow.map { explicit ->
            explicit.ifEmpty {
                tracksFlow.value
                    .groupBy { it.folderPath }
                    .map { (path, group) ->
                        val first = group.first()
                        FolderSummary(
                            path = path,
                            name = first.folderName.ifBlank { path.substringAfterLast('/') },
                            trackCount = group.size,
                            sampleAlbumId = first.albumId,
                            sampleTrackUri = first.uri,
                        )
                    }.sortedBy { it.name.lowercase() }
            }
        }

    override fun searchTracks(query: String): Flow<List<Track>> =
        tracksFlow.map { tracks ->
            tracks.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artistName.contains(query, ignoreCase = true) ||
                    it.albumTitle.contains(query, ignoreCase = true)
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
    initialThemeMode: ThemeMode = ThemeMode.ALBUM_ART,
    initialThemeOnlyOnNowPlaying: Boolean = false,
    initialForceDarkNowPlaying: Boolean = false,
    initialVisualizerEnabled: Boolean = true,
    initialLastThemeSeed: Int = 0xFF6750A4.toInt(),
    initialOnlineLyricsEnabled: Boolean = false,
    initialPlaybackSpeed: Float = 1.0f,
    initialPlaybackPitch: Float = 1.0f,
    initialCrossfadeSeconds: Int = 0,
) : SettingsRepository,
    LyricsPreferencesRepository,
    PlaybackTuningRepository {
    val minDurationMsFlow = MutableStateFlow(initialMinDurationMs)
    val audioOffloadEnabledFlow = MutableStateFlow(initialAudioOffloadEnabled)
    val themeModeFlow = MutableStateFlow(initialThemeMode)
    val themeOnlyOnNowPlayingFlow = MutableStateFlow(initialThemeOnlyOnNowPlaying)
    val forceDarkNowPlayingFlow = MutableStateFlow(initialForceDarkNowPlaying)
    val visualizerEnabledFlow = MutableStateFlow(initialVisualizerEnabled)
    val lastThemeSeedFlow = MutableStateFlow(initialLastThemeSeed)
    val onlineLyricsEnabledFlow = MutableStateFlow(initialOnlineLyricsEnabled)
    val playbackTuningFlow =
        MutableStateFlow(
            PlaybackTuning(
                speed = initialPlaybackSpeed,
                pitch = initialPlaybackPitch,
                crossfadeSeconds = initialCrossfadeSeconds,
            ),
        )

    override fun observeMinDurationMs(): Flow<Long> = minDurationMsFlow

    override suspend fun setMinDurationMs(durationMs: Long) {
        minDurationMsFlow.value = durationMs
    }

    override fun observeAudioOffloadEnabled(): Flow<Boolean> = audioOffloadEnabledFlow

    override suspend fun setAudioOffloadEnabled(enabled: Boolean) {
        audioOffloadEnabledFlow.value = enabled
    }

    override fun observeThemeMode(): Flow<ThemeMode> = themeModeFlow

    override suspend fun setThemeMode(mode: ThemeMode) {
        themeModeFlow.value = mode
    }

    override fun observeThemeOnlyOnNowPlaying(): Flow<Boolean> = themeOnlyOnNowPlayingFlow

    override suspend fun setThemeOnlyOnNowPlaying(enabled: Boolean) {
        themeOnlyOnNowPlayingFlow.value = enabled
    }

    override fun observeForceDarkNowPlaying(): Flow<Boolean> = forceDarkNowPlayingFlow

    override suspend fun setForceDarkNowPlaying(enabled: Boolean) {
        forceDarkNowPlayingFlow.value = enabled
    }

    override fun observeVisualizerEnabled(): Flow<Boolean> = visualizerEnabledFlow

    override suspend fun setVisualizerEnabled(enabled: Boolean) {
        visualizerEnabledFlow.value = enabled
    }

    override fun observeLastThemeSeed(): Flow<Int> = lastThemeSeedFlow

    override suspend fun setLastThemeSeed(seedArgb: Int) {
        lastThemeSeedFlow.value = seedArgb
    }

    override fun observeOnlineLyricsEnabled(): Flow<Boolean> = onlineLyricsEnabledFlow

    override suspend fun setOnlineLyricsEnabled(enabled: Boolean) {
        onlineLyricsEnabledFlow.value = enabled
    }

    override fun observePlaybackTuning(): Flow<PlaybackTuning> = playbackTuningFlow

    override suspend fun setPlaybackParameters(
        speed: Float,
        pitch: Float,
    ) {
        playbackTuningFlow.value = playbackTuningFlow.value.copy(speed = speed, pitch = pitch)
    }

    override suspend fun setCrossfadeSeconds(seconds: Int) {
        playbackTuningFlow.value = playbackTuningFlow.value.copy(crossfadeSeconds = seconds)
    }
}

class FakePlaybackServiceNoticeStore : PlaybackServiceNoticeStore {
    val foregroundServiceRestrictedFlow = MutableStateFlow(false)
    val notificationPromptShownFlow = MutableStateFlow(false)

    override fun observeForegroundServiceRestricted(): Flow<Boolean> = foregroundServiceRestrictedFlow

    override suspend fun setForegroundServiceRestricted(restricted: Boolean) {
        foregroundServiceRestrictedFlow.value = restricted
    }

    override fun observeNotificationPromptShown(): Flow<Boolean> = notificationPromptShownFlow

    override suspend fun setNotificationPromptShown(shown: Boolean) {
        notificationPromptShownFlow.value = shown
    }
}

class FakePlaybackResumptionStore(
    initialQueue: SavedPlaybackQueue? = null,
) : PlaybackResumptionStore {
    var currentQueue: SavedPlaybackQueue? = initialQueue
        private set

    override suspend fun read(): SavedPlaybackQueue? = currentQueue

    override suspend fun save(queue: SavedPlaybackQueue) {
        currentQueue = queue
    }

    override suspend fun clear() {
        currentQueue = null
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
