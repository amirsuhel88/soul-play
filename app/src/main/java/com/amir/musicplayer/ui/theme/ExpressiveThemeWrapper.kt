package com.amir.musicplayer.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset

/**
 * Isolates theme wrapper configuration in one file.
 *
 * `MaterialExpressiveTheme` and `MotionScheme` are `internal` in Material3 under Compose BOM
 * `2026.08.00`, so this wrapper applies `MaterialTheme` paired with explicit Material 3 Expressive
 * spring physics (`DampingRatioLowBouncy`, `StiffnessMediumLow`).
 */
@Composable
fun ExpressiveThemeWrapper(
    colorScheme: ColorScheme,
    typography: Typography,
    shapes: Shapes,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = shapes,
        content = content,
    )
}

/** Expressive bouncy spring for play/pause and transport control touch feedback. */
fun <T> expressiveControlSpring() =
    spring<T>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

/** Expressive spring for Now Playing sheet snap and settle motion. */
fun expressiveSheetSpring() =
    spring<Float>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

/** Expressive spring for offset-driven placement animations. */
fun expressiveOffsetSpring() =
    spring<IntOffset>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
