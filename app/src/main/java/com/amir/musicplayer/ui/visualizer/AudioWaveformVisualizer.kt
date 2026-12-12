package com.amir.musicplayer.ui.visualizer

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.R
import com.amir.musicplayer.ui.nowplaying.SeekUiState
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private val VISUALIZER_HEIGHT = 88.dp
private const val NANOS_PER_SECOND = 1_000_000_000f
private const val SMOOTHING_ATTACK = 0.24f
private const val IDLE_DECAY_TARGET = 0.04f
private const val IDLE_SETTLE_EPSILON = 0.002f
private const val UNPLAYED_ALPHA = 0.26f
private const val MIRROR_AMPLITUDE_RATIO = 0.35f
private const val SCRUB_LINE_WIDTH_PX = 3f
private const val SCRUB_TOP_RATIO = 0.12f
private const val SCRUB_BOTTOM_RATIO = 0.88f
private const val WAVE_BASELINE_RATIO = 0.62f
private const val MAX_WAVE_AMPLITUDE_RATIO = 0.44f
private const val MAX_MIRROR_DEPTH_RATIO = 0.28f
private const val BEZIER_MIDPOINT = 0.5f

/**
 * Custom Compose `Canvas` audio waveform visualizer rendering 64-band FFT magnitudes as smooth
 * cubic Bezier curves with a vertical `primary` -> `tertiary` gradient and drag-to-seek input.
 */
@Composable
fun AudioWaveformVisualizer(
    seekFlow: StateFlow<SeekUiState>,
    isPlaying: Boolean,
    trackSeed: Long,
    interactive: Boolean,
    readSpectrumBands: (FloatArray) -> Boolean,
    onSeekFinished: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val seek by seekFlow.collectAsStateWithLifecycle()
    val hasDuration = seek.durationMs > 0L
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val displayBands = remember { FloatArray(VISUALIZER_BAND_COUNT) { IDLE_DECAY_TARGET } }
    val frameTickNanos =
        rememberVisualizerFrameTick(
            isPlaying = isPlaying,
            trackSeed = trackSeed,
            readSpectrumBands = readSpectrumBands,
            displayBands = displayBands,
        )

    val upperPath = remember { Path() }
    val lowerPath = remember { Path() }
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val cdText = stringResource(R.string.visualizer_seek_cd)
    val displayedFraction = if (isDragging && hasDuration) dragFraction else seek.fraction

    val gestureModifier =
        Modifier.waveformSeekGesture(
            enabled = interactive && hasDuration,
            onDragStart = { fraction ->
                isDragging = true
                dragFraction = fraction
            },
            onDragUpdate = { fraction -> dragFraction = fraction },
            onDragFinish = {
                onSeekFinished(dragFraction)
                isDragging = false
            },
            onDragCancel = { isDragging = false },
            onTapSeek = onSeekFinished,
        )

    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(VISUALIZER_HEIGHT)
                .then(gestureModifier)
                .semantics { contentDescription = cdText },
    ) {
        // Read frame state inside draw scope so 60/120fps frames skip recomposition entirely.
        @Suppress("UNUSED_EXPRESSION")
        frameTickNanos

        buildCubicWaveformPaths(
            bands = displayBands,
            width = size.width,
            height = size.height,
            upperPath = upperPath,
            lowerPath = lowerPath,
        )

        drawWaveformSplit(
            upperPath = upperPath,
            lowerPath = lowerPath,
            splitX = size.width * displayedFraction.coerceIn(0f, 1f),
            primaryColor = primaryColor,
            tertiaryColor = tertiaryColor,
        )
    }
}

@Composable
private fun rememberVisualizerFrameTick(
    isPlaying: Boolean,
    trackSeed: Long,
    readSpectrumBands: (FloatArray) -> Boolean,
    displayBands: FloatArray,
): Long {
    val targetBands = remember { FloatArray(VISUALIZER_BAND_COUNT) { IDLE_DECAY_TARGET } }
    var frameTickNanos by remember { mutableLongStateOf(0L) }
    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentTrackSeed by rememberUpdatedState(trackSeed)
    val currentReadBands by rememberUpdatedState(readSpectrumBands)

    LaunchedEffect(isPlaying, trackSeed) {
        val startNanos = withFrameNanos { it }
        var settled = false
        while (!settled) {
            withFrameNanos { nowNanos ->
                val elapsedSec = (nowNanos - startNanos) / NANOS_PER_SECOND
                val hasLivePcm = currentIsPlaying && currentReadBands(targetBands)
                if (!hasLivePcm) {
                    if (currentIsPlaying) {
                        FftEngine.synthesizeFallbackBands(
                            timeSec = elapsedSec,
                            trackSeed = currentTrackSeed,
                            outBands = targetBands,
                        )
                    } else {
                        targetBands.fill(IDLE_DECAY_TARGET)
                    }
                }
                var maxDelta = 0f
                for (i in 0 until VISUALIZER_BAND_COUNT) {
                    val delta = (targetBands[i] - displayBands[i]) * SMOOTHING_ATTACK
                    displayBands[i] += delta
                    maxDelta = maxOf(maxDelta, kotlin.math.abs(delta))
                }
                frameTickNanos = nowNanos
                if (!currentIsPlaying && maxDelta < IDLE_SETTLE_EPSILON) {
                    settled = true
                }
            }
        }
    }
    return frameTickNanos
}

