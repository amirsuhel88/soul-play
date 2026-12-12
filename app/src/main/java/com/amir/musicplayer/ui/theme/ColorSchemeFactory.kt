package com.amir.musicplayer.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

private const val WCAG_AA_CONTRAST = 4.5
private const val LIGHTNESS_STEP = 0.05f
private const val SECONDARY_HUE_SHIFT_DEG = 30f
private const val TERTIARY_HUE_SHIFT_DEG = 60f
private const val HUE_CIRCLE_DEGREES = 360f
private const val HIGH_CONTRAST_GAP_BOOST = 0.10f
private const val HSL_SIZE = 3
private const val HSL_HUE = 0
private const val HSL_SAT = 1
private const val HSL_LIGHT = 2

private const val DARK_PRIMARY_LIGHT = 0.80f
private const val DARK_PRIMARY_MAX_LIGHT = 0.92f
private const val DARK_ON_PRIMARY_LIGHT = 0.20f
private const val DARK_ON_PRIMARY_MIN_LIGHT = 0.05f
private const val DARK_CONTAINER_LIGHT = 0.30f
private const val DARK_ON_CONTAINER_LIGHT = 0.90f
private const val DARK_ON_CONTAINER_MAX_LIGHT = 0.98f
private const val DARK_BG_LIGHT = 0.08f
private const val DARK_SURFACE_LIGHT = 0.10f
private const val DARK_SURFACE_LOW_LIGHT = 0.12f
private const val DARK_SURFACE_CONTAINER_LIGHT = 0.14f
private const val DARK_SURFACE_HIGH_LIGHT = 0.18f
private const val DARK_SURFACE_HIGHEST_LIGHT = 0.22f
private const val DARK_ON_SURFACE_LIGHT = 0.92f
private const val DARK_ON_SURFACE_VARIANT_LIGHT = 0.78f
private const val DARK_ON_SURFACE_VARIANT_MAX_LIGHT = 0.95f
private const val DARK_OUTLINE_LIGHT = 0.60f

private const val LIGHT_PRIMARY_LIGHT = 0.40f
private const val LIGHT_PRIMARY_MIN_LIGHT = 0.15f
private const val LIGHT_CONTAINER_LIGHT = 0.90f
private const val LIGHT_ON_CONTAINER_LIGHT = 0.10f
private const val LIGHT_ON_TEXT_MIN_LIGHT = 0.03f
private const val LIGHT_BG_LIGHT = 0.98f
private const val LIGHT_SURFACE_LIGHT = 0.98f
private const val LIGHT_SURFACE_LOW_LIGHT = 0.96f
private const val LIGHT_SURFACE_CONTAINER_LIGHT = 0.94f
private const val LIGHT_SURFACE_HIGH_LIGHT = 0.91f
private const val LIGHT_SURFACE_HIGHEST_LIGHT = 0.88f
private const val LIGHT_ON_SURFACE_LIGHT = 0.10f
private const val LIGHT_ON_SURFACE_VARIANT_LIGHT = 0.30f
private const val LIGHT_ON_SURFACE_VARIANT_MIN_LIGHT = 0.05f
private const val LIGHT_OUTLINE_LIGHT = 0.50f

private const val ACCENT_SAT_SCALE = 0.60f
private const val SURFACE_SAT_SCALE = 0.35f
private const val ON_SURFACE_SAT_SCALE = 0.15f
private const val VARIANT_SAT_SCALE = 0.20f

/**
 * Generates an HSL-toned [Color] from [argb] while preserving hue and scaling saturation.
 */
fun tone(
    argb: Int,
    lightness: Float,
    satScale: Float = 1f,
): Color {
    val hsl = FloatArray(HSL_SIZE)
    ColorUtils.colorToHSL(argb, hsl)
    hsl[HSL_SAT] = (hsl[HSL_SAT] * satScale).coerceIn(0f, 1f)
    hsl[HSL_LIGHT] = lightness.coerceIn(0f, 1f)
    return Color(ColorUtils.HSLToColor(hsl))
}

