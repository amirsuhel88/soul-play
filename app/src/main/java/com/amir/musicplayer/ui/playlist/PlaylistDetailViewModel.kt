package com.amir.musicplayer.ui.playlist

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.PlaylistRepository
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.playback.PlayerController
import com.amir.musicplayer.ui.library.TrackUiModel
import com.amir.musicplayer.ui.library.toUiModel
import com.amir.musicplayer.ui.navigation.PlaylistRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STATE_TIMEOUT_MS = 5_000L

/** UI state for a user playlist detail screen. */
sealed interface PlaylistDetailUiState {
    /** Loading playlist metadata and tracks from Room. */
    data object Loading : PlaylistDetailUiState

    /** Playlist was deleted or does not exist. */
    data object Missing : PlaylistDetailUiState

    /** Loaded playlist metadata and ordered track list. */
    @Immutable
    data class Content(
        val playlistId: Long,
        val title: String,
        val albumArt: AlbumArt?,
        val tracks: List<TrackUiModel>,
        val activeTrackId: Long?,
    ) : PlaylistDetailUiState
}

/**
 * Loads ordered tracks for a user playlist and coordinates playback, reordering, and editing.
 */
@HiltViewModel
class PlaylistDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val playlistRepository: PlaylistRepository,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val playerController: PlayerController,
    ) : ViewModel() {
        private val route = savedStateHandle.toRoute<PlaylistRoute>()
        private var currentTracks: List<Track> = emptyList()

        val uiState: StateFlow<PlaylistDetailUiState> =
            combine(
                playlistRepository.observePlaylist(route.playlistId),
                playlistRepository.observePlaylistTracks(route.playlistId),
                playerController.currentTrack.map { it?.id },
            ) { playlist, tracks, activeTrackId ->
                if (playlist == null) {
                    currentTracks = emptyList()
                    PlaylistDetailUiState.Missing
                } else {
                    currentTracks = tracks
                    PlaylistDetailUiState.Content(
                        playlistId = playlist.id,
                        title = playlist.title,
                        albumArt =
                            playlist.firstTrackAlbumId?.let { albumId ->
                                AlbumArt(
                                    albumId = albumId,
                                    trackUri = playlist.firstTrackUri ?: playlist.artworkUri,
                                    albumTitle = playlist.title,
                                )
                            },
                        tracks = tracks.map { it.toUiModel() },
                        activeTrackId = activeTrackId,
                    )
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_TIMEOUT_MS),
                initialValue = PlaylistDetailUiState.Loading,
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

        fun moveTrackUp(index: Int) {
            if (index <= 0 || index >= currentTracks.size) return
            swapPositions(fromIndex = index, toIndex = index - 1)
        }

        fun moveTrackDown(index: Int) {
            if (index < 0 || index >= currentTracks.lastIndex) return
            swapPositions(fromIndex = index, toIndex = index + 1)
        }

        fun removeTrack(trackId: Long) {
            viewModelScope.launch {
                playlistRepository.removeTrack(playlistId = route.playlistId, trackId = trackId)
            }
        }

        fun renamePlaylist(title: String) {
            viewModelScope.launch {
                playlistRepository.renamePlaylist(playlistId = route.playlistId, title = title)
            }
        }

        fun deletePlaylist(onDeleted: () -> Unit) {
            viewModelScope.launch {
                val outcome = playlistRepository.deletePlaylist(route.playlistId)
                if (outcome is Outcome.Success) {
                    onDeleted()
                }
            }
        }

        private fun swapPositions(
            fromIndex: Int,
            toIndex: Int,
        ) {
            val reorderedIds =
                currentTracks.map { it.id }.toMutableList().apply {
                    val moved = removeAt(fromIndex)
                    add(toIndex, moved)
                }
            viewModelScope.launch {
                playlistRepository.reorderTracks(
                    playlistId = route.playlistId,
                    orderedTrackIds = reorderedIds,
                )
            }
        }
    }
