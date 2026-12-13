package com.amir.musicplayer.data.repository

import android.database.sqlite.SQLiteException
import com.amir.musicplayer.data.local.db.dao.LyricsDao
import com.amir.musicplayer.data.local.db.entity.TrackLyricsEntity
import com.amir.musicplayer.data.lyrics.EmbeddedLyricsExtractor
import com.amir.musicplayer.data.lyrics.LrcParser
import com.amir.musicplayer.data.lyrics.LrclibLyricsClient
import com.amir.musicplayer.data.lyrics.SidecarLyricsReader
import com.amir.musicplayer.di.IoDispatcher
import com.amir.musicplayer.domain.model.AppError
import com.amir.musicplayer.domain.model.LyricsSource
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.model.Track
import com.amir.musicplayer.domain.model.TrackLyrics
import com.amir.musicplayer.domain.repository.LyricsPreferencesRepository
import com.amir.musicplayer.domain.repository.LyricsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [LyricsRepository] combining Room-cached imports, embedded ID3/FLAC/MP4 tags, adjacent `.lrc`
 * sidecar files, and optional on-demand LRCLIB lookup.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class LocalLyricsRepository
    @Inject
    constructor(
        private val lyricsDao: LyricsDao,
        private val lrcParser: LrcParser,
        private val embeddedLyricsExtractor: EmbeddedLyricsExtractor,
        private val sidecarLyricsReader: SidecarLyricsReader,
        private val lrclibLyricsClient: LrclibLyricsClient,
        private val lyricsPreferencesRepository: LyricsPreferencesRepository,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : LyricsRepository {
        override fun observeTrackLyrics(track: Track): Flow<TrackLyrics> =
            combine(
                lyricsDao.observeByTrackId(track.id),
                lyricsPreferencesRepository.observeOnlineLyricsEnabled(),
            ) { cachedEntity, onlineEnabled ->
                cachedEntity to onlineEnabled
            }.distinctUntilChanged()
                .mapLatest { (cachedEntity, onlineEnabled) ->
                    resolveLyrics(
                        track = track,
                        cachedEntity = cachedEntity,
                        onlineEnabled = onlineEnabled,
                    )
                }

        override suspend fun importLrcLyrics(
            trackId: Long,
            rawLrc: String,
        ): Outcome<TrackLyrics> =
            try {
                val parsed =
                    if (rawLrc.isBlank()) {
                        TrackLyrics.Unavailable
                    } else {
                        lrcParser.parse(
                            rawText = rawLrc,
                            syncedSource = LyricsSource.IMPORTED_LRC,
                            fallbackSource = LyricsSource.IMPORTED_LRC,
                        )
                    }
                if (parsed is TrackLyrics.Unavailable) {
                    Outcome.Failure(AppError.InvalidInput)
                } else {
                    withContext(ioDispatcher) {
                        lyricsDao.upsert(
                            TrackLyricsEntity(
                                trackId = trackId,
                                rawLyrics = rawLrc,
                                source = LyricsSource.IMPORTED_LRC.name,
                                isSynced = parsed is TrackLyrics.Synchronized,
                                updatedAtEpochMs = System.currentTimeMillis(),
                            ),
                        )
                    }
                    Outcome.Success(parsed)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: SQLiteException) {
                Timber.e(error, "Failed to persist imported LRC lyrics")
                Outcome.Failure(AppError.StorageFailed)
            } catch (error: IOException) {
                Timber.e(error, "I/O error while importing LRC lyrics")
                Outcome.Failure(AppError.StorageFailed)
            }

        override suspend fun fetchOnlineLyrics(
            track: Track,
            forceRefresh: Boolean,
        ): Outcome<TrackLyrics> {
            val cached =
                if (!forceRefresh) {
                    withContext(ioDispatcher) { lyricsDao.getByTrackId(track.id) }
                } else {
                    null
                }
            return if (cached != null) {
                Outcome.Success(parseCachedEntity(cached))
            } else {
                fetchAndCacheRemote(track)
            }
        }

        private suspend fun fetchAndCacheRemote(track: Track): Outcome<TrackLyrics> =
            when (val remoteOutcome = lrclibLyricsClient.fetchLyrics(track)) {
                is Outcome.Failure -> remoteOutcome
                is Outcome.Success -> {
                    val payload = remoteOutcome.value
                    val parsed =
                        if (payload == null) {
                            TrackLyrics.Unavailable
                        } else {
                            lrcParser.parse(
                                rawText = payload.rawText,
                                syncedSource = LyricsSource.REMOTE_LRCLIB,
                                fallbackSource = LyricsSource.REMOTE_LRCLIB,
                            )
                        }
                    if (payload != null && parsed !is TrackLyrics.Unavailable) {
                        withContext(ioDispatcher) {
                            lyricsDao.upsert(
                                TrackLyricsEntity(
                                    trackId = track.id,
                                    rawLyrics = payload.rawText,
                                    source = LyricsSource.REMOTE_LRCLIB.name,
                                    isSynced = parsed is TrackLyrics.Synchronized,
                                    updatedAtEpochMs = System.currentTimeMillis(),
                                ),
                            )
                        }
                    }
                    Outcome.Success(parsed)
                }
            }

        override suspend fun clearCachedLyrics(trackId: Long): Outcome<Unit> =
            try {
                withContext(ioDispatcher) {
                    lyricsDao.deleteByTrackId(trackId)
                }
                Outcome.Success(Unit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: SQLiteException) {
                Timber.e(error, "Failed to clear cached lyrics")
                Outcome.Failure(AppError.StorageFailed)
            }

        private suspend fun resolveLyrics(
            track: Track,
            cachedEntity: TrackLyricsEntity?,
            onlineEnabled: Boolean,
        ): TrackLyrics =
            withContext(ioDispatcher) {
                val imported =
                    cachedEntity
                        ?.takeIf { it.source == LyricsSource.IMPORTED_LRC.name }
                        ?.let(::parseCachedEntity)
                        ?.takeUnless { it is TrackLyrics.Unavailable }
                if (imported != null) return@withContext imported

                val embedded = embeddedLyricsExtractor.extractFromUri(track.uri)
                val sidecar = sidecarLyricsReader.readSidecar(track)
                val cachedRemote = cachedEntity?.let(::parseCachedEntity)

                pickBestLyrics(
                    embedded = embedded,
                    sidecar = sidecar,
                    cachedRemote = cachedRemote,
                    onlineEnabled = onlineEnabled,
                    track = track,
                )
            }

        private suspend fun pickBestLyrics(
            embedded: TrackLyrics,
            sidecar: TrackLyrics,
            cachedRemote: TrackLyrics?,
            onlineEnabled: Boolean,
            track: Track,
        ): TrackLyrics {
            val bestLocal =
                listOfNotNull(embedded, sidecar, cachedRemote)
                    .firstOrNull { it is TrackLyrics.Synchronized }
                    ?: listOfNotNull(embedded, sidecar, cachedRemote)
                        .firstOrNull { it !is TrackLyrics.Unavailable }
            return bestLocal ?: fetchWhenOnlineEnabled(onlineEnabled, track)
        }

        private suspend fun fetchWhenOnlineEnabled(
            onlineEnabled: Boolean,
            track: Track,
        ): TrackLyrics {
            val outcome = if (onlineEnabled) fetchOnlineLyrics(track, forceRefresh = false) else null
            return (outcome as? Outcome.Success)?.value ?: TrackLyrics.Unavailable
        }

        private fun parseCachedEntity(entity: TrackLyricsEntity): TrackLyrics {
            val source =
                LyricsSource.entries.firstOrNull { it.name == entity.source }
                    ?: LyricsSource.IMPORTED_LRC
            return lrcParser.parse(
                rawText = entity.rawLyrics,
                syncedSource = source,
                fallbackSource = source,
            )
        }
    }
