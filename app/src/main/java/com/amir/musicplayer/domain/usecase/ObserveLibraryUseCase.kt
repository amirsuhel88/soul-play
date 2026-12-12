package com.amir.musicplayer.domain.usecase

import com.amir.musicplayer.domain.model.Album
import com.amir.musicplayer.domain.model.Artist
import com.amir.musicplayer.domain.model.ScanState
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Exposes reactive streams for tracks, albums, artists, and scan progress from the repository.
 */
class ObserveLibraryUseCase
    @Inject
    constructor(
        private val libraryRepository: LibraryRepository,
    ) {
        /** Snapshot of the observable library flows backed by Room and the MediaStore scanner. */
        data class LibraryStreams(
            val tracks: Flow<List<Track>>,
            val albums: Flow<List<Album>>,
            val artists: Flow<List<Artist>>,
            val scanState: StateFlow<ScanState>,
        )

        operator fun invoke(): LibraryStreams =
            LibraryStreams(
                tracks = libraryRepository.observeTracks(),
                albums = libraryRepository.observeAlbums(),
                artists = libraryRepository.observeArtists(),
                scanState = libraryRepository.scanState,
            )
    }
