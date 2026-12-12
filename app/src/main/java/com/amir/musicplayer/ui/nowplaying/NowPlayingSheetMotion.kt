package com.amir.musicplayer.ui.nowplaying

import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import com.amir.musicplayer.ui.theme.expressiveSheetSpring

private const val SNAP_POSITIONAL_THRESHOLD = 0.5f

/**
 * Isolates Foundation `AnchoredDraggable` configuration and nested scroll bridging in one file.
 */
internal fun createSheetAnchors(collapsedOffsetPx: Float): DraggableAnchors<SheetValue> =
    DraggableAnchors {
        SheetValue.Collapsed at collapsedOffsetPx
        SheetValue.Expanded at 0f
    }

@Composable
internal fun rememberSheetFlingBehavior(state: AnchoredDraggableState<SheetValue>): TargetedFlingBehavior =
    AnchoredDraggableDefaults.flingBehavior(
        state = state,
        positionalThreshold = { totalDistance -> totalDistance * SNAP_POSITIONAL_THRESHOLD },
        animationSpec = expressiveSheetSpring(),
    )

internal fun Modifier.sheetAnchoredDraggable(
    state: AnchoredDraggableState<SheetValue>,
    flingBehavior: TargetedFlingBehavior,
): Modifier =
    anchoredDraggable(
        state = state,
        orientation = Orientation.Vertical,
        flingBehavior = flingBehavior,
    )

internal suspend fun animateSheetTo(
    state: AnchoredDraggableState<SheetValue>,
    targetValue: SheetValue,
) {
    state.animateTo(
        targetValue = targetValue,
        animationSpec = expressiveSheetSpring(),
    )
}

/**
 * Lets inner vertical scrollable lists (such as the queue) hand unconsumed downward overscroll
 * back to the [AnchoredDraggableState] so dragging down at the top collapses the sheet.
 */
internal fun createSheetNestedScrollConnection(state: AnchoredDraggableState<SheetValue>): NestedScrollConnection =
    object : NestedScrollConnection {
        override fun onPreScroll(
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            val delta = available.y
            return if (delta < 0f && source == NestedScrollSource.UserInput) {
                Offset(0f, state.dispatchRawDelta(delta))
            } else {
                Offset.Zero
            }
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset =
            if (source == NestedScrollSource.UserInput) {
                Offset(0f, state.dispatchRawDelta(available.y))
            } else {
                Offset.Zero
            }

        override suspend fun onPreFling(available: Velocity): Velocity {
            val currentOffset = state.offset
            return if (available.y < 0f && !currentOffset.isNaN() && currentOffset > 0f) {
                state.settle(expressiveSheetSpring())
                available
            } else {
                Velocity.Zero
            }
        }

        override suspend fun onPostFling(
            consumed: Velocity,
            available: Velocity,
        ): Velocity {
            if (!state.offset.isNaN()) {
                state.settle(expressiveSheetSpring())
                return available
            }
            return Velocity.Zero
        }
    }
