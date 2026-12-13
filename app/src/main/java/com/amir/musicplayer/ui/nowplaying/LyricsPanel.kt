package com.amir.musicplayer.ui.nowplaying

import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.R
import com.amir.musicplayer.domain.model.LyricLine
import com.amir.musicplayer.domain.model.LyricWord
import com.amir.musicplayer.domain.model.LyricsSource
import com.amir.musicplayer.domain.model.TrackLyrics
import com.amir.musicplayer.ui.library.formatDurationMs
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.math.roundToInt

private const val INACTIVE_LYRIC_ALPHA = 0.55f
private const val ACTIVE_PILL_ALPHA = 0.12f
private const val ACTIVE_LINE_SCALE = 1.07f
private const val USER_SCROLL_RESUME_DELAY_MS = 4_000L
private const val DEFAULT_WORD_SWEEP_MS = 600L
private const val MAX_IMPORT_BYTES = 512 * 1024
private const val READ_BUFFER_BYTES = 4_096
private const val HALF_PIVOT = 0.5f

@Composable
internal fun LyricsPanel(
    lyricsState: LyricsUiState,
    seekFlow: StateFlow<SeekUiState>,
    interactive: Boolean,
    onSeekToTimestamp: (Long) -> Unit,
    onImportLrcText: (String) -> Unit,
    onSearchOnline: () -> Unit,
    onClearCachedLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lrcPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                val text =
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            readBoundedUtf8(stream, MAX_IMPORT_BYTES)
                        }
                    }.getOrNull()
                if (!text.isNullOrBlank()) {
                    onImportLrcText(text)
                }
            }
        }

    Column(modifier = modifier.fillMaxSize()) {
        LyricsPanelHeader(
            lyricsState = lyricsState,
            interactive = interactive,
            onImportClick = { lrcPicker.launch(arrayOf("text/*", "application/octet-stream", "*/*")) },
            onSearchOnline = onSearchOnline,
            onClearCached = onClearCachedLyrics,
        )
        HorizontalDivider()
        LyricsPanelContent(
            lyricsState = lyricsState,
            seekFlow = seekFlow,
            interactive = interactive,
            onSeekToTimestamp = onSeekToTimestamp,
            onImportClick = { lrcPicker.launch(arrayOf("text/*", "application/octet-stream", "*/*")) },
            onSearchOnline = onSearchOnline,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
    }
}

@Composable
private fun LyricsPanelHeader(
    lyricsState: LyricsUiState,
    interactive: Boolean,
    onImportClick: () -> Unit,
    onSearchOnline: () -> Unit,
    onClearCached: () -> Unit,
) {
    val source = lyricsState.lyrics.sourceOrNull()
    val canClear = source == LyricsSource.IMPORTED_LRC || source == LyricsSource.REMOTE_LRCLIB

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = stringResource(R.string.lyrics_panel_title),
                style = MaterialTheme.typography.titleMedium,
            )
            if (source != null) {
                AssistChip(
                    onClick = {},
                    enabled = false,
                    label = {
                        Text(
                            text = stringResource(source.labelRes()),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
        LyricsHeaderActions(
            interactive = interactive,
            isSearchingOnline = lyricsState.isSearchingOnline,
            canClear = canClear,
            onImportClick = onImportClick,
            onSearchOnline = onSearchOnline,
            onClearCached = onClearCached,
        )
    }
}

@Composable
private fun LyricsHeaderActions(
    interactive: Boolean,
    isSearchingOnline: Boolean,
    canClear: Boolean,
    onImportClick: () -> Unit,
    onSearchOnline: () -> Unit,
    onClearCached: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onImportClick, enabled = interactive) {
            Icon(
                imageVector = Icons.Rounded.FileOpen,
                contentDescription = stringResource(R.string.lyrics_import_lrc),
            )
        }
        if (isSearchingOnline) {
            CircularProgressIndicator(
                modifier = Modifier.padding(12.dp).size(20.dp),
                strokeWidth = 2.dp,
            )
        } else {
            IconButton(onClick = onSearchOnline, enabled = interactive) {
                Icon(
                    imageVector = Icons.Rounded.CloudDownload,
                    contentDescription = stringResource(R.string.lyrics_search_online),
                )
            }
        }
        if (canClear) {
            IconButton(onClick = onClearCached, enabled = interactive) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.lyrics_clear_cached),
                )
            }
        }
    }
}

