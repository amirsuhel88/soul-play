package com.amir.musicplayer.ui.library

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amir.musicplayer.R
import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.ScanState
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.amir.musicplayer.domain.repository.LibrarySyncController
import com.amir.musicplayer.domain.repository.PlaylistRepository
import com.amir.musicplayer.domain.repository.SettingsRepository
import com.amir.musicplayer.domain.usecase.ObserveLibraryUseCase
import com.amir.musicplayer.domain.usecase.RescanLibraryUseCase
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.playback.PlaybackError
import com.amir.musicplayer.playback.PlaybackServiceNoticeStore
import com.amir.musicplayer.playback.PlaybackState
import com.amir.musicplayer.playback.PlayerController
import com.amir.musicplayer.playback.PositionState
import com.amir.musicplayer.playback.RepeatMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STATE_SUBSCRIPTION_TIMEOUT_MS = 5_000L
private const val MILLIS_PER_SECOND = 1_000L

/** One-off localized playlist feedback toast/snackbar payload. */
data class PlaylistToastMessage(
    @param:StringRes val messageRes: Int,
    val playlistTitle: String,
)

/**
 * ViewModel exposing Room-backed tracks, albums, artists, playlists, search filtering, and scan controls.
 */
@HiltViewModel
class LibraryViewModel
    @Inject
    constructor(
        observeLibrary: ObserveLibraryUseCase,
        private val rescanLibrary: RescanLibraryUseCase,
        private val toggleFavorite: ToggleFavoriteUseCase,
        libraryRepository: LibraryRepository,
        private val playlistRepository: PlaylistRepository,
        settingsRepository: SettingsRepository,
        private val syncController: LibrarySyncController,
        private val playerController: PlayerController,
        private val serviceNoticeStore: PlaybackServiceNoticeStore,
    ) : ViewModel() {
        private val selectedTab = MutableStateFlow(LibraryTab.SONGS)
        private val searchQuery = MutableStateFlow("")
        private val isSearchExpanded = MutableStateFlow(false)
        private val transientError = MutableStateFlow<Int?>(null)
        private val _permissionRevokedEvents = Channel<Unit>(Channel.CONFLATED)
        private val _foregroundServiceRestrictedEvents = Channel<Int>(Channel.CONFLATED)
        private val _playlistMessageEvents = Channel<PlaylistToastMessage>(Channel.BUFFERED)

        /** One-off notifications emitted when a MediaStore operation fails due to revoked permission. */
        val permissionRevokedEvents = _permissionRevokedEvents.receiveAsFlow()

        /** One-off prompts emitted when Android restricted background foreground service launch. */
        val foregroundServiceRestrictedEvents: Flow<Int> =
            _foregroundServiceRestrictedEvents.receiveAsFlow()

        /** One-off confirmations when tracks are added to a playlist. */
        val playlistMessageEvents: Flow<PlaylistToastMessage> =
            _playlistMessageEvents.receiveAsFlow()

        /** Emits `true` after the first-playback notification permission prompt has been handled. */
        val notificationPromptShown: StateFlow<Boolean> =
            serviceNoticeStore
                .observeNotificationPromptShown()
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STATE_SUBSCRIPTION_TIMEOUT_MS),
                    initialValue = true,
                )

        /** Current playback state exposed by [PlayerController]. */
        val playbackState: StateFlow<PlaybackState> = playerController.state

        /** High-frequency playback position stream collected only by seek controls. */
        val positionState: StateFlow<PositionState> = playerController.position

        /** Currently playing track exposed by [PlayerController]. */
        val currentTrack: StateFlow<Track?> = playerController.currentTrack

        /** One-off localized error message resource IDs surfaced as snackbars. */
        val playbackErrorEvents: Flow<Int> =
            playerController.errors.map { error ->
                when (error) {
                    is PlaybackError.TrackUnplayable -> R.string.playback_error_skipped_unplayable
                    PlaybackError.PermissionDenied -> {
                        _permissionRevokedEvents.trySend(Unit)
                        R.string.error_permission_revoked
                    }
                    PlaybackError.Generic -> R.string.playback_error_generic
                }
            }

        private val libraryStreams = observeLibrary()
        private var currentVisibleTracks: List<Track> = emptyList()

        init {
            libraryStreams.scanState
                .onEach { state ->
                    if (state is ScanState.Failed && state.error == AppError.PermissionDenied) {
                        _permissionRevokedEvents.trySend(Unit)
                    }
                }.launchIn(viewModelScope)

            serviceNoticeStore
                .observeForegroundServiceRestricted()
                .onEach { restricted ->
                    if (restricted) {
                        _foregroundServiceRestrictedEvents.trySend(R.string.playback_foreground_service_restricted)
                        serviceNoticeStore.setForegroundServiceRestricted(false)
                    }
                }.launchIn(viewModelScope)
        }

        private val mappedCollections =
            combine(
                libraryStreams.tracks,
                libraryStreams.albums,
                libraryStreams.artists,
                searchQuery,
            ) { tracks, albums, artists, query ->
                val trimmed = query.trim()
                val visibleTracks =
                    if (trimmed.isEmpty()) {
                        tracks
                    } else {
                        tracks.filter { track ->
                            track.title.contains(trimmed, ignoreCase = true) ||
                                track.artistName.contains(trimmed, ignoreCase = true) ||
                                track.albumTitle.contains(trimmed, ignoreCase = true)
                        }
                    }
                currentVisibleTracks = visibleTracks
                Triple(
                    visibleTracks.map { it.toUiModel() },
                    albums.map { it.toUiModel() },
                    artists.map { it.toUiModel() },
                )
            }

        private val uiControls =
            combine(
                settingsRepository.observeMinDurationMs(),
                selectedTab,
                searchQuery,
                isSearchExpanded,
                transientError,
            ) { minDurationMs, tab, query, searchActive, actionErrorRes ->
                UiControlsSnapshot(
                    minDurationSeconds = (minDurationMs / MILLIS_PER_SECOND).toInt(),
                    selectedTab = tab,
                    searchQuery = query,
                    isSearchExpanded = searchActive,
                    actionErrorRes = actionErrorRes,
                )
            }

        private val playlistCollections =
            combine(
                playlistRepository.observePlaylists(),
                libraryRepository.observeFavoriteTracks(),
                libraryRepository.observeFolders(),
            ) { playlists, favoriteTracks, folders ->
                Triple(
                    playlists.map { it.toUiModel() },
                    favoriteTracks.size,
                    folders.map { it.toUiModel() },
                )
            }

        /** Reactive UI state backed by Room flows and MediaStore scan state. */
        val uiState: StateFlow<LibraryUiState> =
            combine(
                mappedCollections,
                playlistCollections,
                libraryStreams.scanState,
                uiControls,
                playerController.currentTrack.map { it?.id },
            ) { (tracks, albums, artists), (playlists, favoritesCount, folders), scanState, controls, activeTrackId ->
                val banner = resolveBanner(scanState = scanState, actionErrorRes = controls.actionErrorRes)
                LibraryUiState.Ready(
                    tracks = tracks,
                    albums = albums,
                    artists = artists,
                    selectedTab = controls.selectedTab,
                    minDurationSeconds = controls.minDurationSeconds,
                    scanBanner = banner,
                    searchQuery = controls.searchQuery,
                    isSearchExpanded = controls.isSearchExpanded,
                    activeTrackId = activeTrackId,
                    playlists = playlists,
                    folders = folders,
                    favoritesCount = favoritesCount,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_SUBSCRIPTION_TIMEOUT_MS),
                initialValue = LibraryUiState.Loading,
            )

        /** Starts the app-scoped MediaStore observer once runtime audio permission is confirmed. */
        fun onPermissionGranted() {
            transientError.value = null
            syncController.startIfNeeded()
        }

        /** Records that the first-playback notification permission prompt has been shown. */
        fun onNotificationPermissionPromptHandled() {
            viewModelScope.launch {
                serviceNoticeStore.setNotificationPromptShown(true)
            }
        }

        /** Switches the visible tab in the library screen. */
        fun selectTab(tab: LibraryTab) {
            selectedTab.value = tab
        }

        /** Updates the active search filter query. */
        fun onSearchQueryChange(query: String) {
            searchQuery.value = query
        }

        /** Expands or collapses the inline library search field, clearing query when closed. */
        fun onSearchExpandedChange(expanded: Boolean) {
            isSearchExpanded.value = expanded
            if (!expanded) {
                searchQuery.value = ""
            }
        }

        /** Requests an immediate MediaStore-to-Room rescan. */
        fun onRescan() {
            transientError.value = null
            viewModelScope.launch {
                val outcome = rescanLibrary()
                if (outcome is Outcome.Failure) {
                    if (outcome.error == AppError.PermissionDenied) {
                        _permissionRevokedEvents.trySend(Unit)
                    }
                    transientError.value = outcome.error.toMessageRes()
                }
            }
        }

        /** Toggles favorite membership for [trackId] in persistent Room storage. */
        fun onToggleFavorite(trackId: Long) {
            transientError.value = null
            viewModelScope.launch {
                val outcome = toggleFavorite(trackId)
                if (outcome is Outcome.Failure) {
                    transientError.value = outcome.error.toMessageRes()
                }
            }
        }

        /** Starts playback from the visible song list at [index]. */
        fun onTrackSelected(index: Int) {
            val tracks = currentVisibleTracks
            if (index !in tracks.indices) return
            playerController.play(tracks = tracks, startIndex = index)
        }

        /** Toggles play/pause via [PlayerController]. */
        fun onTogglePlayPause() {
            playerController.togglePlayPause()
        }

        /** Skips to the next track in the active queue. */
        fun onNext() {
            playerController.next()
        }

        /** Restarts the current track or skips to the previous track. */
        fun onPrevious() {
            playerController.previous()
        }

        /** Seeks within the active track to [positionMs]. */
        fun onSeekTo(positionMs: Long) {
            playerController.seekTo(positionMs)
        }

        /** Cycles repeat mode across Off -> All -> One. */
        fun onCycleRepeatMode() {
            val nextMode =
                when (playerController.state.value.repeatMode) {
                    RepeatMode.Off -> RepeatMode.All
                    RepeatMode.All -> RepeatMode.One
                    RepeatMode.One -> RepeatMode.Off
                }
            playerController.setRepeatMode(nextMode)
        }

        /** Toggles shuffle mode in [PlayerController]. */
        fun onToggleShuffle() {
            val current = playerController.state.value.shuffleEnabled
            playerController.setShuffleEnabled(!current)
        }

        /** Inserts [trackId] next in the active playback queue. */
        fun onPlayNext(trackId: Long) {
            val track = currentVisibleTracks.firstOrNull { it.id == trackId } ?: return
            playerController.playNext(track)
            _playlistMessageEvents.trySend(
                PlaylistToastMessage(
                    messageRes = R.string.track_action_playing_next_toast,
                    playlistTitle = track.title,
                ),
            )
        }

        /** Appends [trackId] to the end of the active playback queue. */
        fun onAddToQueue(trackId: Long) {
            val track = currentVisibleTracks.firstOrNull { it.id == trackId } ?: return
            playerController.addToQueue(track)
            _playlistMessageEvents.trySend(
                PlaylistToastMessage(
                    messageRes = R.string.track_action_added_to_queue_toast,
                    playlistTitle = track.title,
                ),
            )
        }

        /** Creates a new playlist with optional [initialTrackId]. */
        fun onCreatePlaylist(
            title: String,
            initialTrackId: Long? = null,
        ) {
            transientError.value = null
            viewModelScope.launch {
                val initialIds = listOfNotNull(initialTrackId)
                when (val outcome = playlistRepository.createPlaylist(title = title, initialTrackIds = initialIds)) {
                    is Outcome.Success ->
                        if (initialTrackId != null) {
                            _playlistMessageEvents.trySend(
                                PlaylistToastMessage(
                                    messageRes = R.string.playlists_added_toast,
                                    playlistTitle = title.trim(),
                                ),
                            )
                        }
                    is Outcome.Failure -> transientError.value = outcome.error.toMessageRes()
                }
            }
        }

        /** Renames an existing playlist. */
        fun onRenamePlaylist(
            playlistId: Long,
            title: String,
        ) {
            transientError.value = null
            viewModelScope.launch {
                val outcome = playlistRepository.renamePlaylist(playlistId = playlistId, title = title)
                if (outcome is Outcome.Failure) {
                    transientError.value = outcome.error.toMessageRes()
                }
            }
        }

        /** Deletes a user playlist by ID. */
        fun onDeletePlaylist(playlistId: Long) {
            transientError.value = null
            viewModelScope.launch {
                val outcome = playlistRepository.deletePlaylist(playlistId)
                if (outcome is Outcome.Failure) {
                    transientError.value = outcome.error.toMessageRes()
                }
            }
        }

        /** Appends [trackId] to [playlistId] and emits a confirmation toast event. */
        fun onAddTrackToPlaylist(
            playlistId: Long,
            playlistTitle: String,
            trackId: Long,
        ) {
            transientError.value = null
            viewModelScope.launch {
                when (val outcome = playlistRepository.addTracks(playlistId = playlistId, trackIds = listOf(trackId))) {
                    is Outcome.Success ->
                        _playlistMessageEvents.trySend(
                            PlaylistToastMessage(
                                messageRes = R.string.playlists_added_toast,
                                playlistTitle = playlistTitle,
                            ),
                        )
                    is Outcome.Failure -> transientError.value = outcome.error.toMessageRes()
                }
            }
        }

        private fun resolveBanner(
            scanState: ScanState,
            @StringRes actionErrorRes: Int?,
        ): ScanBannerState =
            when (scanState) {
                is ScanState.Scanning -> ScanBannerState.Scanning(discoveredCount = scanState.total)
                is ScanState.Failed -> ScanBannerState.Error(scanState.error.toMessageRes())
                ScanState.Idle ->
                    if (actionErrorRes != null) {
                        ScanBannerState.Error(actionErrorRes)
                    } else {
                        ScanBannerState.Hidden
                    }
            }

        @StringRes
        private fun AppError.toMessageRes(): Int =
            when (this) {
                AppError.PermissionDenied -> R.string.error_permission_revoked
                AppError.ScanFailed -> R.string.error_scan_failed
                AppError.StorageFailed -> R.string.error_storage_failed
                AppError.InvalidInput -> R.string.error_invalid_input
                AppError.NetworkFailed -> R.string.error_network_failed
            }

        private data class UiControlsSnapshot(
            val minDurationSeconds: Int,
            val selectedTab: LibraryTab,
            val searchQuery: String,
            val isSearchExpanded: Boolean,
            val actionErrorRes: Int?,
        )
    }
