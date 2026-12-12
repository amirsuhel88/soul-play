package com.amir.musicplayer.domain.usecase

import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.repository.LibraryRepository
import javax.inject.Inject

/**
 * Triggers a manual or lifecycle-driven incremental scan of device audio into Room.
 */
class RescanLibraryUseCase
    @Inject
    constructor(
        private val libraryRepository: LibraryRepository,
    ) {
        suspend operator fun invoke(): Outcome<Unit> = libraryRepository.rescan()
    }
