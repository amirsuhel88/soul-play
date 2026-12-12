package com.amir.musicplayer.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.amir.musicplayer.di.MainApplicationScope
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.guava.future
import timber.log.Timber
import javax.inject.Inject

/**
 * Service-side [MediaSession.Callback] resolving client `mediaId` requests against Room.
 *
 * Clients never pass authoritative file URIs across the session boundary; every item is resolved
 * from [LibraryRepository] so deleted items are dropped and external callers cannot probe arbitrary URIs.
 */
@OptIn(UnstableApi::class)
class PlaybackSessionCallback
    @Inject
    constructor(
        private val libraryRepository: LibraryRepository,
        @param:MainApplicationScope private val scope: CoroutineScope,
    ) : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            Timber.d("MediaSession client connected: %s", controller.packageName)
            return MediaSession.ConnectionResult
                .AcceptedResultBuilder(session)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            Timber.w("Ignoring unknown custom command %s from %s", customCommand.customAction, controller.packageName)
            return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> =
            scope.future {
                resolveMediaItems(mediaItems)
            }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            scope.future {
                resolveMediaItemsWithStartPosition(
                    mediaItems = mediaItems,
                    startIndex = startIndex,
                    startPositionMs = startPositionMs,
                )
            }

        private suspend fun resolveMediaItems(mediaItems: List<MediaItem>): List<MediaItem> {
            val ids = mediaItems.mapNotNull { it.mediaId.toLongOrNull() }
            if (ids.isEmpty()) return emptyList()
            val tracksById = libraryRepository.getTracksByIds(ids)
            return mediaItems.mapNotNull { item ->
                val id = item.mediaId.toLongOrNull() ?: return@mapNotNull null
                tracksById[id]?.toMediaItem()
            }
        }

        private suspend fun resolveMediaItemsWithStartPosition(
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): MediaSession.MediaItemsWithStartPosition {
            val ids = mediaItems.mapNotNull { it.mediaId.toLongOrNull() }
            if (ids.isEmpty()) {
                return MediaSession.MediaItemsWithStartPosition(
                    emptyList(),
                    C.INDEX_UNSET,
                    C.TIME_UNSET,
                )
            }

            val tracksById = libraryRepository.getTracksByIds(ids)
            val resolved = ArrayList<MediaItem>(mediaItems.size)
            var adjustedStartIndex = 0
            mediaItems.forEachIndexed { index, item ->
                val id = item.mediaId.toLongOrNull()
                val track = if (id != null) tracksById[id] else null
                if (track != null) {
                    if (index < startIndex) {
                        adjustedStartIndex += 1
                    }
                    resolved += track.toMediaItem()
                }
            }

            val safeStartIndex =
                when {
                    resolved.isEmpty() -> C.INDEX_UNSET
                    startIndex == C.INDEX_UNSET -> 0
                    else -> adjustedStartIndex.coerceIn(0, resolved.lastIndex)
                }
            val safeStartPositionMs =
                if (resolved.isEmpty()) C.TIME_UNSET else startPositionMs.coerceAtLeast(0L)

            return MediaSession.MediaItemsWithStartPosition(
                resolved,
                safeStartIndex,
                safeStartPositionMs,
            )
        }
    }
