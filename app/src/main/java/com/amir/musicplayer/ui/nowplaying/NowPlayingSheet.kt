package com.amir.musicplayer.ui.nowplaying

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.R
import com.amir.musicplayer.ui.navigation.AppLayout
import com.amir.musicplayer.ui.navigation.rememberAppLayout
import com.amir.musicplayer.ui.visualizer.AudioWaveformVisualizer
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val MINI_PLAYER_HEIGHT = 64.dp
private val SHEET_EXPANDED_RADIUS = 28.dp
private const val STATUS_BAR_SWITCH_FRACTION = 0.6f
private const val CROSSFADE_MIDPOINT = 0.5f
private const val LUMINANCE_LIGHT_THRESHOLD = 0.5f
private const val TWO_COLUMN_ART_WEIGHT = 0.95f
private const val TWO_COLUMN_CONTROLS_WEIGHT = 1.05f

internal class NowPlayingActions(
    val onExpand: () -> Unit,
    val onCollapse: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeekFinished: (Float) -> Unit,
    val onToggleFavorite: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeatMode: () -> Unit,
    val onSelectQueueTrack: (Int) -> Unit,
    val onMoveQueueItem: (Int, Int) -> Unit,
    val onRemoveQueueItem: (Int) -> Unit,
    val onReshuffleQueue: () -> Unit,
    val readSpectrumBands: (FloatArray) -> Boolean,
    val onOpenSettings: () -> Unit,
    val onOpenEqualizer: () -> Unit,
    val onShowPlaceholderMessage: (Int) -> Unit,
)

/**
 * Persistent bottom mini-player and expandable full-screen Now Playing sheet driven by a single
 * drag fraction so mini and expanded layouts morph continuously without cross-fading two screens.
 */
@Composable
fun NowPlayingSheet(
    onOpenSettings: () -> Unit,
    onShowPlaceholderMessage: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onOpenEqualizer: () -> Unit = {},
    openNowPlayingSignal: Int = 0,
    onOpenNowPlayingHandled: () -> Unit = {},
    viewModel: NowPlayingViewModel = hiltViewModel(),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    if (!ui.hasTrack) return

    val appLayout = rememberAppLayout()
    val density = LocalDensity.current
    var wasExpanded by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val heightPx = with(density) { maxHeight.toPx() }
        val miniPx = with(density) { MINI_PLAYER_HEIGHT.toPx() }
        val navBarPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        val collapsedOffset = (heightPx - miniPx - navBarPx).coerceAtLeast(1f)
        val state =
            rememberSheetDraggableState(wasExpanded = wasExpanded, collapsedOffset = collapsedOffset) {
                wasExpanded = it
            }
        val flingBehavior = rememberSheetFlingBehavior(state)
        val nestedScroll =
            remember(state) { createSheetNestedScrollConnection(state) }
        val fraction by remember(collapsedOffset) {
            derivedStateOf {
                val offset = state.offset.takeUnless { it.isNaN() } ?: collapsedOffset
                (1f - offset / collapsedOffset).coerceIn(0f, 1f)
            }
        }
        val actions =
            rememberNowPlayingActions(
                state = state,
                viewModel = viewModel,
                onOpenSettings = onOpenSettings,
                onOpenEqualizer = onOpenEqualizer,
                onShowPlaceholderMessage = onShowPlaceholderMessage,
            )

        BackHandler(enabled = state.currentValue == SheetValue.Expanded, onBack = actions.onCollapse)
        SheetStatusBarAppearance(fractionProvider = { fraction })

        LaunchedEffect(openNowPlayingSignal) {
            if (openNowPlayingSignal > 0) {
                animateSheetTo(state, SheetValue.Expanded)
                onOpenNowPlayingHandled()
            }
        }

        NowPlayingSheetSurface(
            state = state,
            ui = ui,
            seekFlow = viewModel.seek,
            appLayout = appLayout,
            collapsedOffset = collapsedOffset,
            sheetHeight = maxHeight,
            flingBehavior = flingBehavior,
            nestedScrollConnection = nestedScroll,
            fractionProvider = { fraction },
            actions = actions,
        )
    }
}

