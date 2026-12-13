package com.amir.musicplayer.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import com.amir.musicplayer.MainActivity
import com.amir.musicplayer.di.MainDispatcher
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.amir.musicplayer.domain.repository.SettingsRepository
import com.amir.musicplayer.playback.PlaybackErrorSkipPolicy.ErrorAction
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Foreground [MediaSessionService] that owns [ExoPlayer] and the system [MediaSession].
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {
    @Inject
    lateinit var sessionCallback: PlaybackSessionCallback

    @Inject
    lateinit var exoPlayerFactory: ExoPlayerFactory

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var serviceNoticeStore: PlaybackServiceNoticeStore

    @Inject
    lateinit var libraryRepository: LibraryRepository

    @Inject
    lateinit var spectrumBridge: PcmSpectrumBridge

    @Inject
    @MainDispatcher
    lateinit var mainDispatcher: CoroutineDispatcher

    private var session: MediaSession? = null
    private var serviceScope: CoroutineScope? = null
    private val errorSkipPolicy = PlaybackErrorSkipPolicy()
    private val currentTrackIdFlow = MutableStateFlow<Long?>(null)

    override fun onCreate() {
        super.onCreate()
        val scope = CoroutineScope(SupervisorJob() + mainDispatcher)
        serviceScope = scope
        registerForegroundServiceListener(scope)

        val player =
            exoPlayerFactory.create(
                context = this,
                audioOffloadEnabled = true,
            )
        player.addListener(createErrorSkipListener(player = player, scope = scope))

        scope.launch {
            settingsRepository
                .observeAudioOffloadEnabled()
                .distinctUntilChanged()
                .collect { enabled ->
                    exoPlayerFactory.applyAudioOffloadPreference(player = player, enabled = enabled)
                }
        }

        val createdSession =
            MediaSession
                .Builder(this, player)
                .setCallback(sessionCallback)
                .setSessionActivity(mainActivityPendingIntent())
                .build()
        session = createdSession
        sessionCallback.setCustomActions(session = createdSession, isFavorite = false)

        scope.launch {
            combine(
                currentTrackIdFlow,
                libraryRepository.observeTracks(),
            ) { trackId, tracks ->
                trackId != null && tracks.any { it.id == trackId && it.isFavorite }
            }.distinctUntilChanged()
                .collect { isFavorite ->
                    session?.let { activeSession ->
                        sessionCallback.setCustomActions(session = activeSession, isFavorite = isFavorite)
                    }
                }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (
            PlaybackServiceLifecyclePolicy.shouldStopOnTaskRemoved(
                hasPlayer = player != null,
                playWhenReady = player?.playWhenReady == true,
                mediaItemCount = player?.mediaItemCount ?: 0,
            )
        ) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        unregisterForegroundServiceListener()
        spectrumBridge.clear()
        serviceScope?.cancel()
        serviceScope = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    @OptIn(UnstableApi::class)
    private fun registerForegroundServiceListener(scope: CoroutineScope) {
        // Media3 marks MediaSessionService.Listener @UnstableApi in 1.10.x; isolate it here.
        setListener(
            object : MediaSessionService.Listener {
                override fun onForegroundServiceStartNotAllowedException() {
                    Timber.w("System blocked playback foreground service start")
                    scope.launch {
                        serviceNoticeStore.setForegroundServiceRestricted(true)
                    }
                }
            },
        )
    }

    @OptIn(UnstableApi::class)
    private fun unregisterForegroundServiceListener() {
        clearListener()
    }

    private fun mainActivityPendingIntent(): PendingIntent {
        val intent =
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createErrorSkipListener(
        player: ExoPlayer,
        scope: CoroutineScope,
    ): Player.Listener =
        object : Player.Listener {
            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int,
            ) {
                currentTrackIdFlow.value = mediaItem?.mediaId?.toLongOrNull()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    errorSkipPolicy.onPlaybackHealthy()
                }
                if (
                    PlaybackServiceLifecyclePolicy.shouldStopOnPlaybackEnded(
                        playbackState = playbackState,
                        repeatMode = player.repeatMode,
                    )
                ) {
                    player.playWhenReady = false
                    stopSelf()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    errorSkipPolicy.onPlaybackHealthy()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val badId = player.currentMediaItem?.mediaId?.toLongOrNull()
                Timber.w(error, "Playback error code=%d trackId=%s", error.errorCode, badId)

                when (
                    val action =
                        errorSkipPolicy.onPlayerError(
                            errorCode = error.errorCode,
                            hasNextMediaItem = player.hasNextMediaItem(),
                            trackId = badId,
                        )
                ) {
                    is ErrorAction.SkipToNext -> {
                        player.seekToNextMediaItem()
                        player.prepare()
                        player.play()
                        broadcastTrackSkipped(action.skippedTrackId)
                        if (action.shouldRescanLibrary) {
                            scope.launch { libraryRepository.rescan() }
                        }
                    }
                    is ErrorAction.StopWithUnplayableError -> {
                        player.stop()
                        broadcastTrackSkipped(action.skippedTrackId)
                        if (action.shouldRescanLibrary) {
                            scope.launch { libraryRepository.rescan() }
                        }
                    }
                    ErrorAction.RetryCurrent -> {
                        player.prepare()
                        player.play()
                    }
                    ErrorAction.StopWithGenericError -> {
                        player.stop()
                        broadcastPlaybackFailed()
                    }
                }
            }
        }

    private fun broadcastTrackSkipped(trackId: Long?) {
        val activeSession = session ?: return
        val args =
            Bundle().apply {
                if (trackId != null) {
                    putLong(PlaybackSessionCommands.EXTRA_TRACK_ID, trackId)
                }
            }
        activeSession.broadcastCustomCommand(
            SessionCommand(PlaybackSessionCommands.ACTION_TRACK_SKIPPED, Bundle.EMPTY),
            args,
        )
    }

    private fun broadcastPlaybackFailed() {
        val activeSession = session ?: return
        activeSession.broadcastCustomCommand(
            SessionCommand(PlaybackSessionCommands.ACTION_PLAYBACK_FAILED, Bundle.EMPTY),
            Bundle.EMPTY,
        )
    }
}