@Composable
private fun LyricsPanelContent(
    lyricsState: LyricsUiState,
    seekFlow: StateFlow<SeekUiState>,
    interactive: Boolean,
    onSeekToTimestamp: (Long) -> Unit,
    onImportClick: () -> Unit,
    onSearchOnline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        lyricsState.messageRes?.let { msgRes ->
            Text(
                text = stringResource(msgRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        when (val currentLyrics = lyricsState.lyrics) {
            is TrackLyrics.Synchronized ->
                SynchronizedLyricsList(
                    lyrics = currentLyrics,
                    seekFlow = seekFlow,
                    interactive = interactive,
                    onSeekToTimestamp = onSeekToTimestamp,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            is TrackLyrics.Unsynchronized ->
                UnsynchronizedLyricsList(
                    lines = currentLyrics.lines,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            TrackLyrics.Unavailable ->
                LyricsUnavailableState(
                    isSearchingOnline = lyricsState.isSearchingOnline,
                    interactive = interactive,
                    onImportClick = onImportClick,
                    onSearchOnline = onSearchOnline,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
        }
    }
}

@Composable
private fun SynchronizedLyricsList(
    lyrics: TrackLyrics.Synchronized,
    seekFlow: StateFlow<SeekUiState>,
    interactive: Boolean,
    onSeekToTimestamp: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val seek by seekFlow.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var isUserScrolling by remember(lyrics) { mutableStateOf(false) }

    val activeLineIndex = lyrics.activeLineIndexAt(seek.positionMs)
    val activeWordIndex = lyrics.activeWordIndexAt(activeLineIndex, seek.positionMs)

    UserScrollPauseEffect(
        listState = listState,
        isUserScrolling = isUserScrolling,
        onUserScrollingChanged = { isUserScrolling = it },
    )

    Box(modifier = modifier) {
        LaunchedEffect(activeLineIndex, isUserScrolling, lyrics) {
            if (!isUserScrolling && activeLineIndex in lyrics.lines.indices) {
                scrollToCenterLine(listState = listState, lineIndex = activeLineIndex)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(
                items = lyrics.lines,
                key = { index, line -> "${line.timestampMs}_$index" },
            ) { index, line ->
                val isActive = index == activeLineIndex
                val nextLineTs = lyrics.lines.getOrNull(index + 1)?.timestampMs
                SynchronizedLyricRow(
                    line = line,
                    isActive = isActive,
                    activeWordIndex = if (isActive) activeWordIndex else -1,
                    effectivePositionMs = seek.positionMs - lyrics.offsetMs,
                    nextLineTimestampMs = nextLineTs,
                    interactive = interactive,
                    onClick = {
                        isUserScrolling = false
                        onSeekToTimestamp((line.timestampMs + lyrics.offsetMs).coerceAtLeast(0L))
                    },
                )
            }
        }

        ResumeSyncFloatingButton(
            visible = isUserScrolling && activeLineIndex in lyrics.lines.indices,
            onClick = {
                isUserScrolling = false
                if (activeLineIndex in lyrics.lines.indices) {
                    scope.launch {
                        scrollToCenterLine(listState = listState, lineIndex = activeLineIndex)
                    }
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        )
    }
}

private suspend fun scrollToCenterLine(
    listState: LazyListState,
    lineIndex: Int,
) {
    val layoutInfo = listState.layoutInfo
    val visible = layoutInfo.visibleItemsInfo.firstOrNull { it.index == lineIndex }
    if (visible != null) {
        val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
        val itemCenter = visible.offset + (visible.size / 2)
        val delta = (itemCenter - viewportCenter).toFloat()
        if (kotlin.math.abs(delta) > 1f) {
            listState.animateScrollBy(delta)
        }
    } else {
        listState.animateScrollToItem((lineIndex - 1).coerceAtLeast(0))
    }
}

private fun readBoundedUtf8(
    stream: InputStream,
    maxBytes: Int,
): String {
    val buffer = ByteArray(READ_BUFFER_BYTES)
    val out = ByteArrayOutputStream()
    var remaining = maxBytes
    while (remaining > 0) {
        val count = stream.read(buffer, 0, minOf(buffer.size, remaining))
        if (count < 0) break
        out.write(buffer, 0, count)
        remaining -= count
    }
    return out.toByteArray().toString(Charsets.UTF_8)
}

@Composable
private fun ResumeSyncFloatingButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        FilledTonalButton(onClick = onClick) {
            Icon(
                imageVector = Icons.Rounded.MyLocation,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.lyrics_resume_sync))
        }
    }
}

@Composable
private fun UserScrollPauseEffect(
    listState: LazyListState,
    isUserScrolling: Boolean,
    onUserScrollingChanged: (Boolean) -> Unit,
) {
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            onUserScrollingChanged(true)
        }
    }
    LaunchedEffect(isUserScrolling, listState.isScrollInProgress) {
        if (isUserScrolling && !listState.isScrollInProgress) {
            delay(USER_SCROLL_RESUME_DELAY_MS)
            onUserScrollingChanged(false)
        }
    }
}

@Composable
private fun SynchronizedLyricRow(
    line: LyricLine,
    isActive: Boolean,
    activeWordIndex: Int,
    effectivePositionMs: Long,
    nextLineTimestampMs: Long?,
    interactive: Boolean,
    onClick: () -> Unit,
) {
    val scale by animateFloatAsState(
        targetValue = if (isActive) ACTIVE_LINE_SCALE else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "lyricLineScale",
    )
    val rowBg =
        if (isActive) {
            MaterialTheme.colorScheme.primary.copy(alpha = ACTIVE_PILL_ALPHA)
        } else {
            Color.Transparent
        }
    val inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = INACTIVE_LYRIC_ALPHA)
    val activeColor = MaterialTheme.colorScheme.primary
    val seekLabel = stringResource(R.string.lyrics_line_seek_cd, formatDurationMs(line.timestampMs), line.text)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(rowBg)
                .clickable(enabled = interactive, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .semantics {
                    selected = isActive
                    contentDescription = seekLabel
                },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val displayText =
            if (isActive && line.words.isNotEmpty()) {
                buildKaraokeAnnotatedLine(
                    words = line.words,
                    activeWordIndex = activeWordIndex,
                    effectivePositionMs = effectivePositionMs,
                    nextLineTimestampMs = nextLineTimestampMs,
                    activeColor = activeColor,
                    upcomingColor = inactiveColor,
                )
            } else {
                AnnotatedString(line.text.ifBlank { "♪" })
            }

        Text(
            text = displayText,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            color = if (isActive) activeColor else inactiveColor,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, HALF_PIVOT)
                    },
        )
    }
}