private fun Modifier.waveformSeekGesture(
    enabled: Boolean,
    onDragStart: (Float) -> Unit,
    onDragUpdate: (Float) -> Unit,
    onDragFinish: () -> Unit,
    onDragCancel: () -> Unit,
    onTapSeek: (Float) -> Unit,
): Modifier {
    if (!enabled) return this
    return this
        .pointerInput(Unit) {
            detectTapGestures { offset ->
                onTapSeek((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
            }
        }.pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { offset ->
                    onDragStart((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    onDragUpdate((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                },
                onDragEnd = onDragFinish,
                onDragCancel = onDragCancel,
            )
        }
}

private fun DrawScope.drawWaveformSplit(
    upperPath: Path,
    lowerPath: Path,
    splitX: Float,
    primaryColor: Color,
    tertiaryColor: Color,
) {
    val activeBrush =
        Brush.verticalGradient(
            colors = listOf(primaryColor, tertiaryColor),
            startY = 0f,
            endY = size.height,
        )
    val inactiveBrush =
        Brush.verticalGradient(
            colors =
                listOf(
                    primaryColor.copy(alpha = UNPLAYED_ALPHA),
                    tertiaryColor.copy(alpha = UNPLAYED_ALPHA),
                ),
            startY = 0f,
            endY = size.height,
        )
    if (splitX > 0f) {
        clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
            drawPath(path = upperPath, brush = activeBrush)
            drawPath(path = lowerPath, brush = activeBrush, alpha = MIRROR_AMPLITUDE_RATIO)
        }
    }
    if (splitX < size.width) {
        clipRect(left = splitX, top = 0f, right = size.width, bottom = size.height) {
            drawPath(path = upperPath, brush = inactiveBrush)
            drawPath(path = lowerPath, brush = inactiveBrush, alpha = MIRROR_AMPLITUDE_RATIO)
        }
    }
    drawLine(
        color = primaryColor,
        start = Offset(splitX, size.height * SCRUB_TOP_RATIO),
        end = Offset(splitX, size.height * SCRUB_BOTTOM_RATIO),
        strokeWidth = SCRUB_LINE_WIDTH_PX,
    )
}

private fun buildCubicWaveformPaths(
    bands: FloatArray,
    width: Float,
    height: Float,
    upperPath: Path,
    lowerPath: Path,
) {
    upperPath.reset()
    lowerPath.reset()
    if (width <= 0f || height <= 0f || bands.isEmpty()) return

    val baselineY = height * WAVE_BASELINE_RATIO
    val maxUp = height * MAX_WAVE_AMPLITUDE_RATIO
    val maxDown = height * MAX_MIRROR_DEPTH_RATIO
    val stepX = width / (bands.size - 1).coerceAtLeast(1)

    upperPath.moveTo(0f, baselineY)
    lowerPath.moveTo(0f, baselineY)

    var prevX = 0f
    var prevUpY = baselineY - bands[0] * maxUp
    var prevDownY = baselineY + bands[0] * maxDown
    upperPath.lineTo(prevX, prevUpY)
    lowerPath.lineTo(prevX, prevDownY)

    for (i in 1 until bands.size) {
        val x = i * stepX
        val upY = baselineY - bands[i] * maxUp
        val downY = baselineY + bands[i] * maxDown
        val midX = (prevX + x) * BEZIER_MIDPOINT

        upperPath.cubicTo(x1 = midX, y1 = prevUpY, x2 = midX, y2 = upY, x3 = x, y3 = upY)
        lowerPath.cubicTo(x1 = midX, y1 = prevDownY, x2 = midX, y2 = downY, x3 = x, y3 = downY)
        prevX = x
        prevUpY = upY
        prevDownY = downY
    }

    upperPath.lineTo(width, baselineY)
    upperPath.close()
    lowerPath.lineTo(width, baselineY)
    lowerPath.close()
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large Font", fontScale = 2.0f)
@Composable
private fun AudioWaveformVisualizerPreview() {
    SoulPlayTheme {
        val previewSeek =
            remember {
                MutableStateFlow(
                    SeekUiState(
                        positionMs = 72_000L,
                        durationMs = 220_000L,
                        positionText = "1:12",
                        durationText = "3:40",
                    ),
                )
            }
        AudioWaveformVisualizer(
            seekFlow = previewSeek,
            isPlaying = true,
            trackSeed = 42L,
            interactive = false,
            readSpectrumBands = { false },
            onSeekFinished = {},
        )
    }
}
