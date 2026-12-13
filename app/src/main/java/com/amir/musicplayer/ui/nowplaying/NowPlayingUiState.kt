package com.amir.musicplayer.ui.nowplaying

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.domain.model.TrackLyrics
import com.amir.musicplayer.playback.RepeatMode
import com.amir.musicplayer.playback.SleepTimerState
import com.amir.musicplayer.playback.TransitionFadeEngine
import com.amir.musicplayer.ui.library.TrackUiModel

/** Drag/snap anchor states for [NowPlayingSheet]. */
enum class SheetValue {
    Collapsed,
    Expanded,
}

/** Sub-panel shown inside the expanded [NowPlayingSheet]. */
enum class NowPlayingPanel {
    ARTWORK,
    QUEUE,
    LYRICS,
}

/** Immutable UI state for the interactive Lyrics panel. */
@Immutable
data class LyricsUiState(
    val trackId: Long = 0L,
    val lyrics: TrackLyrics = TrackLyrics.Unavailable,
    val isSearchingOnline: Boolean = false,
    @param:StringRes val messageRes: Int? = null,
)

/**
 * Low-frequency immutable UI state for the mini-player and expanded Now Playing sheet.
 */
@Immutable
data class NowPlayingUiState(
    val hasTrack: Boolean = false,
    val trackId: Long = 0L,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val art: AlbumArt? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val canSkipNext: Boolean = false,
    val canSkipPrevious: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val shuffleEnabled: Boolean = false,
    val isFavorite: Boolean = false,
    val visualizerEnabled: Boolean = true,
    val playbackSpeed: Float = TransitionFadeEngine.DEFAULT_PLAYBACK_SPEED,
    val playbackPitch: Float = TransitionFadeEngine.DEFAULT_PLAYBACK_PITCH,
    val sleepTimerState: SleepTimerState = SleepTimerState.Off,
    val queue: List<TrackUiModel> = emptyList(),
    val activeQueueIndex: Int = -1,
)

/**
 * High-frequency playback position state collected only by seek controls and time labels.
 */
@Immutable
data class SeekUiState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val positionText: String = "0:00",
    val durationText: String = "0:00",
) {
    val fraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}
