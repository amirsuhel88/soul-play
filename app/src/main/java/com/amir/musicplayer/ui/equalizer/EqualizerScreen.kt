package com.amir.musicplayer.ui.equalizer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.audiofx.AudioEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.amir.musicplayer.domain.model.MAX_EFFECT_STRENGTH
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val COMPACT_BAND_COUNT_THRESHOLD = 6
private val BAND_COLUMN_MIN_WIDTH = 56.dp
private val BAND_SLIDER_HEIGHT = 148.dp
private val RESPONSE_CURVE_HEIGHT = 52.dp
private const val CURVE_FILL_ALPHA = 0.2f
private const val CURVE_GUIDE_ALPHA = 0.25f
private const val VERTICAL_ROTATION_DEG = -90f
private const val HALF_DIVISOR = 2f

/**
 * Grouped callbacks for the Equalizer and DSP audio effects controls.
 */
@Immutable
data class EqualizerCallbacks(
    val onEffectsEnabledChanged: (Boolean) -> Unit = {},
    val onEqualizerEnabledChanged: (Boolean) -> Unit = {},
    val onBandLevelChanged: (Int, Int) -> Unit = { _, _ -> },
    val onBassBoostEnabledChanged: (Boolean) -> Unit = {},
    val onBassBoostStrengthChanged: (Int) -> Unit = {},
    val onVirtualizerEnabledChanged: (Boolean) -> Unit = {},
    val onVirtualizerStrengthChanged: (Int) -> Unit = {},
    val onLoudnessEnabledChanged: (Boolean) -> Unit = {},
    val onLoudnessGainChanged: (Int) -> Unit = {},
    val onSystemPresetSelected: (Int) -> Unit = {},
    val onCustomPresetSelected: (String) -> Unit = {},
    val onSaveCustomPreset: (String) -> Unit = {},
    val onDeleteCustomPreset: (String) -> Unit = {},
    val onResetFlat: () -> Unit = {},
)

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
        callbacks =
            EqualizerCallbacks(
                onEffectsEnabledChanged = viewModel::onEffectsEnabledChanged,
                onEqualizerEnabledChanged = viewModel::onEqualizerEnabledChanged,
                onBandLevelChanged = viewModel::onBandLevelChanged,
                onBassBoostEnabledChanged = viewModel::onBassBoostEnabledChanged,
                onBassBoostStrengthChanged = viewModel::onBassBoostStrengthChanged,
                onVirtualizerEnabledChanged = viewModel::onVirtualizerEnabledChanged,
                onVirtualizerStrengthChanged = viewModel::onVirtualizerStrengthChanged,
                onLoudnessEnabledChanged = viewModel::onLoudnessEnabledChanged,
                onLoudnessGainChanged = viewModel::onLoudnessGainChanged,
                onSystemPresetSelected = viewModel::onSystemPresetSelected,
                onCustomPresetSelected = viewModel::onCustomPresetSelected,
                onSaveCustomPreset = viewModel::onSaveCustomPreset,
                onDeleteCustomPreset = viewModel::onDeleteCustomPreset,
                onResetFlat = viewModel::onResetFlat,
            ),
        modifier = modifier,
    )
}

