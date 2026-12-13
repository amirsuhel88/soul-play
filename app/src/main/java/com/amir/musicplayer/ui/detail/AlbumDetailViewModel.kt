package com.amir.musicplayer.ui.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.playback.PlayerController
import com.amir.musicplayer.ui.library.TrackUiModel
import com.amir.musicplayer.ui.library.toUiModel
import com.amir.musicplayer.ui.navigation.AlbumRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STATE_TIMEOUT_MS = 5_000L

/** UI state for the album detail screen. */
sealed interface AlbumDetailUiState {
    /** Loading album tracks from Room. */
    data object Loading : AlbumDetailUiState

    /** Loaded album metadata and ordered track list. */
    @Immutable
    data class Content(
        val albumId: Long,
        val title: String,
        val artistName: String,
        val albumArt: AlbumArt,
        val tracks: List<TrackUiModel>,
        val activeTrackId: Long?,
    ) : AlbumDetailUiState
}

/**
 * Loads tracks for an album route and delegates playback and favorite toggles.
 */
@HiltViewModel
class AlbumDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        libraryRepository: LibraryRepository,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val playerController: PlayerController,
    ) : ViewModel() {
        private val route = savedStateHandle.toRoute<AlbumRoute>()
        private var currentTracks: List<Track> = emptyList()

        val uiState: StateFlow<AlbumDetailUiState> =
            combine(
                libraryRepository.observeTracksByAlbum(route.albumId),
                playerController.currentTrack.map { it?.id },
            ) { tracks, activeTrackId ->
                currentTracks = tracks
                val first = tracks.firstOrNull()
                AlbumDetailUiState.Content(
                    albumId = route.albumId,
                    title = first?.albumTitle.orEmpty(),
                    artistName = first?.artistName.orEmpty(),
                    albumArt =
                        AlbumArt(
                            albumId = route.albumId,
                            trackUri = first?.uri.orEmpty(),
                            albumTitle = first?.albumTitle.orEmpty(),
                        ),
                    tracks = tracks.map { it.toUiModel() },
                    activeTrackId = activeTrackId,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_TIMEOUT_MS),
                initialValue = AlbumDetailUiState.Loading,
            )

        fun playAll() {
            if (currentTracks.isEmpty()) return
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

        fun onPlayNext(trackId: Long) {
            val track = currentTracks.firstOrNull { it.id == trackId } ?: return
            playerController.playNext(track)
        }

        fun onAddToQueue(trackId: Long) {
            val track = currentTracks.firstOrNull { it.id == trackId } ?: return
            playerController.addToQueue(track)
        }
    }