/**
 * Builds the default Material 3 color scheme derived from [FALLBACK_THEME_SEED].
 */
fun defaultScheme(
    dark: Boolean,
    highContrast: Boolean = false,
): ColorScheme = schemeFromSeed(seed = FALLBACK_THEME_SEED, dark = dark, highContrast = highContrast)

/**
 * Derives a complete Material 3 [ColorScheme] from [seed] and enforces WCAG AA (>= 4.5:1) contrast
 * across all foreground/background color pairs.
 */
fun schemeFromSeed(
    seed: Int,
    dark: Boolean,
    highContrast: Boolean = false,
): ColorScheme {
    val secondary = hueShift(seed, SECONDARY_HUE_SHIFT_DEG)
    val tertiary = hueShift(seed, TERTIARY_HUE_SHIFT_DEG)
    val boost = if (highContrast) HIGH_CONTRAST_GAP_BOOST else 0f

    val rawScheme =
        if (dark) {
            darkSchemeFromPalette(
                seed = seed,
                secondary = secondary,
                tertiary = tertiary,
                boost = boost,
            )
        } else {
            lightSchemeFromPalette(
                seed = seed,
                secondary = secondary,
                tertiary = tertiary,
                boost = boost,
            )
        }
    return enforceWcagContrast(rawScheme)
}

private fun darkSchemeFromPalette(
    seed: Int,
    secondary: Int,
    tertiary: Int,
    boost: Float,
): ColorScheme {
    val accentLight = (DARK_PRIMARY_LIGHT + boost).coerceAtMost(DARK_PRIMARY_MAX_LIGHT)
    val onAccentLight = (DARK_ON_PRIMARY_LIGHT - boost).coerceAtLeast(DARK_ON_PRIMARY_MIN_LIGHT)
    val onContainerLight = (DARK_ON_CONTAINER_LIGHT + boost).coerceAtMost(DARK_ON_CONTAINER_MAX_LIGHT)
    val onSurfaceLight = (DARK_ON_SURFACE_LIGHT + boost).coerceAtMost(DARK_ON_CONTAINER_MAX_LIGHT)
    val onVariantLight = (DARK_ON_SURFACE_VARIANT_LIGHT + boost).coerceAtMost(DARK_ON_SURFACE_VARIANT_MAX_LIGHT)
    return darkColorScheme(
        primary = tone(seed, accentLight),
        onPrimary = tone(seed, onAccentLight),
        primaryContainer = tone(seed, DARK_CONTAINER_LIGHT),
        onPrimaryContainer = tone(seed, onContainerLight),
        secondary = tone(secondary, accentLight, ACCENT_SAT_SCALE),
        onSecondary = tone(secondary, onAccentLight, ACCENT_SAT_SCALE),
        secondaryContainer = tone(secondary, DARK_CONTAINER_LIGHT, ACCENT_SAT_SCALE),
        onSecondaryContainer = tone(secondary, onContainerLight, ACCENT_SAT_SCALE),
        tertiary = tone(tertiary, accentLight, ACCENT_SAT_SCALE),
        onTertiary = tone(tertiary, onAccentLight, ACCENT_SAT_SCALE),
        tertiaryContainer = tone(tertiary, DARK_CONTAINER_LIGHT, ACCENT_SAT_SCALE),
        onTertiaryContainer = tone(tertiary, onContainerLight, ACCENT_SAT_SCALE),
        background = tone(seed, DARK_BG_LIGHT, SURFACE_SAT_SCALE),
        onBackground = tone(seed, onSurfaceLight, ON_SURFACE_SAT_SCALE),
        surface = tone(seed, DARK_SURFACE_LIGHT, SURFACE_SAT_SCALE),
        onSurface = tone(seed, onSurfaceLight, ON_SURFACE_SAT_SCALE),
        surfaceVariant = tone(seed, DARK_SURFACE_HIGH_LIGHT, SURFACE_SAT_SCALE),
        onSurfaceVariant = tone(seed, onVariantLight, VARIANT_SAT_SCALE),
        surfaceContainerLowest = tone(seed, DARK_BG_LIGHT, SURFACE_SAT_SCALE),
        surfaceContainerLow = tone(seed, DARK_SURFACE_LOW_LIGHT, SURFACE_SAT_SCALE),
        surfaceContainer = tone(seed, DARK_SURFACE_CONTAINER_LIGHT, SURFACE_SAT_SCALE),
        surfaceContainerHigh = tone(seed, DARK_SURFACE_HIGH_LIGHT, SURFACE_SAT_SCALE),
        surfaceContainerHighest = tone(seed, DARK_SURFACE_HIGHEST_LIGHT, SURFACE_SAT_SCALE),
        outline = tone(seed, DARK_OUTLINE_LIGHT, VARIANT_SAT_SCALE),
        outlineVariant = tone(seed, DARK_CONTAINER_LIGHT, VARIANT_SAT_SCALE),
    )
}

