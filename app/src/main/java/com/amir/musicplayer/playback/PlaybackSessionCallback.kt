package com.amir.musicplayer.playback

import android.content.Context
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.amir.musicplayer.di.MainApplicationScope
import com.amir.musicplayer.domain.model.Outcome
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.guava.future
import timber.log.Timber
import javax.inject.Inject

/**
 * Service-side [MediaLibraryService.MediaLibrarySession.Callback] handling caller validation,
 * Room-backed media resolution, playback resumption, custom commands, and Android Auto browsing.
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
        private val mediaLibraryBrowser: MediaLibraryBrowser,
        @param:MainApplicationScope private val scope: CoroutineScope,
    ) : MediaLibraryService.MediaLibrarySession.Callback {
        internal var queueMetadataListener: ((Boolean, List<Long>) -> Unit)? = null
        internal var clientQueueModifiedListener: (() -> Unit)? = null
        internal var sleepTimerCommandListener: ((SleepTimerCommand) -> Unit)? = null

        internal sealed interface SleepTimerCommand {
            data class StartCountdown(
                val durationMs: Long,
            ) : SleepTimerCommand

            data object StartEndOfTrack : SleepTimerCommand

            data object Cancel : SleepTimerCommand
        }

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
                MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                    .buildUpon()
                    .add(PlaybackSessionCommands.TOGGLE_FAVORITE_COMMAND)
                    .add(PlaybackSessionCommands.SYNC_QUEUE_METADATA_COMMAND)
                    .add(PlaybackSessionCommands.SET_SLEEP_TIMER_COMMAND)
                    .add(PlaybackSessionCommands.CANCEL_SLEEP_TIMER_COMMAND)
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
                PlaybackSessionCommands.ACTION_SYNC_QUEUE_METADATA -> {
                    val (shuffleEnabled, originalIds) =
                        PlaybackSessionCommands.parseQueueMetadataBundle(args)
                    session.setSessionExtras(
                        PlaybackSessionCommands.mergeExtras(
                            existing = session.sessionExtras,
                            updates = PlaybackSessionCommands.buildQueueMetadataBundle(shuffleEnabled, originalIds),
                        ),
                    )
                    queueMetadataListener?.invoke(shuffleEnabled, originalIds)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                PlaybackSessionCommands.ACTION_SET_SLEEP_TIMER -> {
                    Futures.immediateFuture(handleSetSleepTimerCommand(args))
                }
                PlaybackSessionCommands.ACTION_CANCEL_SLEEP_TIMER -> {
                    sleepTimerCommandListener?.invoke(SleepTimerCommand.Cancel)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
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

        private fun handleSetSleepTimerCommand(args: Bundle): SessionResult {
            val mode =
                args.getInt(
                    PlaybackSessionCommands.EXTRA_SLEEP_TIMER_MODE,
                    PlaybackSessionCommands.SLEEP_MODE_OFF,
                )
            val totalMs = args.getLong(PlaybackSessionCommands.EXTRA_SLEEP_TIMER_TOTAL_MS, 0L)
            val command =
                when {
                    mode == PlaybackSessionCommands.SLEEP_MODE_END_OF_TRACK ->
                        SleepTimerCommand.StartEndOfTrack
                    mode == PlaybackSessionCommands.SLEEP_MODE_COUNTDOWN && totalMs > 0L ->
                        SleepTimerCommand.StartCountdown(totalMs)
                    else -> SleepTimerCommand.Cancel
                }
            sleepTimerCommandListener?.invoke(command)
            return SessionResult(SessionResult.RESULT_SUCCESS)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> {
            clientQueueModifiedListener?.invoke()
            return scope.future {
                resolveMediaItems(mediaItems)
            }
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            clientQueueModifiedListener?.invoke()
            return scope.future {
                resolveMediaItemsWithStartPosition(
                    mediaItems = mediaItems,
                    startIndex = startIndex,
                    startPositionMs = startPositionMs,
                )
            }
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            clientQueueModifiedListener?.invoke()
            return scope.future {
                if (!isTrustedController(context.packageName, controller)) {
                    throw SecurityException("Untrusted controller cannot resume playback")
                }
                val saved =
                    playbackResumptionStore.read()
                        ?: throw UnsupportedOperationException("No saved queue to resume")
                applyResumptionSnapshot(mediaSession = mediaSession, saved = saved)
            }
        }

        private suspend fun applyResumptionSnapshot(
            mediaSession: MediaSession,
            saved: SavedPlaybackQueue,
        ): MediaSession.MediaItemsWithStartPosition {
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
            val currentMatchIndex =
                saved.currentTrackId?.let { id ->
                    resolved.indexOfFirst { it.mediaId.toLongOrNull() == id }.takeIf { it >= 0 }
                }
            val safeStartIndex = currentMatchIndex ?: adjustedStartIndex.coerceIn(0, resolved.lastIndex)
            val resolvedOriginalIds = saved.originalTrackIds.filter { it in tracksById }
            mediaSession.player.repeatMode = saved.repeatMode.toPlayerRepeatMode()
            mediaSession.setSessionExtras(
                PlaybackSessionCommands.buildQueueMetadataBundle(
                    shuffleEnabled = saved.shuffleEnabled,
                    originalTrackIds = resolvedOriginalIds,
                ),
            )
            queueMetadataListener?.invoke(saved.shuffleEnabled, resolvedOriginalIds)
            return MediaSession.MediaItemsWithStartPosition(
                resolved,
                safeStartIndex,
                saved.startPositionMs.coerceAtLeast(0L),
            )
        }

        override fun onGetLibraryRoot(
            session: MediaLibraryService.MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            if (!isTrustedController(context.packageName, browser)) {
                Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            } else {
                Futures.immediateFuture(LibraryResult.ofItem(mediaLibraryBrowser.getRootItem(), params))
            }

        override fun onGetItem(
            session: MediaLibraryService.MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            if (!isTrustedController(context.packageName, browser)) {
                Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            } else {
                scope.future {
                    val item = mediaLibraryBrowser.getItem(mediaId)
                    if (item != null) {
                        LibraryResult.ofItem(item, null)
                    } else {
                        LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                    }
                }
            }

        override fun onGetChildren(
            session: MediaLibraryService.MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            if (!isTrustedController(context.packageName, browser)) {
                Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            } else {
                scope.future {
                    val children = mediaLibraryBrowser.getChildren(parentId, page, pageSize)
                    if (children != null) {
                        LibraryResult.ofItemList(ImmutableList.copyOf(children), params)
                    } else {
                        LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                    }
                }
            }

        override fun onSearch(
            session: MediaLibraryService.MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> =
            if (!isTrustedController(context.packageName, browser)) {
                Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            } else {
                scope.future {
                    val matches = mediaLibraryBrowser.search(query = query, page = 0, pageSize = Int.MAX_VALUE)
                    session.notifySearchResultChanged(browser, query, matches.size, params)
                    LibraryResult.ofVoid(params)
                }
            }

        override fun onGetSearchResult(
            session: MediaLibraryService.MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            if (!isTrustedController(context.packageName, browser)) {
                Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            } else {
                scope.future {
                    val items = mediaLibraryBrowser.search(query = query, page = page, pageSize = pageSize)
                    LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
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

        private suspend fun resolveMediaItems(mediaItems: List<MediaItem>): List<MediaItem> {
            val voiceQuery = extractVoiceSearchQuery(mediaItems)
            return if (voiceQuery != null) {
                mediaLibraryBrowser.searchForPlayback(voiceQuery)
            } else {
                val ids = mediaItems.mapNotNull { it.mediaId.toLongOrNull() }
                if (ids.isEmpty()) {
                    emptyList()
                } else {
                    val tracksById = libraryRepository.getTracksByIds(ids)
                    mediaItems.mapNotNull { item ->
                        val id = item.mediaId.toLongOrNull() ?: return@mapNotNull null
                        tracksById[id]?.toMediaItem()
                    }
                }
            }
        }

        private suspend fun resolveMediaItemsWithStartPosition(
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): MediaSession.MediaItemsWithStartPosition {
            val voiceQuery = extractVoiceSearchQuery(mediaItems)
            if (voiceQuery != null) {
                val matches = mediaLibraryBrowser.searchForPlayback(voiceQuery)
                return if (matches.isEmpty()) {
                    MediaSession.MediaItemsWithStartPosition(emptyList(), C.INDEX_UNSET, C.TIME_UNSET)
                } else {
                    MediaSession.MediaItemsWithStartPosition(matches, 0, 0L)
                }
            }
            return resolveByIdsWithStartPosition(
                mediaItems = mediaItems,
                startIndex = startIndex,
                startPositionMs = startPositionMs,
            )
        }

        private suspend fun resolveByIdsWithStartPosition(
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

        private fun extractVoiceSearchQuery(mediaItems: List<MediaItem>): String? =
            mediaItems
                .singleOrNull()
                ?.takeIf { it.mediaId.isBlank() }
                ?.requestMetadata
                ?.searchQuery
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
    }