private fun buildKaraokeAnnotatedLine(
    words: List<LyricWord>,
    activeWordIndex: Int,
    effectivePositionMs: Long,
    nextLineTimestampMs: Long?,
    activeColor: Color,
    upcomingColor: Color,
): AnnotatedString =
    buildAnnotatedString {
        words.forEachIndexed { idx, word ->
            val color =
                when {
                    idx < activeWordIndex -> activeColor
                    idx > activeWordIndex -> upcomingColor
                    else -> activeColor
                }
            if (idx == activeWordIndex) {
                val wordStart = word.timestampMs
                val fallbackEnd = wordStart + DEFAULT_WORD_SWEEP_MS
                val wordEnd = words.getOrNull(idx + 1)?.timestampMs ?: nextLineTimestampMs ?: fallbackEnd
                val duration = (wordEnd - wordStart).coerceAtLeast(1L)
                val sweepFraction = ((effectivePositionMs - wordStart).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                val splitAt = (word.text.length * sweepFraction).roundToInt().coerceIn(0, word.text.length)
                val sweptPart = word.text.substring(0, splitAt)
                val remainingPart = word.text.substring(splitAt)
                if (sweptPart.isNotEmpty()) {
                    pushStyle(SpanStyle(color = activeColor, fontWeight = FontWeight.ExtraBold))
                    append(sweptPart)
                    pop()
                }
                if (remainingPart.isNotEmpty()) {
                    pushStyle(SpanStyle(color = upcomingColor, fontWeight = FontWeight.Bold))
                    append(remainingPart)
                    pop()
                }
            } else {
                pushStyle(SpanStyle(color = color))
                append(word.text)
                pop()
            }
        }
    }

@Composable
private fun UnsynchronizedLyricsList(
    lines: List<String>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "unsynced_notice") {
            Text(
                text = stringResource(R.string.lyrics_unsynced_notice),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(items = lines) { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun LyricsUnavailableState(
    isSearchingOnline: Boolean,
    interactive: Boolean,
    onImportClick: () -> Unit,
    onSearchOnline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.Lyrics,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.lyrics_unavailable_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.lyrics_unavailable_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(onClick = onImportClick, enabled = interactive) {
                Text(text = stringResource(R.string.lyrics_import_lrc))
            }
            OutlinedButton(onClick = onSearchOnline, enabled = interactive && !isSearchingOnline) {
                Text(
                    text =
                        stringResource(
                            if (isSearchingOnline) R.string.lyrics_searching_online else R.string.lyrics_search_online,
                        ),
                )
            }
        }
    }
}

private fun TrackLyrics.sourceOrNull(): LyricsSource? =
    when (this) {
        is TrackLyrics.Synchronized -> source
        is TrackLyrics.Unsynchronized -> source
        TrackLyrics.Unavailable -> null
    }

private fun LyricsSource.labelRes(): Int =
    when (this) {
        LyricsSource.EMBEDDED_SYNCED -> R.string.lyrics_source_embedded_synced
        LyricsSource.EMBEDDED_UNSYNCED -> R.string.lyrics_source_embedded_unsynced
        LyricsSource.SIDECAR_LRC -> R.string.lyrics_source_sidecar
        LyricsSource.IMPORTED_LRC -> R.string.lyrics_source_imported
        LyricsSource.REMOTE_LRCLIB -> R.string.lyrics_source_lrclib
    }

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large Font", fontScale = 2.0f)
@Composable
private fun LyricsPanelPreview() {
    val sampleLyrics =
        TrackLyrics.Synchronized(
            source = LyricsSource.SIDECAR_LRC,
            lines =
                listOf(
                    LyricLine(timestampMs = 1_000L, text = "First glowing line"),
                    LyricLine(
                        timestampMs = 5_000L,
                        text = "Word sweep karaoke line",
                        words =
                            listOf(
                                LyricWord(5_000L, "Word "),
                                LyricWord(5_400L, "sweep "),
                                LyricWord(5_900L, "karaoke line"),
                            ),
                    ),
                    LyricLine(timestampMs = 9_000L, text = "Upcoming verse line"),
                ),
        )
    val seekFlow = MutableStateFlow(SeekUiState(positionMs = 5_600L, durationMs = 180_000L))
    SoulPlayTheme {
        Surface {
            LyricsPanel(
                lyricsState = LyricsUiState(trackId = 1L, lyrics = sampleLyrics),
                seekFlow = seekFlow,
                interactive = true,
                onSeekToTimestamp = {},
                onImportLrcText = {},
                onSearchOnline = {},
                onClearCachedLyrics = {},
            )
        }
    }
}