@Composable
private fun rememberNowPlayingActions(
    state: AnchoredDraggableState<SheetValue>,
    viewModel: NowPlayingViewModel,
    onOpenSettings: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onShowPlaceholderMessage: (Int) -> Unit,
): NowPlayingActions {
    val scope = rememberCoroutineScope()
    return NowPlayingActions(
        onExpand = { scope.launch { animateSheetTo(state, SheetValue.Expanded) } },
        onCollapse = { scope.launch { animateSheetTo(state, SheetValue.Collapsed) } },
        onPlayPause = viewModel::onPlayPause,
        onNext = viewModel::onNext,
        onPrevious = viewModel::onPrevious,
        onSeekFinished = viewModel::onSeekFinished,
        onToggleFavorite = viewModel::onToggleFavorite,
        onToggleShuffle = viewModel::onToggleShuffle,
        onCycleRepeatMode = viewModel::onCycleRepeatMode,
        onSelectQueueTrack = viewModel::onSelectQueueTrack,
        onMoveQueueItem = viewModel::onMoveQueueItem,
        onRemoveQueueItem = viewModel::onRemoveQueueItem,
        onReshuffleQueue = viewModel::onReshuffleQueue,
        readSpectrumBands = viewModel::readSpectrumBands,
        onOpenSettings = {
            scope.launch { animateSheetTo(state, SheetValue.Collapsed) }
            onOpenSettings()
        },
        onOpenEqualizer = {
            scope.launch { animateSheetTo(state, SheetValue.Collapsed) }
            onOpenEqualizer()
        },
        onShowPlaceholderMessage = onShowPlaceholderMessage,
    )
}

@Composable
private fun rememberSheetDraggableState(
    wasExpanded: Boolean,
    collapsedOffset: Float,
    onSettledExpandedChanged: (Boolean) -> Unit,
): AnchoredDraggableState<SheetValue> {
    val state =
        remember {
            AnchoredDraggableState(
                initialValue = if (wasExpanded) SheetValue.Expanded else SheetValue.Collapsed,
            )
        }
    SideEffect {
        state.updateAnchors(createSheetAnchors(collapsedOffset))
    }
    LaunchedEffect(state.settledValue) {
        onSettledExpandedChanged(state.settledValue == SheetValue.Expanded)
    }
    return state
}

@Composable
private fun NowPlayingSheetSurface(
    state: AnchoredDraggableState<SheetValue>,
    ui: NowPlayingUiState,
    seekFlow: StateFlow<SeekUiState>,
    appLayout: AppLayout,
    collapsedOffset: Float,
    sheetHeight: Dp,
    flingBehavior: TargetedFlingBehavior,
    nestedScrollConnection: NestedScrollConnection,
    fractionProvider: () -> Float,
    actions: NowPlayingActions,
) {
    val isCollapsed by remember { derivedStateOf { state.currentValue == SheetValue.Collapsed } }
    val cornerRadius = lerp(SHEET_EXPANDED_RADIUS, 0.dp, fractionProvider())
    val containerColor =
        lerp(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            fractionProvider(),
        )

    Surface(
        modifier =
            Modifier
                .offset {
                    val y = state.offset.takeUnless { it.isNaN() } ?: collapsedOffset
                    IntOffset(0, y.roundToInt())
                }.fillMaxWidth()
                .height(sheetHeight)
                .sheetAnchoredDraggable(state = state, flingBehavior = flingBehavior)
                .clickable(enabled = isCollapsed, onClick = actions.onExpand)
                .sheetAccessibilitySemantics(
                    isCollapsed = isCollapsed,
                    onExpand = actions.onExpand,
                    onCollapse = actions.onCollapse,
                ),
        color = containerColor,
        shape = RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius),
        tonalElevation = 4.dp,
    ) {
        NowPlayingSheetBody(
            ui = ui,
            seekFlow = seekFlow,
            appLayout = appLayout,
            nestedScrollConnection = nestedScrollConnection,
            fractionProvider = fractionProvider,
            actions = actions,
        )
    }
}

