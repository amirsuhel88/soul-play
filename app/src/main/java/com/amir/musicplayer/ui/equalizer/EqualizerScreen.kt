package com.amir.musicplayer.ui.equalizer

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.R
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import kotlin.math.roundToInt

private const val COMPACT_BAND_COUNT_THRESHOLD = 6
private val BAND_COLUMN_MIN_WIDTH = 56.dp
private val BAND_SLIDER_HEIGHT = 148.dp
private val RESPONSE_CURVE_HEIGHT = 52.dp
private const val CURVE_FILL_ALPHA = 0.2f
private const val CURVE_GUIDE_ALPHA = 0.25f
private const val VERTICAL_ROTATION_DEG = -90f
private const val HALF_DIVISOR = 2f

/** Stateful route for the multi-band Equalizer screen. */
@Composable
fun EqualizerRoute(
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EqualizerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    EqualizerScreen(
        uiState = uiState,
        bottomContentPadding = bottomContentPadding,
        onBack = onBack,
        onEffectsEnabledChanged = viewModel::onEffectsEnabledChanged,
        onBandLevelChanged = viewModel::onBandLevelChanged,
        onResetFlat = viewModel::onResetFlat,
        modifier = modifier,
    )
}

/**
 * Interactive multi-band Equalizer screen with real-time dB gain controls clamped to DSP bounds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    uiState: EqualizerUiState,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onEffectsEnabledChanged: (Boolean) -> Unit,
    onBandLevelChanged: (Int, Int) -> Unit,
    onResetFlat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            EqualizerTopBar(
                onBack = onBack,
                onResetFlat = onResetFlat,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "eq_master_toggle") {
                EqualizerMasterCard(
                    uiState = uiState,
                    onEffectsEnabledChanged = onEffectsEnabledChanged,
                )
            }
            item(key = "eq_bands_card") {
                EqualizerBandsCard(
                    uiState = uiState,
                    onBandLevelChanged = onBandLevelChanged,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EqualizerTopBar(
    onBack: () -> Unit,
    onResetFlat: () -> Unit,
) {
    TopAppBar(
        title = { Text(text = stringResource(R.string.equalizer_title)) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.navigate_back_cd),
                )
            }
        },
        actions = {
            TextButton(onClick = onResetFlat) {
                Icon(imageVector = Icons.Rounded.RestartAlt, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = stringResource(R.string.equalizer_reset_flat))
            }
        },
    )
}

@Composable
private fun EqualizerMasterCard(
    uiState: EqualizerUiState,
    onEffectsEnabledChanged: (Boolean) -> Unit,
) {
    val statusText =
        when {
            !uiState.isEqualizerSupported -> stringResource(R.string.equalizer_status_unsupported)
            uiState.isSessionAttached -> stringResource(R.string.equalizer_status_attached)
            else -> stringResource(R.string.equalizer_status_waiting)
        }
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.equalizer_master_toggle_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = uiState.isEffectsEnabled,
                onCheckedChange = onEffectsEnabledChanged,
                enabled = uiState.isEqualizerSupported,
            )
        }
    }
}

@Composable
private fun EqualizerBandsCard(
    uiState: EqualizerUiState,
    onBandLevelChanged: (Int, Int) -> Unit,
) {
    val controlsEnabled = uiState.isEffectsEnabled && uiState.isEqualizerSupported
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.equalizer_bands_title, uiState.bands.size),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text =
                        stringResource(
                            R.string.equalizer_range_label,
                            formatDecibels(uiState.minBandLevelMb),
                            formatDecibels(uiState.maxBandLevelMb),
                        ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (uiState.bands.isNotEmpty()) {
                EqualizerResponseCurve(
                    bands = uiState.bands,
                    minBandLevelMb = uiState.minBandLevelMb,
                    maxBandLevelMb = uiState.maxBandLevelMb,
                    enabled = controlsEnabled,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(RESPONSE_CURVE_HEIGHT),
                )
                EqualizerSlidersRow(
                    bands = uiState.bands,
                    minBandLevelMb = uiState.minBandLevelMb,
                    maxBandLevelMb = uiState.maxBandLevelMb,
                    enabled = controlsEnabled,
                    onBandLevelChanged = onBandLevelChanged,
                )
            }
        }
    }
}

@Composable
private fun EqualizerResponseCurve(
    bands: List<EqualizerBandUi>,
    minBandLevelMb: Int,
    maxBandLevelMb: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val lineColor =
        if (enabled) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        }
    val guideColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = CURVE_GUIDE_ALPHA)

    Canvas(modifier = modifier) {
        val midY = size.height / HALF_DIVISOR
        drawLine(
            color = guideColor,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx(),
        )
        if (bands.isEmpty()) return@Canvas

        val (linePath, fillPath) =
            buildEqualizerCurvePaths(
                bands = bands,
                minBandLevelMb = minBandLevelMb,
                maxBandLevelMb = maxBandLevelMb,
                width = size.width,
                height = size.height,
            )

        drawPath(
            path = fillPath,
            brush =
                Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = CURVE_FILL_ALPHA), lineColor.copy(alpha = 0f)),
                ),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

private fun buildEqualizerCurvePaths(
    bands: List<EqualizerBandUi>,
    minBandLevelMb: Int,
    maxBandLevelMb: Int,
    width: Float,
    height: Float,
): Pair<Path, Path> {
    val range = (maxBandLevelMb - minBandLevelMb).coerceAtLeast(1).toFloat()
    val points =
        bands.mapIndexed { index, band ->
            val x =
                if (bands.size == 1) {
                    width / HALF_DIVISOR
                } else {
                    index.toFloat() / (bands.size - 1) * width
                }
            val normalized = ((band.levelMb - minBandLevelMb) / range).coerceIn(0f, 1f)
            Offset(x, height * (1f - normalized))
        }
    val linePath = Path()
    val fillPath = Path()
    points.forEachIndexed { index, point ->
        if (index == 0) {
            linePath.moveTo(point.x, point.y)
            fillPath.moveTo(point.x, height)
            fillPath.lineTo(point.x, point.y)
        } else {
            val prev = points[index - 1]
            val controlX = (prev.x + point.x) / HALF_DIVISOR
            linePath.cubicTo(controlX, prev.y, controlX, point.y, point.x, point.y)
            fillPath.cubicTo(controlX, prev.y, controlX, point.y, point.x, point.y)
        }
    }
    points.lastOrNull()?.let { last ->
        fillPath.lineTo(last.x, height)
        fillPath.close()
    }
    return linePath to fillPath
}

@Composable
private fun EqualizerSlidersRow(
    bands: List<EqualizerBandUi>,
    minBandLevelMb: Int,
    maxBandLevelMb: Int,
    enabled: Boolean,
    onBandLevelChanged: (Int, Int) -> Unit,
) {
    val useScroll = bands.size >= COMPACT_BAND_COUNT_THRESHOLD
    val rowModifier =
        if (useScroll) {
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        } else {
            Modifier.fillMaxWidth()
        }
    Row(
        modifier = rowModifier,
        horizontalArrangement = if (useScroll) Arrangement.spacedBy(8.dp) else Arrangement.SpaceEvenly,
    ) {
        bands.forEach { band ->
            val columnModifier =
                if (useScroll) {
                    Modifier.width(BAND_COLUMN_MIN_WIDTH)
                } else {
                    Modifier.weight(1f)
                }
            EqualizerBandColumn(
                band = band,
                minBandLevelMb = minBandLevelMb,
                maxBandLevelMb = maxBandLevelMb,
                enabled = enabled,
                onLevelChanged = { levelMb -> onBandLevelChanged(band.index, levelMb) },
                modifier = columnModifier,
            )
        }
    }
}

@Composable
private fun EqualizerBandColumn(
    band: EqualizerBandUi,
    minBandLevelMb: Int,
    maxBandLevelMb: Int,
    enabled: Boolean,
    onLevelChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sliderLabel = stringResource(R.string.equalizer_band_slider_cd, band.frequencyLabel)
    val dbStateDesc = formatDecibels(band.levelMb)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = band.levelDbText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        VerticalBandSlider(
            value = band.levelMb.toFloat(),
            valueRange = minBandLevelMb.toFloat()..maxBandLevelMb.toFloat(),
            enabled = enabled,
            onValueChange = { raw -> onLevelChanged(raw.roundToInt()) },
            modifier =
                Modifier
                    .height(BAND_SLIDER_HEIGHT)
                    .semantics {
                        contentDescription = sliderLabel
                        stateDescription = dbStateDesc
                    },
        )
        Text(
            text = band.frequencyLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun VerticalBandSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        modifier = modifier,
        content = {
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                enabled = enabled,
                colors =
                    SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                modifier =
                    Modifier.graphicsLayer {
                        rotationZ = VERTICAL_ROTATION_DEG
                        transformOrigin = TransformOrigin(0f, 0f)
                    },
            )
        },
    ) { measurables, constraints ->
        val rotatedConstraints =
            Constraints(
                minWidth = constraints.minHeight,
                maxWidth = constraints.maxHeight,
                minHeight = constraints.minWidth,
                maxHeight = constraints.maxWidth,
            )
        val placeable = measurables.first().measure(rotatedConstraints)
        layout(width = placeable.height, height = placeable.width) {
            placeable.place(x = 0, y = placeable.width)
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large Font", fontScale = 2.0f)
@Composable
private fun EqualizerScreenPreview() {
    SoulPlayTheme {
        EqualizerScreen(
            uiState =
                EqualizerUiState(
                    isEffectsEnabled = true,
                    isSessionAttached = true,
                    bands =
                        listOf(
                            EqualizerBandUi(0, 60, "60 Hz", 400, "+4.0"),
                            EqualizerBandUi(1, 230, "230 Hz", 150, "+1.5"),
                            EqualizerBandUi(2, 910, "910 Hz", -100, "-1.0"),
                            EqualizerBandUi(3, 3_600, "3.6 kHz", 300, "+3.0"),
                            EqualizerBandUi(4, 14_000, "14 kHz", 500, "+5.0"),
                        ),
                ),
            bottomContentPadding = 0.dp,
            onBack = {},
            onEffectsEnabledChanged = {},
            onBandLevelChanged = { _, _ -> },
            onResetFlat = {},
        )
    }
}