private fun lightSchemeFromPalette(
    seed: Int,
    secondary: Int,
    tertiary: Int,
    boost: Float,
): ColorScheme {
    val accentLight = (LIGHT_PRIMARY_LIGHT - boost).coerceAtLeast(LIGHT_PRIMARY_MIN_LIGHT)
    val onContainerLight = (LIGHT_ON_CONTAINER_LIGHT - boost).coerceAtLeast(LIGHT_ON_TEXT_MIN_LIGHT)
    val onSurfaceLight = (LIGHT_ON_SURFACE_LIGHT - boost).coerceAtLeast(LIGHT_ON_TEXT_MIN_LIGHT)
    val onVariantLight = (LIGHT_ON_SURFACE_VARIANT_LIGHT - boost).coerceAtLeast(LIGHT_ON_SURFACE_VARIANT_MIN_LIGHT)
    return lightColorScheme(
        primary = tone(seed, accentLight),
        onPrimary = Color.White,
        primaryContainer = tone(seed, LIGHT_CONTAINER_LIGHT),
        onPrimaryContainer = tone(seed, onContainerLight),
        secondary = tone(secondary, accentLight, ACCENT_SAT_SCALE),
        onSecondary = Color.White,
        secondaryContainer = tone(secondary, LIGHT_CONTAINER_LIGHT, ACCENT_SAT_SCALE),
        onSecondaryContainer = tone(secondary, onContainerLight, ACCENT_SAT_SCALE),
        tertiary = tone(tertiary, accentLight, ACCENT_SAT_SCALE),
        onTertiary = Color.White,
        tertiaryContainer = tone(tertiary, LIGHT_CONTAINER_LIGHT, ACCENT_SAT_SCALE),
        onTertiaryContainer = tone(tertiary, onContainerLight, ACCENT_SAT_SCALE),
        background = tone(seed, LIGHT_BG_LIGHT, SURFACE_SAT_SCALE),
        onBackground = tone(seed, onSurfaceLight, ON_SURFACE_SAT_SCALE),
        surface = tone(seed, LIGHT_SURFACE_LIGHT, SURFACE_SAT_SCALE),
        onSurface = tone(seed, onSurfaceLight, ON_SURFACE_SAT_SCALE),
        surfaceVariant = tone(seed, LIGHT_SURFACE_HIGH_LIGHT, SURFACE_SAT_SCALE),
        onSurfaceVariant = tone(seed, onVariantLight, VARIANT_SAT_SCALE),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = tone(seed, LIGHT_SURFACE_LOW_LIGHT, SURFACE_SAT_SCALE),
        surfaceContainer = tone(seed, LIGHT_SURFACE_CONTAINER_LIGHT, SURFACE_SAT_SCALE),
        surfaceContainerHigh = tone(seed, LIGHT_SURFACE_HIGH_LIGHT, SURFACE_SAT_SCALE),
        surfaceContainerHighest = tone(seed, LIGHT_SURFACE_HIGHEST_LIGHT, SURFACE_SAT_SCALE),
        outline = tone(seed, LIGHT_OUTLINE_LIGHT, VARIANT_SAT_SCALE),
        outlineVariant = tone(seed, LIGHT_SURFACE_HIGHEST_LIGHT, VARIANT_SAT_SCALE),
    )
}