@Composable
private fun Modifier.sheetAccessibilitySemantics(
    isCollapsed: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
): Modifier {
    val expandLabel = stringResource(R.string.now_playing_expand_action)
    val collapseLabel = stringResource(R.string.now_playing_collapse_action)
    val expandedStateDesc = stringResource(R.string.now_playing_expanded_state)
    val collapsedStateDesc = stringResource(R.string.now_playing_collapsed_state)
    return semantics {
        stateDescription = if (isCollapsed) collapsedStateDesc else expandedStateDesc
        customActions =
            listOf(
                if (isCollapsed) {
                    CustomAccessibilityAction(expandLabel) {
                        onExpand()
                        true
                    }
                } else {
                    CustomAccessibilityAction(collapseLabel) {
                        onCollapse()
                        true
                    }
                },
            )
    }
}

@Composable
private fun NowPlayingSheetBody(
    ui: NowPlayingUiState,
    seekFlow: StateFlow<SeekUiState>,
    appLayout: AppLayout,
    nestedScrollConnection: NestedScrollConnection,
    fractionProvider: () -> Float,
    actions: NowPlayingActions,
) {
    val miniInteractive by remember { derivedStateOf { fractionProvider() < CROSSFADE_MIDPOINT } }
    val expandedInteractive by remember { derivedStateOf { fractionProvider() >= CROSSFADE_MIDPOINT } }
    var showQueue by rememberSaveable { mutableStateOf(false) }

    val topGradientColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val bottomGradientColor = MaterialTheme.colorScheme.surface

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors =
                            listOf(
                                topGradientColor.copy(alpha = fractionProvider()),
                                bottomGradientColor.copy(alpha = fractionProvider()),
                            ),
                    ),
                ),
    ) {
        if (!showQueue || appLayout.useTwoColumnNowPlaying) {
            MorphingArtwork(
                art = ui.art,
                fractionProvider = fractionProvider,
                twoColumnMode = appLayout.useTwoColumnNowPlaying,
            )
        }

        MiniPlayerControls(
            ui = ui,
            seekFlow = seekFlow,
            interactive = miniInteractive,
            onPlayPause = actions.onPlayPause,
            onNext = actions.onNext,
            modifier =
                Modifier.graphicsLayer {
                    alpha = (1f - fractionProvider() * 2f).coerceIn(0f, 1f)
                },
        )

        ExpandedPlayerSection(
            ui = ui,
            seekFlow = seekFlow,
            appLayout = appLayout,
            interactive = expandedInteractive,
            showQueue = showQueue,
            nestedScrollConnection = nestedScrollConnection,
            onToggleQueue = { showQueue = !showQueue },
            actions = actions,
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = ((fractionProvider() - CROSSFADE_MIDPOINT) * 2f).coerceIn(0f, 1f)
                    },
        )
    }
}

