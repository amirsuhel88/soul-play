package com.amir.musicplayer.ui.library

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amir.musicplayer.R
import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.ScanState
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.LibrarySyncController
import com.amir.musicplayer.domain.repository.SettingsRepository
import com.amir.musicplayer.domain.usecase.ObserveLibraryUseCase
import com.amir.musicplayer.domain.usecase.RescanLibraryUseCase
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.playback.PlaybackError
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

/**
 * ViewModel exposing Room-backed tracks, albums, artists, and MediaStore scan controls.
 */
@HiltViewModel
class LibraryViewModel
    @Inject
    constructor(
        observeLibrary: ObserveLibraryUseCase,
        private val rescanLibrary: RescanLibraryUseCase,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val settingsRepository: SettingsRepository,
        private val syncController: LibrarySyncController,
        private val playerController: PlayerController,
    ) : ViewModel() {
        private val selectedTab = MutableStateFlow(LibraryTab.SONGS)
        private val transientError = MutableStateFlow<Int?>(null)
        private val _permissionRevokedEvents = Channel<Unit>(Channel.CONFLATED)

        /** One-off notifications emitted when a MediaStore operation fails due to revoked permission. */
        val permissionRevokedEvents = _permissionRevokedEvents.receiveAsFlow()

        /** Current playback state exposed by [PlayerController]. */
        val playbackState: StateFlow<PlaybackState> = playerController.state

        /** High-frequency playback position stream collected only by the seek bar. */
        val positionState: StateFlow<PositionState> = playerController.position

        /** Currently playing track exposed by [PlayerController]. */
        val currentTrack: StateFlow<Track?> = playerController.currentTrack

        /** One-off localized error message resource IDs surfaced as snackbars. */
        val playbackErrorEvents: Flow<Int> =
            playerController.errors.map { error ->
                when (error) {
                    is PlaybackError.TrackUnplayable -> R.string.playback_error_skipped_unplayable
                    PlaybackError.Generic -> R.string.playback_error_generic
                }
            }

        private val libraryStreams = observeLibrary()
        private var currentDomainTracks: List<Track> = emptyList()

        init {
            libraryStreams.scanState
                .onEach { state ->
                    if (state is ScanState.Failed && state.error == AppError.PermissionDenied) {
                        _permissionRevokedEvents.trySend(Unit)
                    }
                }.launchIn(viewModelScope)
        }

        /** Reactive UI state backed by Room flows and MediaStore scan state. */
        val uiState: StateFlow<LibraryUiState> =
            combine(
                combine(
                    libraryStreams.tracks,
                    libraryStreams.albums,
                    libraryStreams.artists,
                ) { tracks, albums, artists ->
                    currentDomainTracks = tracks
                    Triple(
                        tracks.map { it.toUiModel() },
                        albums.map { it.toUiModel() },
                        artists.map { it.toUiModel() },
                    )
                },
                libraryStreams.scanState,
                settingsRepository.observeMinDurationMs(),
                selectedTab,
                transientError,
            ) { (tracks, albums, artists), scanState, minDurationMs, tab, actionErrorRes ->
                val banner = resolveBanner(scanState = scanState, actionErrorRes = actionErrorRes)
                LibraryUiState.Ready(
                    tracks = tracks,
                    albums = albums,
                    artists = artists,
                    selectedTab = tab,
                    minDurationSeconds = (minDurationMs / MILLIS_PER_SECOND).toInt(),
                    scanBanner = banner,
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

        /** Switches the visible tab in the temporary Phase 1 library screen. */
        fun selectTab(tab: LibraryTab) {
            selectedTab.value = tab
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
            val tracks = currentDomainTracks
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
            }
    }
