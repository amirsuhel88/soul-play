package com.amir.musicplayer.ui.playlist

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.amir.musicplayer.R
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.amir.musicplayer.domain.repository.PlaylistRepository
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.playback.PlayerController
import com.amir.musicplayer.ui.library.PlaylistToastMessage
import com.amir.musicplayer.ui.library.PlaylistUiModel
import com.amir.musicplayer.ui.library.TrackUiModel
import com.amir.musicplayer.ui.library.toUiModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STATE_TIMEOUT_MS = 5_000L

/** UI state for the built-in Favorites smart playlist screen. */
sealed interface FavoritesDetailUiState {
    /** Loading favorited tracks from Room. */
    data object Loading : FavoritesDetailUiState

    /** Loaded list of favorited tracks and available playlists for adding. */
    @Immutable
    data class Content(
        val tracks: List<TrackUiModel>,
        val playlists: List<PlaylistUiModel>,
        val activeTrackId: Long?,
    ) : FavoritesDetailUiState
}

/**
 * Loads Room-backed favorited tracks and supports playback and adding tracks to playlists.
 */
@HiltViewModel
class FavoritesDetailViewModel
    @Inject
    constructor(
        libraryRepository: LibraryRepository,
        private val playlistRepository: PlaylistRepository,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val playerController: PlayerController,
    ) : ViewModel() {
        private var currentTracks: List<Track> = emptyList()
        private val _toastEvents = Channel<PlaylistToastMessage>(Channel.BUFFERED)
        val toastEvents: Flow<PlaylistToastMessage> = _toastEvents.receiveAsFlow()

        val uiState: StateFlow<FavoritesDetailUiState> =
            combine(
                libraryRepository.observeFavoriteTracks(),
                playlistRepository.observePlaylists(),
                playerController.currentTrack.map { it?.id },
            ) { tracks, playlists, activeTrackId ->
                currentTracks = tracks
                FavoritesDetailUiState.Content(
                    tracks = tracks.map { it.toUiModel() },
                    playlists = playlists.map { it.toUiModel() },
                    activeTrackId = activeTrackId,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_TIMEOUT_MS),
                initialValue = FavoritesDetailUiState.Loading,
            )

        fun playAll() {
            if (currentTracks.isEmpty()) return
            playerController.setShuffleEnabled(false)
            playerController.play(tracks = currentTracks, startIndex = 0)
        }

        fun shufflePlay() {
            if (currentTracks.isEmpty()) return
            playerController.setShuffleEnabled(true)
            playerController.play(tracks = currentTracks, startIndex = 0)
        }

        fun onTrackSelected(index: Int) {
            if (index !in currentTracks.indices) return
            playerController.play(tracks = currentTracks, startIndex = index)
        }

        fun onToggleFavorite(trackId: Long) {
            viewModelScope.launch {
                toggleFavorite(trackId)
            }
        }

        fun onAddTrackToPlaylist(
            playlistId: Long,
            playlistTitle: String,
            trackId: Long,
        ) {
            viewModelScope.launch {
                val outcome = playlistRepository.addTracks(playlistId = playlistId, trackIds = listOf(trackId))
                if (outcome is Outcome.Success) {
                    _toastEvents.trySend(
                        PlaylistToastMessage(
                            messageRes = R.string.playlists_added_toast,
                            playlistTitle = playlistTitle,
                        ),
                    )
                }
            }
        }

        fun onCreatePlaylistWithTrack(
            title: String,
            trackId: Long,
        ) {
            viewModelScope.launch {
                val outcome = playlistRepository.createPlaylist(title = title, initialTrackIds = listOf(trackId))
                if (outcome is Outcome.Success) {
                    _toastEvents.trySend(
                        PlaylistToastMessage(
                            messageRes = R.string.playlists_added_toast,
                            playlistTitle = title.trim(),
                        ),
                    )
                }
            }
        }

        fun onPlayNext(trackId: Long) {
            val track = currentTracks.firstOrNull { it.id == trackId } ?: return
            playerController.playNext(track)
            _toastEvents.trySend(
                PlaylistToastMessage(
                    messageRes = R.string.track_action_playing_next_toast,
                    playlistTitle = track.title,
                ),
            )
        }

        fun onAddToQueue(trackId: Long) {
            val track = currentTracks.firstOrNull { it.id == trackId } ?: return
            playerController.addToQueue(track)
            _toastEvents.trySend(
                PlaylistToastMessage(
                    messageRes = R.string.track_action_added_to_queue_toast,
                    playlistTitle = track.title,
                ),
            )
        }
    }