/**
 * Interactive multi-band Equalizer screen with real-time dB gain controls, auxiliary DSP effects,
 * presets, and system equalizer delegation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    uiState: EqualizerUiState,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    callbacks: EqualizerCallbacks,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    var showSavePresetDialog by remember { mutableStateOf(false) }
    val systemEqLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    if (showSavePresetDialog) {
        SavePresetDialog(
            onConfirm = { name ->
                callbacks.onSaveCustomPreset(name)
                showSavePresetDialog = false
            },
            onDismiss = { showSavePresetDialog = false },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { EqualizerTopBar(onBack = onBack, onResetFlat = callbacks.onResetFlat) },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        EqualizerLazyContent(
            uiState = uiState,
            callbacks = callbacks,
            onOpenSavePreset = { showSavePresetDialog = true },
            onOpenSystemEqualizer = {
                val launched = launchSystemEqualizer(context, uiState.audioSessionId, systemEqLauncher::launch)
                if (!launched) {
                    scope.launch {
                        snackbarHostState.showSnackbar(resources.getString(R.string.equalizer_system_unavailable))
                    }
                }
            },
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding + 24.dp,
                ),
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        )
    }
}

@Composable
private fun EqualizerLazyContent(
    uiState: EqualizerUiState,
    callbacks: EqualizerCallbacks,
    onOpenSavePreset: () -> Unit,
    onOpenSystemEqualizer: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "eq_master_toggle") {
            EqualizerMasterCard(
                uiState = uiState,
                onEffectsEnabledChanged = callbacks.onEffectsEnabledChanged,
            )
        }
        item(key = "eq_presets_card") {
            EqualizerPresetsCard(
                presets = uiState.presets,
                onSystemPresetSelected = callbacks.onSystemPresetSelected,
                onCustomPresetSelected = callbacks.onCustomPresetSelected,
                onDeleteCustomPreset = callbacks.onDeleteCustomPreset,
                onOpenSavePreset = onOpenSavePreset,
            )
        }
        item(key = "eq_bands_card") {
            EqualizerBandsCard(
                uiState = uiState,
                onEqualizerEnabledChanged = callbacks.onEqualizerEnabledChanged,
                onBandLevelChanged = callbacks.onBandLevelChanged,
            )
        }
        item(key = "eq_effects_pipeline") {
            AudioEffectsPipelineCard(
                uiState = uiState,
                callbacks = callbacks,
            )
        }
        item(key = "eq_system_panel") {
            SystemEqualizerCard(onOpenSystemEqualizer = onOpenSystemEqualizer)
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
    onEqualizerEnabledChanged: (Boolean) -> Unit,
    onBandLevelChanged: (Int, Int) -> Unit,
) {
    val controlsEnabled = uiState.isEffectsEnabled && uiState.isEqualizerEnabled && uiState.isEqualizerSupported
    val bandsToggleCd = stringResource(R.string.equalizer_bands_toggle_cd)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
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
                Switch(
                    checked = uiState.isEqualizerEnabled,
                    onCheckedChange = onEqualizerEnabledChanged,
                    enabled = uiState.isEffectsEnabled && uiState.isEqualizerSupported,
                    modifier = Modifier.semantics { contentDescription = bandsToggleCd },
                )
            }
            if (uiState.bands.isNotEmpty()) {
                EqualizerResponseCurve(
                    bands = uiState.bands,
                    minBandLevelMb = uiState.minBandLevelMb,
                    maxBandLevelMb = uiState.maxBandLevelMb,
                    enabled = controlsEnabled,
                    modifier = Modifier.fillMaxWidth().height(RESPONSE_CURVE_HEIGHT),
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
private fun AudioEffectsPipelineCard(
    uiState: EqualizerUiState,
    callbacks: EqualizerCallbacks,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.equalizer_effects_section_title),
                style = MaterialTheme.typography.titleMedium,
            )
            AudioEffectControlRow(
                title = stringResource(R.string.equalizer_bass_boost_title),
                subtitle = stringResource(R.string.equalizer_bass_boost_desc),
                valueText = uiState.bassBoostPercentLabel,
                checked = uiState.bassBoostEnabled,
                supported = uiState.bassBoostSupported,
                masterEnabled = uiState.isEffectsEnabled,
                value = uiState.bassBoostStrength.toFloat(),
                valueRange = 0f..MAX_EFFECT_STRENGTH.toFloat(),
                onCheckedChange = callbacks.onBassBoostEnabledChanged,
                onValueChange = { callbacks.onBassBoostStrengthChanged(it.roundToInt()) },
            )
            HorizontalDivider()
            AudioEffectControlRow(
                title = stringResource(R.string.equalizer_virtualizer_title),
                subtitle = stringResource(R.string.equalizer_virtualizer_desc),
                valueText = uiState.virtualizerPercentLabel,
                checked = uiState.virtualizerEnabled,
                supported = uiState.virtualizerSupported,
                masterEnabled = uiState.isEffectsEnabled,
                value = uiState.virtualizerStrength.toFloat(),
                valueRange = 0f..MAX_EFFECT_STRENGTH.toFloat(),
                onCheckedChange = callbacks.onVirtualizerEnabledChanged,
                onValueChange = { callbacks.onVirtualizerStrengthChanged(it.roundToInt()) },
            )
            HorizontalDivider()
            AudioEffectControlRow(
                title = stringResource(R.string.equalizer_loudness_title),
                subtitle = stringResource(R.string.equalizer_loudness_desc),
                valueText = uiState.loudnessDbLabel,
                checked = uiState.loudnessEnabled,
                supported = uiState.loudnessSupported,
                masterEnabled = uiState.isEffectsEnabled,
                value = uiState.loudnessGainMb.toFloat(),
                valueRange = 0f..uiState.maxLoudnessGainMb.toFloat(),
                onCheckedChange = callbacks.onLoudnessEnabledChanged,
                onValueChange = { callbacks.onLoudnessGainChanged(it.roundToInt()) },
            )
        }
    }
}

@Composable
private fun AudioEffectControlRow(
    title: String,
    subtitle: String,
    valueText: String,
    checked: Boolean,
    supported: Boolean,
    masterEnabled: Boolean,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onCheckedChange: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit,
) {
    val toggleCd = stringResource(R.string.equalizer_effect_toggle_cd, title)
    val sliderCd = stringResource(R.string.equalizer_effect_slider_cd, title)
    val effectiveSubtitle =
        if (supported) subtitle else stringResource(R.string.equalizer_effect_unsupported)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = effectiveSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = masterEnabled && supported,
                modifier = Modifier.semantics { contentDescription = toggleCd },
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = masterEnabled && supported && checked,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = sliderCd
                        stateDescription = valueText
                    },
        )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EqualizerPresetsCard(
    presets: List<EqPresetChipUi>,
    onSystemPresetSelected: (Int) -> Unit,
    onCustomPresetSelected: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onOpenSavePreset: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.equalizer_presets_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(onClick = onOpenSavePreset) {
                    Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = stringResource(R.string.equalizer_save_preset))
                }
            }
            if (presets.isEmpty()) {
                Text(
                    text = stringResource(R.string.equalizer_presets_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    presets.forEach { preset ->
                        PresetChipItem(
                            preset = preset,
                            onSystemPresetSelected = onSystemPresetSelected,
                            onCustomPresetSelected = onCustomPresetSelected,
                            onDeleteCustomPreset = onDeleteCustomPreset,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetChipItem(
    preset: EqPresetChipUi,
    onSystemPresetSelected: (Int) -> Unit,
    onCustomPresetSelected: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
) {
    val deleteCd = stringResource(R.string.equalizer_delete_preset_cd, preset.label)
    FilterChip(
        selected = preset.selected,
        onClick = {
            if (preset.isCustom) {
                preset.customId?.let(onCustomPresetSelected)
            } else {
                preset.systemIndex?.let(onSystemPresetSelected)
            }
        },
        label = { Text(text = preset.label) },
        trailingIcon =
            if (preset.isCustom && preset.customId != null) {
                {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = deleteCd,
                        modifier =
                            Modifier
                                .size(18.dp)
                                .clickable(role = Role.Button) {
                                    onDeleteCustomPreset(preset.customId)
                                },
                    )
                }
            } else {
                null
            },
    )
}

@Composable
private fun SavePresetDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.equalizer_save_preset_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(text = stringResource(R.string.equalizer_save_preset_hint)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
            ) {
                Text(text = stringResource(R.string.equalizer_save_preset_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.equalizer_save_preset_cancel))
            }
        },
    )
}

@Composable
private fun SystemEqualizerCard(onOpenSystemEqualizer: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        ListItem(
            modifier = Modifier.clickable(role = Role.Button, onClick = onOpenSystemEqualizer),
            leadingContent = {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            headlineContent = { Text(text = stringResource(R.string.equalizer_system_title)) },
            supportingContent = { Text(text = stringResource(R.string.equalizer_system_desc)) },
            trailingContent = {
                Icon(imageVector = Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
            },
        )
    }
}

/** Builds an Android [AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL] delegation intent. */
internal fun buildSystemEqualizerIntent(
    packageName: String,
    audioSessionId: Int,
): Intent =
    Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        if (audioSessionId > 0) {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
        }
    }

private fun launchSystemEqualizer(
    context: Context,
    audioSessionId: Int,
    launcher: (Intent) -> Unit,
): Boolean {
    val intent = buildSystemEqualizerIntent(context.packageName, audioSessionId)
    val resolved = intent.resolveActivity(context.packageManager) != null
    return if (!resolved) {
        false
    } else {
        try {
            launcher(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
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
            callbacks = EqualizerCallbacks(),
        )
    }
}
