package com.amir.musicplayer.ui.nowplaying

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.R
import com.amir.musicplayer.playback.RepeatMode
import com.amir.musicplayer.ui.components.AlbumThumbnail
import com.amir.musicplayer.ui.library.TrackUiModel
import com.amir.musicplayer.ui.library.formatDurationMs
import kotlinx.coroutines.flow.StateFlow

private val MINI_BAR_HEIGHT = 64.dp
private val MINI_ART_PLACEHOLDER_WIDTH = 68.dp
private val PLAY_FAB_SIZE = 68.dp
private val PLAY_ICON_SIZE = 34.dp
private const val INACTIVE_TRACK_ALPHA = 0.24f

private const val MINI_SUBTITLE_ALPHA = 0.78f
private const val MINI_TRACK_ALPHA = 0.16f
private const val QUEUE_ACTIVE_ALPHA = 0.45f

@Composable
internal fun MiniPlayerControls(
    ui: NowPlayingUiState,
    seekFlow: StateFlow<SeekUiState>,
    interactive: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val seek by seekFlow.collectAsStateWithLifecycle()
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(MINI_BAR_HEIGHT),
    ) {
        MiniPlayerContentRow(
            ui = ui,
            interactive = interactive,
            onPlayPause = onPlayPause,
            onNext = onNext,
        )
        LinearProgressIndicator(
            progress = { seek.fraction },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .align(Alignment.BottomCenter),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = MINI_TRACK_ALPHA),
        )
    }
}

@Composable
private fun MiniPlayerContentRow(
    ui: NowPlayingUiState,
    interactive: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(start = MINI_ART_PLACEHOLDER_WIDTH, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = ui.title.ifBlank { stringResource(R.string.unknown_track) },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = ui.artist.ifBlank { stringResource(R.string.unknown_artist) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = MINI_SUBTITLE_ALPHA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onPlayPause, enabled = interactive) {
            Icon(
                imageVector = if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription =
                    stringResource(if (ui.isPlaying) R.string.playback_pause_cd else R.string.playback_play_cd),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        IconButton(onClick = onNext, enabled = interactive && ui.canSkipNext) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = stringResource(R.string.playback_next_cd),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
internal fun ExpandedPlayerTopBar(
    interactive: Boolean,
    showQueue: Boolean,
    onCollapse: () -> Unit,
    onToggleQueue: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onCollapse, enabled = interactive) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.now_playing_collapse_action),
            )
        }
        IconButton(onClick = onToggleQueue, enabled = interactive) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = stringResource(R.string.now_playing_queue_cd),
                tint =
                    if (showQueue) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
        }
        IconButton(onClick = onMoreClick, enabled = interactive) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.now_playing_more_cd),
            )
        }
    }
}

@Composable
internal fun ExpandedTrackMetadata(
    ui: NowPlayingUiState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = ui.title.ifBlank { stringResource(R.string.unknown_track) },
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        val subtitle =
            listOf(ui.artist, ui.album)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { stringResource(R.string.unknown_artist) }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun NowPlayingSeekBar(
    seekFlow: StateFlow<SeekUiState>,
    interactive: Boolean,
    onSeekFinished: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val seek by seekFlow.collectAsStateWithLifecycle()
    val hasDuration = seek.durationMs > 0L
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val sliderValue = if (isDragging && hasDuration) dragFraction else seek.fraction
    val positionLabel =
        if (isDragging && hasDuration) {
            formatDurationMs((dragFraction * seek.durationMs).toLong())
        } else {
            seek.positionText
        }
    val seekCd = stringResource(R.string.playback_seek_cd)

    Column(modifier = modifier.fillMaxWidth()) {
        Slider(
            value = sliderValue,
            onValueChange = { fraction ->
                isDragging = true
                dragFraction = fraction
            },
            onValueChangeFinished = {
                if (hasDuration) {
                    onSeekFinished(dragFraction)
                }
                isDragging = false
            },
            enabled = interactive && hasDuration,
            colors =
                SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = INACTIVE_TRACK_ALPHA),
                ),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = seekCd },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = positionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = seek.durationText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun NowPlayingTransportRow(
    ui: NowPlayingUiState,
    interactive: Boolean,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onToggleShuffle, enabled = interactive) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.playback_shuffle_cd),
                tint =
                    if (ui.shuffleEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
        IconButton(onClick = onPrevious, enabled = interactive && ui.canSkipPrevious) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = stringResource(R.string.playback_previous_cd),
                modifier = Modifier.size(32.dp),
            )
        }
        PlayPauseHeroButton(
            isPlaying = ui.isPlaying,
            interactive = interactive,
            onClick = onPlayPause,
        )
        IconButton(onClick = onNext, enabled = interactive && ui.canSkipNext) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = stringResource(R.string.playback_next_cd),
                modifier = Modifier.size(32.dp),
            )
        }
        IconButton(onClick = onCycleRepeatMode, enabled = interactive) {
            Icon(
                imageVector = if (ui.repeatMode == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = stringResource(R.string.playback_repeat_cd),
                tint =
                    if (ui.repeatMode == RepeatMode.Off) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
            )
        }
    }
}

@Composable
internal fun PlayPauseHeroButton(
    isPlaying: Boolean,
    interactive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledIconButton(
        onClick = onClick,
        enabled = interactive,
        shape = CircleShape,
        colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        modifier = modifier.size(PLAY_FAB_SIZE),
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription =
                stringResource(if (isPlaying) R.string.playback_pause_cd else R.string.playback_play_cd),
            modifier = Modifier.size(PLAY_ICON_SIZE),
        )
    }
}

@Composable
internal fun NowPlayingSecondaryActions(
    isFavorite: Boolean,
    trackTitle: String,
    interactive: Boolean,
    onToggleFavorite: () -> Unit,
    onLyricsClick: () -> Unit,
    onEqualizerClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onToggleFavorite, enabled = interactive) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription =
                    stringResource(
                        if (isFavorite) R.string.library_favorite_remove_cd else R.string.library_favorite_add_cd,
                        trackTitle,
                    ),
                tint =
                    if (isFavorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
        IconButton(onClick = onLyricsClick, enabled = interactive) {
            Icon(
                imageVector = Icons.Rounded.Lyrics,
                contentDescription = stringResource(R.string.now_playing_lyrics_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onEqualizerClick, enabled = interactive) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = stringResource(R.string.now_playing_equalizer_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun QueuePanel(
    queue: List<TrackUiModel>,
    activeIndex: Int,
    onSelectTrack: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.now_playing_queue_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )
        HorizontalDivider()
        if (queue.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.now_playing_queue_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                itemsIndexed(
                    items = queue,
                    key = { index, item -> "${item.id}_$index" },
                ) { index, track ->
                    QueueTrackItem(
                        track = track,
                        isCurrent = index == activeIndex,
                        onClick = { onSelectTrack(index) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun QueueTrackItem(
    track: TrackUiModel,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors =
            ListItemDefaults.colors(
                containerColor =
                    if (isCurrent) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = QUEUE_ACTIVE_ALPHA)
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                    },
            ),
        leadingContent = {
            AlbumThumbnail(albumArt = track.albumArt, decorative = true)
        },
        headlineContent = {
            Text(
                text = track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color =
                    if (isCurrent) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
        },
        supportingContent = {
            Text(
                text = "${track.artistName} · ${track.formattedDuration}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Spacer(modifier = Modifier.width(4.dp))
        },
    )
}
