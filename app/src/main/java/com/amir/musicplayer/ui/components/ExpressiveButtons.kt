package com.amir.musicplayer.ui.components

import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amir.musicplayer.R
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import com.amir.musicplayer.ui.theme.expressiveControlSpring

private const val PRESSED_SCALE = 0.88f
private val FAB_SIZE = 68.dp
private val FAB_PAUSED_RADIUS = 34.dp
private val FAB_PLAYING_RADIUS = 20.dp
private val FAB_ICON_SIZE = 34.dp
private val STANDARD_ICON_SIZE = 24.dp

/**
 * Icon button with Material 3 Expressive bouncy spring scale feedback and touch haptics.
 */
@Composable
fun ExpressiveSpringIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    iconSize: Dp = STANDARD_ICON_SIZE,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val animatedScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) PRESSED_SCALE else 1f,
        animationSpec = expressiveControlSpring(),
        label = "springButtonScale",
    )
    val view = LocalView.current

    IconButton(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier =
            modifier.graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.38f),
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Hero play/pause button combining Material 3 Expressive spring scale, corner-shape morphing,
 * and `AnimatedVectorDrawable` play-to-pause path morphing.
 */
@Composable
fun ExpressivePlayPauseFab(
    isPlaying: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val animatedScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) PRESSED_SCALE else 1f,
        animationSpec = expressiveControlSpring(),
        label = "playPauseFabScale",
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (isPlaying) FAB_PLAYING_RADIUS else FAB_PAUSED_RADIUS,
        animationSpec = expressiveControlSpring(),
        label = "playPauseCorner",
    )
    val view = LocalView.current

    FilledIconButton(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(cornerRadius),
        colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        modifier =
            modifier
                .size(FAB_SIZE)
                .graphicsLayer {
                    scaleX = animatedScale
                    scaleY = animatedScale
                },
    ) {
        PlayPauseMorphIcon(
            isPlaying = isPlaying,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(FAB_ICON_SIZE),
        )
    }
}

/**
 * Renders the morphing Play/Pause icon via `rememberAnimatedVectorPainter`.
 *
 * Isolates `@OptIn(ExperimentalAnimationGraphicsApi::class)` in this single UI component file.
 */
@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
fun PlayPauseMorphIcon(
    isPlaying: Boolean,
    contentDescription: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val avd = AnimatedImageVector.animatedVectorResource(R.drawable.avd_play_to_pause)
    val painter = rememberAnimatedVectorPainter(animatedImageVector = avd, atEnd = isPlaying)
    Icon(
        painter = painter,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier,
    )
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExpressiveControlsPreview() {
    SoulPlayTheme {
        ExpressivePlayPauseFab(
            isPlaying = false,
            contentDescription = "Play",
            onClick = {},
        )
    }
}

@Preview(name = "Spring Icon Button")
@Composable
private fun ExpressiveIconButtonPreview() {
    SoulPlayTheme {
        ExpressiveSpringIconButton(
            icon = Icons.Rounded.SkipNext,
            contentDescription = "Next",
            onClick = {},
        )
    }
}
