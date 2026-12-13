package com.amir.musicplayer.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.content.getSystemService
import androidx.media3.cast.CastPlayer
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import com.amir.musicplayer.MainActivity
import com.amir.musicplayer.R
import com.amir.musicplayer.di.MainApplicationScope
import com.amir.musicplayer.di.MainDispatcher
import com.amir.musicplayer.domain.repository.LibraryRepository
import com.amir.musicplayer.domain.repository.PlaybackTuningRepository
import com.amir.musicplayer.domain.repository.SettingsRepository
import com.amir.musicplayer.playback.PlaybackErrorSkipPolicy.ErrorAction
import com.amir.musicplayer.playback.dsp.AudioEffectsController
import com.amir.musicplayer.playback.dsp.AudioEffectsSessionBinder
import com.amir.musicplayer.widget.PlaybackWidgetUpdater
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

private const val RESUMPTION_SAVE_INTERVAL_MS = 5_000L
private const val VOLUME_TICK_INTERVAL_MS = 250L
private const val MILLIS_PER_SECOND = 1_000L
private const val NOTIFICATION_CHANNEL_PLAYBACK = "soul_play_playback"
private const val NOTIFICATION_ID_PLAYBACK = 1001

/**
 * Foreground [MediaLibraryService] that owns [ExoPlayer], the system [MediaLibrarySession],
 * notification integration, and Android Auto/Wear OS library browsing.
 */
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {
    @Inject
    lateinit var sessionCallback: PlaybackSessionCallback

    @Inject
    lateinit var exoPlayerFactory: ExoPlayerFactory

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var playbackTuningRepository: PlaybackTuningRepository

    @Inject
    lateinit var serviceNoticeStore: PlaybackServiceNoticeStore

    @Inject
    lateinit var playbackResumptionStore: PlaybackResumptionStore

    @Inject
    lateinit var libraryRepository: LibraryRepository

    @Inject
    lateinit var spectrumBridge: PcmSpectrumBridge

    @Inject
    lateinit var appBitmapLoader: AppBitmapLoader

    @Inject
    lateinit var audioEffectsController: AudioEffectsController

    @Inject
    lateinit var audioEffectsSessionBinder: AudioEffectsSessionBinder

    @Inject
    @MainDispatcher
    lateinit var mainDispatcher: CoroutineDispatcher

    @Inject
    @MainApplicationScope
    lateinit var applicationScope: CoroutineScope

    private var session: MediaLibrarySession? = null
    private var serviceScope: CoroutineScope? = null
    private var resumptionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var crossfadeJob: Job? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null
    private val errorSkipPolicy = PlaybackErrorSkipPolicy()
    private val currentTrackIdFlow = MutableStateFlow<Long?>(null)
    private var activeShuffleEnabled: Boolean = false
    private var activeOriginalTrackIds: List<Long> = emptyList()
    private var hasClientModifiedQueue: Boolean = false
    private var activeSleepTimer: SleepTimerState = SleepTimerState.Off
    private var crossfadeSeconds: Int = 0
    private var lastTransitionElapsedMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        val scope = CoroutineScope(SupervisorJob() + mainDispatcher)
        serviceScope = scope
        registerForegroundServiceListener(scope)
        configureNotificationProvider()

        val localPlayer =
            exoPlayerFactory.create(
                context = this,
                audioOffloadEnabled = true,
            )
        val player = createCastPlayer(localPlayer)
        player.addListener(createErrorSkipListener(player = player, localPlayer = localPlayer, scope = scope))
        audioEffectsSessionBinder.attachAudioSession(readAudioSessionId(localPlayer))
        registerAudioDeviceRouteCallback()

        scope.launch {
            combine(
                settingsRepository.observeAudioOffloadEnabled(),
                audioEffectsController.state.map { it.isEffectsEnabled },
            ) { offloadEnabled, effectsEnabled ->
                offloadEnabled && !effectsEnabled
            }.distinctUntilChanged()
                .collect { effectiveOffload ->
                    exoPlayerFactory.applyAudioOffloadPreference(player = localPlayer, enabled = effectiveOffload)
                }
        }

        val createdSession = buildMediaSession(player)
        session = createdSession
        sessionCallback.setCustomActions(session = createdSession, isFavorite = false)
        sessionCallback.clientQueueModifiedListener = { hasClientModifiedQueue = true }
        sessionCallback.queueMetadataListener = { shuffleEnabled, originalIds ->
            activeShuffleEnabled = shuffleEnabled
            activeOriginalTrackIds = originalIds
            persistSnapshot(player = player, scope = scope)
        }
        sessionCallback.sleepTimerCommandListener = { command ->
            handleSleepTimerCommand(player = player, command = command, scope = scope)
        }
        observePlaybackPreferences(player = player, scope = scope)
        restoreSavedQueueOnCreate(player = player, activeSession = createdSession, scope = scope)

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

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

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
        unregisterAudioDeviceRouteCallback()
        resumptionTickerJob?.cancel()
        resumptionTickerJob = null
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        crossfadeJob?.cancel()
        crossfadeJob = null
        session?.player?.let { player ->
            capturePlaybackQueue(player)?.let { snapshot ->
                applicationScope.launch {
                    playbackResumptionStore.save(snapshot)
                }
            }
        }
        audioEffectsSessionBinder.release()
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
    private fun readAudioSessionId(player: ExoPlayer): Int = player.audioSessionId

    private fun registerAudioDeviceRouteCallback() {
        val audioManager = getSystemService<AudioManager>() ?: return
        val callback =
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    audioEffectsSessionBinder.reapplyOnRouteChange()
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                    audioEffectsSessionBinder.reapplyOnRouteChange()
                }
            }
        audioDeviceCallback = callback
        audioManager.registerAudioDeviceCallback(callback, Handler(mainLooper))
    }

    private fun unregisterAudioDeviceRouteCallback() {
        val callback = audioDeviceCallback ?: return
        audioDeviceCallback = null
        getSystemService<AudioManager>()?.unregisterAudioDeviceCallback(callback)
    }

    @OptIn(UnstableApi::class)
    private fun unregisterForegroundServiceListener() {
        clearListener()
    }

    @OptIn(UnstableApi::class)
    private fun createCastPlayer(localPlayer: ExoPlayer): Player =
        try {
            CastPlayer
                .Builder(this)
                .setLocalPlayer(localPlayer)
                .build()
        } catch (exception: IllegalStateException) {
            // Keep local playback available on devices without a working Cast framework.
            Timber.w(exception, "Cast initialization failed; using local playback")
            localPlayer
        }

    @OptIn(UnstableApi::class)
    private fun buildMediaSession(player: Player): MediaLibrarySession =
        // MediaLibrarySession.Builder.setBitmapLoader is @UnstableApi in Media3 1.10.x; isolate here.
        MediaLibrarySession
            .Builder(this, player, sessionCallback)
            .setBitmapLoader(appBitmapLoader)
            .setSessionActivity(mainActivityPendingIntent())
            .build()

    @OptIn(UnstableApi::class)
    private fun configureNotificationProvider() {
        // DefaultMediaNotificationProvider is marked @UnstableApi in Media3 1.10.x; isolate here.
        val provider =
            DefaultMediaNotificationProvider
                .Builder(this)
                .setChannelId(NOTIFICATION_CHANNEL_PLAYBACK)
                .setChannelName(R.string.notification_channel_playback)
                .setNotificationId(NOTIFICATION_ID_PLAYBACK)
                .build()
                .apply {
                    setSmallIcon(R.drawable.ic_stat_music)
                }
        setMediaNotificationProvider(provider)
    }

    private fun mainActivityPendingIntent(): PendingIntent {
        val intent =
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(PlaybackSessionCommands.EXTRA_OPEN_NOW_PLAYING, true)
            }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createErrorSkipListener(
        player: Player,
        localPlayer: ExoPlayer,
        scope: CoroutineScope,
    ): Player.Listener =
        object : Player.Listener {
            override fun onTimelineChanged(
                timeline: Timeline,
                reason: Int,
            ) {
                persistSnapshot(player = player, scope = scope)
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int,
            ) {
                lastTransitionElapsedMs = SystemClock.elapsedRealtime()
                if (
                    activeSleepTimer == SleepTimerState.EndOfTrack &&
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                ) {
                    player.playWhenReady = false
                    clearSleepTimer(player)
                }
                currentTrackIdFlow.value = mediaItem?.mediaId?.toLongOrNull()
                persistSnapshot(player = player, scope = scope)
                updatePlaybackWidget(player = player, scope = scope)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                persistSnapshot(player = player, scope = scope)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                persistSnapshot(player = player, scope = scope)
            }

            @OptIn(UnstableApi::class)
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (player.deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_LOCAL) {
                    audioEffectsSessionBinder.attachAudioSession(audioSessionId)
                }
            }

            override fun onDeviceInfoChanged(deviceInfo: DeviceInfo) {
                if (deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE) {
                    audioEffectsSessionBinder.attachAudioSession(0)
                } else {
                    audioEffectsSessionBinder.attachAudioSession(readAudioSessionId(localPlayer))
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                updatePlaybackWidget(player = player, scope = scope)
                if (playbackState == Player.STATE_READY) {
                    errorSkipPolicy.onPlaybackHealthy()
                    if (player.deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_LOCAL) {
                        audioEffectsSessionBinder.attachAudioSession(readAudioSessionId(localPlayer))
                    }
                }
                if (
                    PlaybackServiceLifecyclePolicy.shouldStopOnPlaybackEnded(
                        playbackState = playbackState,
                        repeatMode = player.repeatMode,
                    )
                ) {
                    if (activeSleepTimer != SleepTimerState.Off) {
                        clearSleepTimer(player)
                    }
                    player.playWhenReady = false
                    stopSelf()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePlaybackWidget(player = player, scope = scope)
                syncCrossfadeTicker(player = player, scope = scope)
                if (isPlaying) {
                    errorSkipPolicy.onPlaybackHealthy()
                    startResumptionTicker(player = player, scope = scope)
                } else {
                    resumptionTickerJob?.cancel()
                    resumptionTickerJob = null
                    persistSnapshot(player = player, scope = scope)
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
                    ErrorAction.StopWithPermissionError -> {
                        player.stop()
                        broadcastPermissionDenied()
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

    private fun startResumptionTicker(
        player: Player,
        scope: CoroutineScope,
    ) {
        resumptionTickerJob?.cancel()
        resumptionTickerJob =
            scope.launch {
                while (isActive) {
                    delay(RESUMPTION_SAVE_INTERVAL_MS)
                    persistSnapshot(player = player, scope = scope)
                }
            }
    }

    private fun updatePlaybackWidget(
        player: Player,
        scope: CoroutineScope,
    ) {
        val metadata = player.mediaMetadata
        val title = metadata.title?.toString().orEmpty()
        val artist = metadata.artist?.toString().orEmpty()
        val artworkUri = metadata.artworkUri
        val isPlaying = player.isPlaying
        scope.launch {
            val artwork = artworkUri?.let { uri -> runCatching { appBitmapLoader.loadBitmap(uri).await() }.getOrNull() }
            PlaybackWidgetUpdater.update(
                context = this@PlaybackService,
                title = title,
                artist = artist,
                artwork = artwork,
                isPlaying = isPlaying,
            )
        }
    }

    private fun persistSnapshot(
        player: Player,
        scope: CoroutineScope,
    ) {
        val snapshot = capturePlaybackQueue(player) ?: return
        scope.launch {
            playbackResumptionStore.save(snapshot)
        }
    }

    private fun restoreSavedQueueOnCreate(
        player: Player,
        activeSession: MediaLibrarySession,
        scope: CoroutineScope,
    ) {
        scope.launch {
            val saved = playbackResumptionStore.read() ?: return@launch
            if (hasClientModifiedQueue || player.mediaItemCount > 0) return@launch

            val tracksById = libraryRepository.getTracksByIds(saved.trackIds)
            if (hasClientModifiedQueue || player.mediaItemCount > 0) return@launch

            val resolvedTracks = saved.trackIds.mapNotNull { tracksById[it] }
            if (resolvedTracks.isEmpty()) return@launch

            val matchedById =
                saved.currentTrackId?.let { id ->
                    resolvedTracks.indexOfFirst { it.id == id }.takeIf { it >= 0 }
                }
            val startIndex = matchedById ?: saved.startIndex.coerceIn(0, resolvedTracks.lastIndex)
            val resolvedOriginalIds =
                saved.originalTrackIds
                    .filter { it in tracksById }
                    .ifEmpty { resolvedTracks.map { it.id } }

            activeShuffleEnabled = saved.shuffleEnabled
            activeOriginalTrackIds = resolvedOriginalIds
            activeSession.setSessionExtras(
                PlaybackSessionCommands.mergeExtras(
                    existing = activeSession.sessionExtras,
                    updates =
                        PlaybackSessionCommands.buildQueueMetadataBundle(
                            shuffleEnabled = saved.shuffleEnabled,
                            originalTrackIds = resolvedOriginalIds,
                        ),
                ),
            )
            player.playWhenReady = false
            player.repeatMode = saved.repeatMode.toPlayerRepeatMode()
            player.setMediaItems(
                resolvedTracks.map { it.toMediaItem() },
                startIndex,
                saved.startPositionMs.coerceAtLeast(0L),
            )
            player.prepare()
            currentTrackIdFlow.value = resolvedTracks[startIndex].id
        }
    }

    private fun capturePlaybackQueue(player: Player): SavedPlaybackQueue? {
        val count = player.mediaItemCount
        val trackIds =
            buildList(count) {
                for (index in 0 until count) {
                    player
                        .getMediaItemAt(index)
                        .mediaId
                        .toLongOrNull()
                        ?.let(::add)
                }
            }
        if (trackIds.isEmpty()) return null
        val startIndex = player.currentMediaItemIndex.coerceIn(0, trackIds.lastIndex)
        val trackIdSet = trackIds.toHashSet()
        val preservedOriginal =
            activeOriginalTrackIds
                .filter { it in trackIdSet }
                .ifEmpty { trackIds }
        return SavedPlaybackQueue(
            trackIds = trackIds,
            startIndex = startIndex,
            startPositionMs = player.currentPosition.coerceAtLeast(0L),
            currentTrackId = trackIds[startIndex],
            originalTrackIds = preservedOriginal,
            repeatMode = player.repeatMode.toAppRepeatMode(),
            shuffleEnabled = activeShuffleEnabled,
        )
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

    private fun broadcastPermissionDenied() {
        val activeSession = session ?: return
        activeSession.broadcastCustomCommand(
            SessionCommand(PlaybackSessionCommands.ACTION_PERMISSION_DENIED, Bundle.EMPTY),
            Bundle.EMPTY,
        )
    }

    private fun observePlaybackPreferences(
        player: Player,
        scope: CoroutineScope,
    ) {
        scope.launch {
            playbackTuningRepository
                .observePlaybackTuning()
                .distinctUntilChanged()
                .collect { tuning ->
                    player.playbackParameters =
                        PlaybackParameters(
                            TransitionFadeEngine.clampPlaybackSpeed(tuning.speed),
                            TransitionFadeEngine.clampPlaybackPitch(tuning.pitch),
                        )
                    crossfadeSeconds = TransitionFadeEngine.clampCrossfadeSeconds(tuning.crossfadeSeconds)
                    syncCrossfadeTicker(player = player, scope = scope)
                }
        }
    }

    private fun handleSleepTimerCommand(
        player: Player,
        command: PlaybackSessionCallback.SleepTimerCommand,
        scope: CoroutineScope,
    ) {
        when (command) {
            is PlaybackSessionCallback.SleepTimerCommand.StartCountdown -> {
                val endAt = SystemClock.elapsedRealtime() + command.durationMs
                activeSleepTimer =
                    SleepTimerState.Countdown(
                        remainingMs = command.durationMs,
                        totalMs = command.durationMs,
                        endAtElapsedMs = endAt,
                    )
                publishSleepTimerExtras(activeSleepTimer)
                startSleepTimerTicker(player = player, endAtElapsedMs = endAt, scope = scope)
            }
            PlaybackSessionCallback.SleepTimerCommand.StartEndOfTrack -> {
                sleepTimerJob?.cancel()
                sleepTimerJob = null
                activeSleepTimer = SleepTimerState.EndOfTrack
                publishSleepTimerExtras(activeSleepTimer)
                applyCombinedLocalVolume(player)
            }
            PlaybackSessionCallback.SleepTimerCommand.Cancel -> {
                clearSleepTimer(player)
            }
        }
    }

    private fun startSleepTimerTicker(
        player: Player,
        endAtElapsedMs: Long,
        scope: CoroutineScope,
    ) {
        sleepTimerJob?.cancel()
        sleepTimerJob =
            scope.launch {
                while (isActive) {
                    val remainingMs = (endAtElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                    if (remainingMs <= 0L) {
                        player.playWhenReady = false
                        clearSleepTimer(player)
                        break
                    }
                    applyCombinedLocalVolume(player = player, overrideSleepRemainingMs = remainingMs)
                    delay(VOLUME_TICK_INTERVAL_MS)
                }
            }
    }

    private fun clearSleepTimer(player: Player) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        activeSleepTimer = SleepTimerState.Off
        publishSleepTimerExtras(SleepTimerState.Off)
        applyCombinedLocalVolume(player)
    }

    private fun syncCrossfadeTicker(
        player: Player,
        scope: CoroutineScope,
    ) {
        crossfadeJob?.cancel()
        crossfadeJob = null
        if (player.isPlaying && crossfadeSeconds > 0) {
            crossfadeJob =
                scope.launch {
                    while (isActive) {
                        applyCombinedLocalVolume(player)
                        delay(VOLUME_TICK_INTERVAL_MS)
                    }
                }
        } else {
            applyCombinedLocalVolume(player)
        }
    }

    private fun applyCombinedLocalVolume(
        player: Player,
        overrideSleepRemainingMs: Long? = null,
    ) {
        if (player.deviceInfo.playbackType != DeviceInfo.PLAYBACK_TYPE_LOCAL) return
        val sleepVolume =
            when (val timer = activeSleepTimer) {
                SleepTimerState.Off,
                SleepTimerState.EndOfTrack,
                -> 1f
                is SleepTimerState.Countdown -> {
                    val remaining =
                        overrideSleepRemainingMs
                            ?: (timer.endAtElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                    TransitionFadeEngine.computeSleepTimerVolume(remaining)
                }
            }
        val crossfadeVolume =
            if (canApplyCrossfade(player)) {
                TransitionFadeEngine.computeCrossfadeVolume(
                    crossfadeMs = crossfadeSeconds.toLong() * MILLIS_PER_SECOND,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.duration,
                    elapsedSinceTransitionMs =
                        (SystemClock.elapsedRealtime() - lastTransitionElapsedMs).coerceAtLeast(0L),
                )
            } else {
                1f
            }
        player.volume = TransitionFadeEngine.combinedPlayerVolume(sleepVolume, crossfadeVolume)
    }

    private fun canApplyCrossfade(player: Player): Boolean {
        val hasPositiveDuration = player.duration != C.TIME_UNSET && player.duration > 0L
        return player.isPlaying && crossfadeSeconds > 0 && hasPositiveDuration
    }

    private fun publishSleepTimerExtras(state: SleepTimerState) {
        val activeSession = session ?: return
        activeSession.setSessionExtras(
            PlaybackSessionCommands.mergeExtras(
                existing = activeSession.sessionExtras,
                updates = PlaybackSessionCommands.buildSleepTimerBundle(state),
            ),
        )
    }
}
