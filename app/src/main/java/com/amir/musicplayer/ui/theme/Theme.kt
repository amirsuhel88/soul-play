package com.amir.musicplayer.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amir.musicplayer.domain.model.ThemeMode

private const val THEME_ANIMATION_DURATION_MS = 600

val AppShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

val AppTypography =
    Typography(
        headlineMedium =
            TextStyle(
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                lineHeight = 32.sp,
            ),
        titleLarge =
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                lineHeight = 26.sp,
            ),
        titleMedium =
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                lineHeight = 22.sp,
            ),
        titleSmall =
            TextStyle(
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
        bodyMedium =
            TextStyle(
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
        labelMedium =
            TextStyle(
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            ),
    )

/**
 * Whole-app Material 3 Expressive theme reacting to [themeState] and smoothing track color transitions.
 */
@Composable
fun SoulPlayTheme(
    themeState: ThemeUiState = ThemeUiState(),
    darkTheme: Boolean = isSystemInDarkTheme(),
    isAppRoot: Boolean = true,
    content: @Composable () -> Unit,
) {
    val effectiveMode =
        if (isAppRoot && themeState.themeOnlyOnNowPlaying && themeState.themeMode == ThemeMode.ALBUM_ART) {
            ThemeMode.STATIC
        } else {
            themeState.themeMode
        }
    val targetScheme = resolveTargetScheme(seed = themeState.seed, mode = effectiveMode, dark = darkTheme)
    val animatedScheme = rememberAnimatedColorScheme(targetScheme)

    ExpressiveThemeWrapper(
        colorScheme = animatedScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

/**
 * Applies album-art or forced-dark theming specifically to the Now Playing overlay when configured.
 */
@Composable
fun NowPlayingTheme(
    themeState: ThemeUiState,
    systemDarkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val dark = themeState.forceDarkNowPlaying || systemDarkTheme
    val targetScheme =
        resolveTargetScheme(
            seed = themeState.seed,
            mode = themeState.themeMode,
            dark = dark,
        )
    val animatedScheme = rememberAnimatedColorScheme(targetScheme)

    MaterialTheme(
        colorScheme = animatedScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

@Composable
private fun resolveTargetScheme(
    seed: Int,
    mode: ThemeMode,
    dark: Boolean,
): ColorScheme {
    val context = LocalContext.current
    return when (mode) {
        ThemeMode.ALBUM_ART -> remember(seed, dark) { schemeFromSeed(seed = seed, dark = dark) }
        ThemeMode.SYSTEM_DYNAMIC ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                remember(dark) { defaultScheme(dark = dark) }
            }
        ThemeMode.STATIC -> remember(dark) { defaultScheme(dark = dark) }
    }
}

@Composable
private fun rememberAnimatedColorScheme(target: ColorScheme): ColorScheme {
    val spec = remember { tween<Color>(durationMillis = THEME_ANIMATION_DURATION_MS, easing = FastOutSlowInEasing) }
    return target.copy(
        primary = animateColorAsState(target.primary, spec, label = "primary").value,
        onPrimary = animateColorAsState(target.onPrimary, spec, label = "onPrimary").value,
        primaryContainer = animateColorAsState(target.primaryContainer, spec, label = "primaryContainer").value,
        onPrimaryContainer = animateColorAsState(target.onPrimaryContainer, spec, label = "onPrimaryContainer").value,
        secondary = animateColorAsState(target.secondary, spec, label = "secondary").value,
        onSecondary = animateColorAsState(target.onSecondary, spec, label = "onSecondary").value,
        tertiary = animateColorAsState(target.tertiary, spec, label = "tertiary").value,
        onTertiary = animateColorAsState(target.onTertiary, spec, label = "onTertiary").value,
        background = animateColorAsState(target.background, spec, label = "background").value,
        onBackground = animateColorAsState(target.onBackground, spec, label = "onBackground").value,
        surface = animateColorAsState(target.surface, spec, label = "surface").value,
        surfaceContainer = animateColorAsState(target.surfaceContainer, spec, label = "surfaceContainer").value,
        surfaceContainerHigh =
            animateColorAsState(target.surfaceContainerHigh, spec, label = "surfaceContainerHigh").value,
        onSurface = animateColorAsState(target.onSurface, spec, label = "onSurface").value,
        onSurfaceVariant = animateColorAsState(target.onSurfaceVariant, spec, label = "onSurfaceVariant").value,
        outline = animateColorAsState(target.outline, spec, label = "outline").value,
    )
}
