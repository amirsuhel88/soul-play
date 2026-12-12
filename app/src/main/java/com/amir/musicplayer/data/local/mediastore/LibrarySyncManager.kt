package com.amir.musicplayer.data.local.mediastore

import com.amir.musicplayer.di.ApplicationScope
import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.repository.LibrarySyncController
import com.amir.musicplayer.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates the app-scoped MediaStore ContentObserver so library sync runs reactively once
 * audio permission has been granted.
 */
@Singleton
class LibrarySyncManager
    @Inject
    constructor(
        private val observer: MediaStoreObserver,
        private val scanner: MediaStoreScanner,
        private val settingsRepository: SettingsRepository,
        @param:ApplicationScope private val appScope: CoroutineScope,
    ) : LibrarySyncController {
        private val started = AtomicBoolean(false)
        private var observerJob: Job? = null

        /**
         * Starts observing MediaStore changes if not already active. Safe to call repeatedly.
         */
        override fun startIfNeeded() {
            if (!started.compareAndSet(false, true)) return
            observerJob =
                appScope.launch {
                    observer.observeChanges().collect {
                        val minDurationMs = settingsRepository.observeMinDurationMs().first()
                        val outcome = scanner.scan(minDurationMs)
                        if (outcome is Outcome.Failure && outcome.error == AppError.PermissionDenied) {
                            stop()
                        }
                    }
                }
        }

        /** Stops the active MediaStore observer so a future permission grant can restart it cleanly. */
        override fun stop() {
            observerJob?.cancel()
            observerJob = null
            started.set(false)
        }
    }
