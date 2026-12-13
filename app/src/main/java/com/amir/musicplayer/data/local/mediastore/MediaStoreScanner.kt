package com.amir.musicplayer.data.local.mediastore

import androidx.room.withTransaction
import com.amir.musicplayer.data.local.db.AppDatabase
import com.amir.musicplayer.di.IoDispatcher
import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.ScanState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

/**
 * Incrementally synchronizes tracks from [audioTrackSource] into Room inside a single transaction.
 */
@Singleton
class MediaStoreScanner
    @Inject
    constructor(
        private val audioTrackSource: AudioTrackSource,
        private val database: AppDatabase,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) {
        private val scanMutex = Mutex()
        private val _state = MutableStateFlow<ScanState>(ScanState.Idle)
        private var lastScanId = 0L

        /** Current synchronization lifecycle state. */
        val state: StateFlow<ScanState> = _state.asStateFlow()

        /**
         * Executes a single serialized incremental sync for tracks >= [minDurationMs].
         */
        suspend fun scan(minDurationMs: Long): Outcome<Unit> =
            scanMutex.withLock {
                withContext(ioDispatcher) {
                    try {
                        val scanId = nextScanId()
                        _state.value = ScanState.Scanning(done = 0, total = 0)

                        val rows = audioTrackSource.queryTracks(minDurationMs)
                        _state.value = ScanState.Scanning(done = 0, total = rows.size)

                        database.withTransaction {
                            val trackDao = database.trackDao()
                            val knownById =
                                trackDao
                                    .idsWithModified()
                                    .associateBy { it.id }

                            val (toUpsert, unchanged) =
                                rows.partition { row ->
                                    val known = knownById[row.id]
                                    known == null ||
                                        known.dateModifiedSec != row.dateModifiedSec ||
                                        known.folderName.isEmpty()
                                }

                            if (toUpsert.isNotEmpty()) {
                                trackDao.upsertAll(toUpsert.map { it.copy(lastSeenScanId = scanId) })
                            }
                            trackDao.touchSeen(ids = unchanged.map { it.id }, scanId = scanId)
                            trackDao.deleteNotSeen(scanId)
                            database.libraryDao().rebuildAlbumsAndArtists()
                        }

                        _state.value = ScanState.Idle
                        Outcome.Success(Unit)
                    } catch (cancelled: CancellationException) {
                        _state.value = ScanState.Idle
                        throw cancelled
                    } catch (securityException: SecurityException) {
                        Timber.w(securityException, "Audio permission revoked during MediaStore scan")
                        _state.value = ScanState.Failed(AppError.PermissionDenied)
                        Outcome.Failure(AppError.PermissionDenied)
                    } catch (
                        @Suppress("TooGenericExceptionCaught") error: Exception,
                    ) {
                        Timber.e(error, "MediaStore sync failed")
                        _state.value = ScanState.Failed(AppError.ScanFailed)
                        Outcome.Failure(AppError.ScanFailed)
                    }
                }
            }

        private fun nextScanId(): Long {
            val next = max(System.currentTimeMillis(), lastScanId + 1L)
            lastScanId = next
            return next
        }
    }
