package com.amir.musicplayer.domain.usecase

import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.repository.LibraryRepository
import javax.inject.Inject

/**
 * Toggles the persistent favorite state for a track.
 */
class ToggleFavoriteUseCase
    @Inject
    constructor(
        private val libraryRepository: LibraryRepository,
    ) {
        suspend operator fun invoke(trackId: Long): Outcome<Boolean> = libraryRepository.toggleFavorite(trackId)
    }