@Composable
private fun ExpandedPlayerSection(
    ui: NowPlayingUiState,
    seekFlow: StateFlow<SeekUiState>,
    appLayout: AppLayout,
    interactive: Boolean,
    showQueue: Boolean,
    nestedScrollConnection: NestedScrollConnection,
    onToggleQueue: () -> Unit,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .navigationBarsPadding(),
    ) {
        ExpandedPlayerTopBar(
            interactive = interactive,
            showQueue = showQueue,
            onCollapse = actions.onCollapse,
            onToggleQueue = onToggleQueue,
            onMoreClick = actions.onOpenSettings,
        )

        if (appLayout.useTwoColumnNowPlaying) {
            TwoColumnExpandedBody(
                ui = ui,
                seekFlow = seekFlow,
                interactive = interactive,
                showQueue = showQueue,
                nestedScrollConnection = nestedScrollConnection,
                actions = actions,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else if (showQueue) {
            QueuePanel(
                queue = ui.queue,
                activeIndex = ui.activeQueueIndex,
                shuffleEnabled = ui.shuffleEnabled,
                onSelectTrack = actions.onSelectQueueTrack,
                onMoveTrack = actions.onMoveQueueItem,
                onRemoveTrack = actions.onRemoveQueueItem,
                onReshuffle = actions.onReshuffleQueue,
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .nestedScroll(nestedScrollConnection),
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
            ExpandedControlsColumn(
                ui = ui,
                seekFlow = seekFlow,
                interactive = interactive,
                actions = actions,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun TwoColumnExpandedBody(
    ui: NowPlayingUiState,
    seekFlow: StateFlow<SeekUiState>,
    interactive: Boolean,
    showQueue: Boolean,
    nestedScrollConnection: NestedScrollConnection,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        Spacer(modifier = Modifier.weight(TWO_COLUMN_ART_WEIGHT))
        Box(
            modifier =
                Modifier
                    .weight(TWO_COLUMN_CONTROLS_WEIGHT)
                    .fillMaxHeight()
                    .nestedScroll(nestedScrollConnection),
        ) {
            if (showQueue) {
                QueuePanel(
                    queue = ui.queue,
                    activeIndex = ui.activeQueueIndex,
                    shuffleEnabled = ui.shuffleEnabled,
                    onSelectTrack = actions.onSelectQueueTrack,
                    onMoveTrack = actions.onMoveQueueItem,
                    onRemoveTrack = actions.onRemoveQueueItem,
                    onReshuffle = actions.onReshuffleQueue,
                )
            } else {
                ExpandedControlsColumn(
                    ui = ui,
                    seekFlow = seekFlow,
                    interactive = interactive,
                    actions = actions,
                )
            }
        }
    }
}

@Composable
private fun ExpandedControlsColumn(
    ui: NowPlayingUiState,
    seekFlow: StateFlow<SeekUiState>,
    interactive: Boolean,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ExpandedTrackMetadata(ui = ui)
        if (ui.visualizerEnabled) {
            AudioWaveformVisualizer(
                seekFlow = seekFlow,
                isPlaying = ui.isPlaying,
                trackSeed = ui.trackId,
                interactive = interactive,
                readSpectrumBands = actions.readSpectrumBands,
                onSeekFinished = actions.onSeekFinished,
            )
        }
        NowPlayingSeekBar(
            seekFlow = seekFlow,
            interactive = interactive,
            onSeekFinished = actions.onSeekFinished,
        )
        NowPlayingTransportRow(
            ui = ui,
            interactive = interactive,
            onToggleShuffle = actions.onToggleShuffle,
            onPrevious = actions.onPrevious,
            onPlayPause = actions.onPlayPause,
            onNext = actions.onNext,
            onCycleRepeatMode = actions.onCycleRepeatMode,
        )
        NowPlayingSecondaryActions(
            isFavorite = ui.isFavorite,
            trackTitle = ui.title,
            interactive = interactive,
            onToggleFavorite = actions.onToggleFavorite,
            onLyricsClick = { actions.onShowPlaceholderMessage(R.string.now_playing_lyrics_coming_soon) },
            onEqualizerClick = actions.onOpenEqualizer,
        )
    }
}

@Composable
private fun SheetStatusBarAppearance(fractionProvider: () -> Float) {
    val view = LocalView.current
    val isExpandedPastThreshold by remember {
        derivedStateOf { fractionProvider() > STATUS_BAR_SWITCH_FRACTION }
    }
    val lightSheetSurface = MaterialTheme.colorScheme.surfaceContainerHigh.luminance() > LUMINANCE_LIGHT_THRESHOLD

    DisposableEffect(view, isExpandedPastThreshold, lightSheetSurface) {
        val window = view.context.findWindow()
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousLightStatus = controller?.isAppearanceLightStatusBars
        if (controller != null && isExpandedPastThreshold) {
            controller.isAppearanceLightStatusBars = lightSheetSurface
        }
        onDispose {
            if (controller != null && previousLightStatus != null && isExpandedPastThreshold) {
                controller.isAppearanceLightStatusBars = previousLightStatus
            }
        }
    }
}

private tailrec fun Context.findWindow(): android.view.Window? =
    when (this) {
        is Activity -> window
        is ContextWrapper -> baseContext.findWindow()
        else -> null
    }
