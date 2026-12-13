package com.amir.musicplayer.playback

import android.content.Context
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
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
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
        @param:ApplicationContext private val context: Context,
        private val libraryRepository: LibraryRepository,
        private val playbackResumptionStore: PlaybackResumptionStore,
        @param:MainApplicationScope private val scope: CoroutineScope,
    ) : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val trusted = isTrustedController(context.packageName, controller)
            if (!trusted) {
                Timber.w("Rejecting untrusted MediaSession controller: %s", controller.packageName)
                return MediaSession.ConnectionResult.reject()
            }
            Timber.d("MediaSession client connected: %s", controller.packageName)
            val availableSessionCommands =
                MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(PlaybackSessionCommands.TOGGLE_FAVORITE_COMMAND)
                    .build()
            return MediaSession.ConnectionResult
                .AcceptedResultBuilder(session)
                .setAvailableSessionCommands(availableSessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (!isTrustedController(context.packageName, controller)) {
                Timber.w(
                    "Rejecting custom command %s from untrusted %s",
                    customCommand.customAction,
                    controller.packageName,
                )
                return Futures.immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))
            }
            return when (customCommand.customAction) {
                PlaybackSessionCommands.ACTION_TOGGLE_FAVORITE ->
                    scope.future {
                        val trackId =
                            session.player.currentMediaItem
                                ?.mediaId
                                ?.toLongOrNull()
                        if (trackId == null) {
                            SessionResult(SessionError.ERROR_INVALID_STATE)
                        } else {
                            when (val outcome = libraryRepository.toggleFavorite(trackId)) {
                                is Outcome.Success -> {
                                    setCustomActions(session = session, isFavorite = outcome.value)
                                    SessionResult(SessionResult.RESULT_SUCCESS)
                                }
                                is Outcome.Failure -> SessionResult(SessionError.ERROR_IO)
                            }
                        }
                    }
                else -> {
                    Timber.w(
                        "Ignoring unknown custom command %s from %s",
                        customCommand.customAction,
                        controller.packageName,
                    )
                    Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
                }
            }
        }

        /** Updates custom media button preferences exposed to notifications and external controllers. */
        fun setCustomActions(
            session: MediaSession,
            isFavorite: Boolean,
        ) {
            session.setMediaButtonPreferences(
                listOf(PlaybackSessionCommands.buildFavoriteButton(context, isFavorite)),
            )
        }

        internal fun isTrustedController(
            sessionPackageName: String,
            controller: MediaSession.ControllerInfo,
        ): Boolean = controller.packageName == sessionPackageName || controller.isTrusted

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

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            scope.future {
                if (!isTrustedController(context.packageName, controller)) {
                    throw SecurityException("Untrusted controller cannot resume playback")
                }
                val saved =
                    playbackResumptionStore.read()
                        ?: throw UnsupportedOperationException("No saved queue to resume")
                val tracksById = libraryRepository.getTracksByIds(saved.trackIds)
                val resolved = ArrayList<MediaItem>(saved.trackIds.size)
                var adjustedStartIndex = 0
                saved.trackIds.forEachIndexed { index, trackId ->
                    val track = tracksById[trackId]
                    if (track != null) {
                        if (index < saved.startIndex) {
                            adjustedStartIndex += 1
                        }
                        resolved += track.toMediaItem()
                    }
                }
                if (resolved.isEmpty()) {
                    throw UnsupportedOperationException("Saved tracks are no longer available")
                }
                val safeStartIndex = adjustedStartIndex.coerceIn(0, resolved.lastIndex)
                MediaSession.MediaItemsWithStartPosition(
                    resolved,
                    safeStartIndex,
                    saved.startPositionMs.coerceAtLeast(0L),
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
