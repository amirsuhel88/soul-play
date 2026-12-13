package com.amir.musicplayer.ui.nowplaying

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.R
import com.amir.musicplayer.playback.RepeatMode
import com.amir.musicplayer.ui.components.AlbumThumbnail
import com.amir.musicplayer.ui.components.ExpressivePlayPauseFab
import com.amir.musicplayer.ui.components.ExpressiveSpringIconButton
import com.amir.musicplayer.ui.components.PlayPauseMorphIcon
import com.amir.musicplayer.ui.library.TrackUiModel
import com.amir.musicplayer.ui.library.formatDurationMs
import kotlinx.coroutines.flow.StateFlow

private val MINI_BAR_HEIGHT = 64.dp
private val MINI_ART_PLACEHOLDER_WIDTH = 68.dp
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
            PlayPauseMorphIcon(
                isPlaying = ui.isPlaying,
                contentDescription =
                    stringResource(if (ui.isPlaying) R.string.playback_pause_cd else R.string.playback_play_cd),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        ExpressiveSpringIconButton(
            icon = Icons.Rounded.SkipNext,
            contentDescription = stringResource(R.string.playback_next_cd),
            onClick = onNext,
            enabled = interactive && ui.canSkipNext,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
internal fun ExpandedPlayerTopBar(
    interactive: Boolean,
    showLyrics: Boolean,
    showQueue: Boolean,
    onCollapse: () -> Unit,
    onToggleLyrics: () -> Unit,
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggleLyrics, enabled = interactive) {
                Icon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = stringResource(R.string.now_playing_lyrics_cd),
                    tint =
                        if (showLyrics) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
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
            CastRouteButton()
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
        ExpressiveSpringIconButton(
            icon = Icons.Rounded.Shuffle,
            contentDescription = stringResource(R.string.playback_shuffle_cd),
            onClick = onToggleShuffle,
            enabled = interactive,
            tint =
                if (ui.shuffleEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
        ExpressiveSpringIconButton(
            icon = Icons.Rounded.SkipPrevious,
            contentDescription = stringResource(R.string.playback_previous_cd),
            onClick = onPrevious,
            enabled = interactive && ui.canSkipPrevious,
            iconSize = 32.dp,
        )
        ExpressivePlayPauseFab(
            isPlaying = ui.isPlaying,
            contentDescription =
                stringResource(if (ui.isPlaying) R.string.playback_pause_cd else R.string.playback_play_cd),
            onClick = onPlayPause,
            enabled = interactive,
        )
        ExpressiveSpringIconButton(
            icon = Icons.Rounded.SkipNext,
            contentDescription = stringResource(R.string.playback_next_cd),
            onClick = onNext,
            enabled = interactive && ui.canSkipNext,
            iconSize = 32.dp,
        )
        ExpressiveSpringIconButton(
            icon = if (ui.repeatMode == RepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            contentDescription = stringResource(R.string.playback_repeat_cd),
            onClick = onCycleRepeatMode,
            enabled = interactive,
            tint =
                if (ui.repeatMode == RepeatMode.Off) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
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
    isSleepTimerActive: Boolean = false,
    isSpeedModified: Boolean = false,
    onSleepTimerClick: () -> Unit = {},
    onSpeedClick: () -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SecondaryActionButton(
            icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription =
                stringResource(
                    if (isFavorite) R.string.library_favorite_remove_cd else R.string.library_favorite_add_cd,
                    trackTitle,
                ),
            highlighted = isFavorite,
            enabled = interactive,
            onClick = onToggleFavorite,
        )
        SecondaryActionButton(
            icon = Icons.Rounded.Lyrics,
            contentDescription = stringResource(R.string.now_playing_lyrics_cd),
            highlighted = false,
            enabled = interactive,
            onClick = onLyricsClick,
        )
        SecondaryActionButton(
            icon = Icons.Rounded.Bedtime,
            contentDescription = stringResource(R.string.now_playing_sleep_timer_cd),
            highlighted = isSleepTimerActive,
            enabled = interactive,
            onClick = onSleepTimerClick,
        )
        SecondaryActionButton(
            icon = Icons.Rounded.Speed,
            contentDescription = stringResource(R.string.now_playing_speed_cd),
            highlighted = isSpeedModified,
            enabled = interactive,
            onClick = onSpeedClick,
        )
        SecondaryActionButton(
            icon = Icons.Rounded.GraphicEq,
            contentDescription = stringResource(R.string.now_playing_equalizer_cd),
            highlighted = false,
            enabled = interactive,
            onClick = onEqualizerClick,
        )
    }
}

@Composable
private fun SecondaryActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    highlighted: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint =
                if (highlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    }
}

@Composable
internal fun QueuePanel(
    queue: List<TrackUiModel>,
    activeIndex: Int,
    shuffleEnabled: Boolean,
    onSelectTrack: (Int) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onReshuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        QueuePanelHeader(
            canReshuffle = shuffleEnabled && queue.size > 1,
            onReshuffle = onReshuffle,
        )
        HorizontalDivider()
        if (queue.isEmpty()) {
            QueueEmptyMessage()
        } else {
            ReorderableQueueList(
                queue = queue,
                activeIndex = activeIndex,
                onSelectTrack = onSelectTrack,
                onMoveTrack = onMoveTrack,
                onRemoveTrack = onRemoveTrack,
            )
        }
    }
}

@Composable
private fun QueuePanelHeader(
    canReshuffle: Boolean,
    onReshuffle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.now_playing_queue_title),
            style = MaterialTheme.typography.titleMedium,
        )
        if (canReshuffle) {
            IconButton(onClick = onReshuffle) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.queue_reshuffle_cd),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun QueueEmptyMessage() {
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
}

@Composable
private fun ReorderableQueueList(
    queue: List<TrackUiModel>,
    activeIndex: Int,
    onSelectTrack: (Int) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRemoveTrack: (Int) -> Unit,
) {
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var itemHeightPx by remember { mutableIntStateOf(1) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        itemsIndexed(
            items = queue,
            key = { index, item -> "${item.id}_$index" },
        ) { index, track ->
            val isDragging = draggedIndex == index
            QueueTrackItem(
                track = track,
                index = index,
                queueSize = queue.size,
                isCurrent = index == activeIndex,
                isDragging = isDragging,
                dragOffsetY = if (isDragging) dragOffsetY else 0f,
                onMeasuredHeight = { height -> if (height > 0) itemHeightPx = height },
                onClick = { onSelectTrack(index) },
                onMoveTrack = onMoveTrack,
                onRemove = { onRemoveTrack(index) },
                onDragStart = {
                    draggedIndex = index
                    dragOffsetY = 0f
                },
                onDragDelta = { deltaY ->
                    val current = draggedIndex ?: return@QueueTrackItem
                    dragOffsetY += deltaY
                    val threshold = itemHeightPx.toFloat().coerceAtLeast(1f)
                    if (dragOffsetY > threshold && current < queue.lastIndex) {
                        onMoveTrack(current, current + 1)
                        draggedIndex = current + 1
                        dragOffsetY -= threshold
                    } else if (dragOffsetY < -threshold && current > 0) {
                        onMoveTrack(current, current - 1)
                        draggedIndex = current - 1
                        dragOffsetY += threshold
                    }
                },
                onDragEnd = {
                    draggedIndex = null
                    dragOffsetY = 0f
                },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun QueueTrackItem(
    track: TrackUiModel,
    index: Int,
    queueSize: Int,
    isCurrent: Boolean,
    isDragging: Boolean,
    dragOffsetY: Float,
    onMeasuredHeight: (Int) -> Unit,
    onClick: () -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRemove: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val currentIndex by rememberUpdatedState(index)
    val moveUpLabel = stringResource(R.string.queue_move_up)
    val moveDownLabel = stringResource(R.string.queue_move_down)

    ListItem(
        modifier =
            Modifier
                .zIndex(if (isDragging) 1f else 0f)
                .graphicsLayer { translationY = dragOffsetY }
                .onSizeChanged { size -> onMeasuredHeight(size.height) }
                .clickable(onClick = onClick)
                .semantics {
                    customActions =
                        buildList {
                            if (currentIndex > 0) {
                                add(
                                    CustomAccessibilityAction(moveUpLabel) {
                                        onMoveTrack(currentIndex, currentIndex - 1)
                                        true
                                    },
                                )
                            }
                            if (currentIndex < queueSize - 1) {
                                add(
                                    CustomAccessibilityAction(moveDownLabel) {
                                        onMoveTrack(currentIndex, currentIndex + 1)
                                        true
                                    },
                                )
                            }
                        }
                },
        colors = queueItemColors(isCurrent = isCurrent, isDragging = isDragging),
        leadingContent = { AlbumThumbnail(albumArt = track.albumArt, decorative = true) },
        headlineContent = {
            Text(
                text = track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
            QueueItemTrailingActions(
                trackTitle = track.title,
                onRemove = onRemove,
                onDragStart = onDragStart,
                onDragDelta = onDragDelta,
                onDragEnd = onDragEnd,
            )
        },
    )
}

@Composable
private fun queueItemColors(
    isCurrent: Boolean,
    isDragging: Boolean,
) = ListItemDefaults.colors(
    containerColor =
        when {
            isDragging -> MaterialTheme.colorScheme.surfaceContainerHighest
            isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = QUEUE_ACTIVE_ALPHA)
            else -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
        },
)

@Composable
private fun QueueItemTrailingActions(
    trackTitle: String,
    onRemove: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.queue_remove_cd, trackTitle),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Rounded.DragHandle,
            contentDescription = stringResource(R.string.queue_drag_handle_cd, trackTitle),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier
                    .padding(horizontal = 4.dp)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { onDragStart() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onDragDelta(dragAmount.y)
                            },
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragEnd,
                        )
                    },
        )
    }
}