private fun enforceWcagContrast(scheme: ColorScheme): ColorScheme {
    val surfaceStack =
        listOf(
            scheme.surface,
            scheme.surfaceContainer,
            scheme.surfaceContainerHigh,
            scheme.surfaceContainerHighest,
        )
    return scheme.copy(
        onPrimary = ensureContrastAgainstAll(scheme.onPrimary, listOf(scheme.primary)),
        onPrimaryContainer = ensureContrastAgainstAll(scheme.onPrimaryContainer, listOf(scheme.primaryContainer)),
        onSecondary = ensureContrastAgainstAll(scheme.onSecondary, listOf(scheme.secondary)),
        onSecondaryContainer = ensureContrastAgainstAll(scheme.onSecondaryContainer, listOf(scheme.secondaryContainer)),
        onTertiary = ensureContrastAgainstAll(scheme.onTertiary, listOf(scheme.tertiary)),
        onTertiaryContainer = ensureContrastAgainstAll(scheme.onTertiaryContainer, listOf(scheme.tertiaryContainer)),
        onBackground = ensureContrastAgainstAll(scheme.onBackground, listOf(scheme.background)),
        onSurface = ensureContrastAgainstAll(scheme.onSurface, surfaceStack),
        onSurfaceVariant = ensureContrastAgainstAll(scheme.onSurfaceVariant, surfaceStack),
    )
}

internal fun ensureContrastAgainstAll(
    foreground: Color,
    backgrounds: List<Color>,
): Color {
    if (meetsContrast(foreground, backgrounds)) return foreground

    val hsl = FloatArray(HSL_SIZE)
    ColorUtils.colorToHSL(foreground.toArgb(), hsl)
    val whiteMinContrast = backgrounds.minOf { ColorUtils.calculateContrast(Color.White.toArgb(), it.toArgb()) }
    val blackMinContrast = backgrounds.minOf { ColorUtils.calculateContrast(Color.Black.toArgb(), it.toArgb()) }
    val lighten = whiteMinContrast >= blackMinContrast

    var currentLightness = hsl[HSL_LIGHT]
    var candidate = foreground
    while (!meetsContrast(candidate, backgrounds)) {
        val nextLightness = stepLightness(currentLightness, lighten)
        if (nextLightness == currentLightness) {
            candidate = if (lighten) Color.White else Color.Black
            break
        }
        currentLightness = nextLightness
        hsl[HSL_LIGHT] = currentLightness
        candidate = Color(ColorUtils.HSLToColor(hsl))
    }
    return candidate
}

private fun meetsContrast(
    foreground: Color,
    backgrounds: List<Color>,
): Boolean = backgrounds.all { ColorUtils.calculateContrast(foreground.toArgb(), it.toArgb()) >= WCAG_AA_CONTRAST }

private fun stepLightness(
    current: Float,
    lighten: Boolean,
): Float =
    if (lighten) {
        (current + LIGHTNESS_STEP).coerceAtMost(1f)
    } else {
        (current - LIGHTNESS_STEP).coerceAtLeast(0f)
    }

private fun hueShift(
    argb: Int,
    degrees: Float,
): Int {
    val hsl = FloatArray(HSL_SIZE)
    ColorUtils.colorToHSL(argb, hsl)
    hsl[HSL_HUE] = (hsl[HSL_HUE] + degrees) % HUE_CIRCLE_DEGREES
    return ColorUtils.HSLToColor(hsl)
}
