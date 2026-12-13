package com.amir.musicplayer.ui.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.amir.musicplayer.domain.usecase.ToggleFavoriteUseCase
import com.amir.musicplayer.playback.PlayerController
import com.amir.musicplayer.ui.library.TrackUiModel
import com.amir.musicplayer.ui.library.toUiModel
import com.amir.musicplayer.ui.navigation.ArtistRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STATE_TIMEOUT_MS = 5_000L

/** UI state for the artist detail screen. */
sealed interface ArtistDetailUiState {
    /** Loading artist tracks from Room. */
    data object Loading : ArtistDetailUiState

    /** Loaded artist metadata and track list. */
    @Immutable
    data class Content(
        val artistId: Long,
        val artistName: String,
        val albumCount: Int,
        val tracks: List<TrackUiModel>,
        val activeTrackId: Long?,
    ) : ArtistDetailUiState
}

/**
 * Loads tracks for an artist route and delegates playback and favorite toggles.
 */
@HiltViewModel
class ArtistDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        libraryRepository: LibraryRepository,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val playerController: PlayerController,
    ) : ViewModel() {
        private val route = savedStateHandle.toRoute<ArtistRoute>()
        private var currentTracks: List<Track> = emptyList()

        val uiState: StateFlow<ArtistDetailUiState> =
            combine(
                libraryRepository.observeTracksByArtist(route.artistId),
                playerController.currentTrack.map { it?.id },
            ) { tracks, activeTrackId ->
                currentTracks = tracks
                ArtistDetailUiState.Content(
                    artistId = route.artistId,
                    artistName = tracks.firstOrNull()?.artistName.orEmpty(),
                    albumCount = tracks.map { it.albumId }.distinct().size,
                    tracks = tracks.map { it.toUiModel() },
                    activeTrackId = activeTrackId,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STATE_TIMEOUT_MS),
                initialValue = ArtistDetailUiState.Loading,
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
