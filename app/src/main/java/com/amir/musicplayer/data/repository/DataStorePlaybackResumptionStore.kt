package com.amir.musicplayer.data.repository

import androidx.datastore.core.DataStore
import com.amir.musicplayer.data.local.prefs.SettingsDataStore
import com.amir.musicplayer.data.local.proto.PlaybackResumptionProto
import com.amir.musicplayer.data.local.proto.ProtoRepeatMode
import com.amir.musicplayer.di.IoDispatcher
import com.amir.musicplayer.playback.PlaybackResumptionStore
import com.amir.musicplayer.playback.RepeatMode
import com.amir.musicplayer.playback.SavedPlaybackQueue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Jetpack Proto DataStore implementation of [PlaybackResumptionStore] with one-shot migration
 * from legacy Preferences DataStore resumption keys.
 */
@Singleton
class DataStorePlaybackResumptionStore
    @Inject
    constructor(
        private val protoDataStore: DataStore<PlaybackResumptionProto>,
        private val settingsDataStore: SettingsDataStore,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : PlaybackResumptionStore {
        override suspend fun read(): SavedPlaybackQueue? =
            withContext(ioDispatcher) {
                val proto =
                    protoDataStore.data
                        .catch { exception ->
                            if (exception is IOException) {
                                Timber.w(exception, "Failed to read playback resumption proto; using default")
                                emit(PlaybackResumptionProto.getDefaultInstance())
                            } else {
                                throw exception
                            }
                        }.first()

                proto.toDomainOrNull() ?: migrateLegacyPreferencesIfPresent()
            }

        override suspend fun save(queue: SavedPlaybackQueue) {
            withContext(ioDispatcher) {
                if (queue.trackIds.isEmpty()) {
                    clear()
                } else {
                    val safeIndex = queue.startIndex.coerceIn(0, queue.trackIds.lastIndex)
                    val safeCurrentId = queue.currentTrackId ?: queue.trackIds[safeIndex]
                    val safeOriginal = queue.originalTrackIds.ifEmpty { queue.trackIds }
                    protoDataStore.updateData {
                        PlaybackResumptionProto
                            .newBuilder()
                            .addAllActiveQueueTrackIds(queue.trackIds)
                            .addAllOriginalQueueTrackIds(safeOriginal)
                            .setCurrentTrackId(safeCurrentId)
                            .setStartIndex(safeIndex)
                            .setPositionMs(queue.startPositionMs.coerceAtLeast(0L))
                            .setRepeatMode(queue.repeatMode.toProto())
                            .setShuffleEnabled(queue.shuffleEnabled)
                            .build()
                    }
                }
            }
        }

        override suspend fun clear() {
            withContext(ioDispatcher) {
                protoDataStore.updateData { PlaybackResumptionProto.getDefaultInstance() }
                settingsDataStore.clearPlaybackQueue()
            }
        }

        private suspend fun migrateLegacyPreferencesIfPresent(): SavedPlaybackQueue? {
            val legacy = settingsDataStore.readPlaybackQueue() ?: return null
            save(legacy)
            settingsDataStore.clearPlaybackQueue()
            return legacy
        }

        private fun PlaybackResumptionProto.toDomainOrNull(): SavedPlaybackQueue? {
            val activeIds = activeQueueTrackIdsList
            return if (activeIds.isEmpty()) {
                null
            } else {
                val currentId = currentTrackId.takeIf { it > 0L }
                val matchedIndex = currentId?.let { id -> activeIds.indexOf(id).takeIf { it >= 0 } }
                val safeIndex = matchedIndex ?: startIndex.coerceIn(0, activeIds.lastIndex)
                val originalIds = originalQueueTrackIdsList.ifEmpty { activeIds }
                SavedPlaybackQueue(
                    trackIds = activeIds.toList(),
                    startIndex = safeIndex,
                    startPositionMs = positionMs.coerceAtLeast(0L),
                    currentTrackId = currentId ?: activeIds[safeIndex],
                    originalTrackIds = originalIds.toList(),
                    repeatMode = repeatMode.toDomain(),
                    shuffleEnabled = shuffleEnabled,
                )
            }
        }

        private fun RepeatMode.toProto(): ProtoRepeatMode =
            when (this) {
                RepeatMode.Off -> ProtoRepeatMode.PROTO_REPEAT_MODE_OFF
                RepeatMode.One -> ProtoRepeatMode.PROTO_REPEAT_MODE_ONE
                RepeatMode.All -> ProtoRepeatMode.PROTO_REPEAT_MODE_ALL
            }

        private fun ProtoRepeatMode.toDomain(): RepeatMode =
            when (this) {
                ProtoRepeatMode.PROTO_REPEAT_MODE_ONE -> RepeatMode.One
                ProtoRepeatMode.PROTO_REPEAT_MODE_ALL -> RepeatMode.All
                ProtoRepeatMode.PROTO_REPEAT_MODE_OFF,
                ProtoRepeatMode.UNRECOGNIZED,
                -> RepeatMode.Off
            }
    }
