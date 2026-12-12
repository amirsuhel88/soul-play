package com.amir.musicplayer.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.amir.musicplayer.data.local.artwork.AlbumArt
import kotlin.math.roundToInt

private const val ARTWORK_REQUEST_SIZE_PX = 512
private const val GLOW_ALPHA = 0.20f
private const val SHADOW_ALPHA = 0.30f
private const val GLOW_START_FRACTION = 0.25f
private const val GLOW_RADIUS_FACTOR = 0.85f
private const val MAX_ART_WIDTH_RATIO = 0.78f
private const val TWO_COLUMN_ART_CENTER_RATIO = 0.24f
private val MINI_ART_SIZE = 48.dp
private val MINI_ART_RADIUS = 8.dp
private val EXPANDED_ART_MAX_SIZE = 320.dp
private val EXPANDED_ART_RADIUS = 28.dp
private val EXPANDED_ART_ELEVATION = 18.dp
private val MINI_ART_INSET_X = 12.dp
private val MINI_ART_INSET_Y = 8.dp
private val EXPANDED_ART_TOP_Y = 88.dp
private val TWO_COLUMN_MIN_X = 24.dp

/**
 * Single artwork composable that smoothly interpolates size, position, corner radius, and
 * ambient primary glow from collapsed mini-player (48dp) to expanded player (up to 320dp)
 * without recomposing or reloading the cached 512px image.
 */
@Composable
fun MorphingArtwork(
    art: AlbumArt?,
    fractionProvider: () -> Float,
    expandedMaxSize: Dp = EXPANDED_ART_MAX_SIZE,
    expandedTopOffset: Dp = EXPANDED_ART_TOP_Y,
    twoColumnMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val request =
        remember(art, context) {
            ImageRequest
                .Builder(context)
                .data(art)
                .size(ARTWORK_REQUEST_SIZE_PX)
                .build()
        }
    val glowColor = MaterialTheme.colorScheme.primary
    val shadowColor = glowColor.copy(alpha = SHADOW_ALPHA)

    Box(
        modifier =
            modifier
                .morphingArtLayout(
                    fractionProvider = fractionProvider,
                    expandedMaxSize = expandedMaxSize,
                    expandedTopOffset = expandedTopOffset,
                    twoColumnMode = twoColumnMode,
                ).morphingArtGlow(glowColor = glowColor, fractionProvider = fractionProvider)
                .graphicsLayer {
                    val f = fractionProvider()
                    val radiusPx = lerp(MINI_ART_RADIUS, EXPANDED_ART_RADIUS, f).toPx()
                    shape = RoundedCornerShape(radiusPx)
                    clip = true
                    shadowElevation = lerp(0f, EXPANDED_ART_ELEVATION.toPx(), f)
                    ambientShadowColor = shadowColor
                    spotShadowColor = shadowColor
                }.background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun Modifier.morphingArtLayout(
    fractionProvider: () -> Float,
    expandedMaxSize: Dp,
    expandedTopOffset: Dp,
    twoColumnMode: Boolean,
): Modifier =
    layout { measurable, constraints ->
        val f = fractionProvider()
        val targetExpanded = minOf(expandedMaxSize, (constraints.maxWidth * MAX_ART_WIDTH_RATIO).toDp())
        val size = lerp(MINI_ART_SIZE, maxOf(MINI_ART_SIZE, targetExpanded), f).roundToPx()
        val placeable = measurable.measure(Constraints.fixed(size, size))
        val expandedX =
            if (twoColumnMode) {
                (constraints.maxWidth * TWO_COLUMN_ART_CENTER_RATIO - size / 2f).coerceAtLeast(TWO_COLUMN_MIN_X.toPx())
            } else {
                (constraints.maxWidth - size) / 2f
            }
        val expandedY =
            if (twoColumnMode) {
                ((constraints.maxHeight - size) / 2f).coerceAtLeast(expandedTopOffset.toPx())
            } else {
                expandedTopOffset.toPx()
            }
        val x = lerp(MINI_ART_INSET_X.toPx(), expandedX, f).roundToInt()
        val y = lerp(MINI_ART_INSET_Y.toPx(), expandedY, f).roundToInt()
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(x, y)
        }
    }

private fun Modifier.morphingArtGlow(
    glowColor: Color,
    fractionProvider: () -> Float,
): Modifier =
    drawBehind {
        val f = fractionProvider()
        val glowStrength = ((f - GLOW_START_FRACTION) / (1f - GLOW_START_FRACTION)).coerceIn(0f, 1f)
        if (glowStrength > 0f) {
            val radius = size.maxDimension * GLOW_RADIUS_FACTOR
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(glowColor.copy(alpha = GLOW_ALPHA * glowStrength), Color.Transparent),
                        radius = radius,
                    ),
                radius = radius,
            )
        }
    }
