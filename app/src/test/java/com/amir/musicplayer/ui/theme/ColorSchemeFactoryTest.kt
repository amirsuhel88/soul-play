package com.amir.musicplayer.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ColorSchemeFactoryTest {
    private val sampleSeeds =
        listOf(
            0xFFFF0000.toInt(), // pure red
            0xFFFFFF00.toInt(), // pure yellow
            0xFF0000FF.toInt(), // pure blue
            0xFF00FF00.toInt(), // pure green
            0xFF00FFFF.toInt(), // pure cyan
            0xFFFF00FF.toInt(), // pure magenta
            0xFFFFFFFF.toInt(), // pure white
            0xFF000000.toInt(), // pure black
            0xFF808080.toInt(), // mid-grey
            0xFF101010.toInt(), // near-black
            0xFFF5F5F5.toInt(), // near-white
            0xFFFF6D00.toInt(), // vivid orange
            0xFF6750A4.toInt(), // M3 purple
            0xFF00695C.toInt(), // deep teal
            0xFFD81B60.toInt(), // rose pink
            0xFFFFD54F.toInt(), // warm amber
            0xFFB3E5FC.toInt(), // pastel sky
            0xFFF8BBD0.toInt(), // pastel blush
            0xFF2E7D32.toInt(), // forest green
            0xFF1A237E.toInt(), // indigo
        )

    @Test
    fun `schemeFromSeed guarantees WCAG AA 4_5 contrast for 20 seeds in light and dark modes`() {
        for (seed in sampleSeeds) {
            for (dark in listOf(false, true)) {
                for (highContrast in listOf(false, true)) {
                    val scheme = schemeFromSeed(seed = seed, dark = dark, highContrast = highContrast)
                    val pairs =
                        listOf(
                            "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
                            "onPrimaryContainer/primaryContainer" to
                                (scheme.onPrimaryContainer to scheme.primaryContainer),
                            "onSecondary/secondary" to (scheme.onSecondary to scheme.secondary),
                            "onSecondaryContainer/secondaryContainer" to
                                (scheme.onSecondaryContainer to scheme.secondaryContainer),
                            "onTertiary/tertiary" to (scheme.onTertiary to scheme.tertiary),
                            "onTertiaryContainer/tertiaryContainer" to
                                (scheme.onTertiaryContainer to scheme.tertiaryContainer),
                            "onBackground/background" to (scheme.onBackground to scheme.background),
                            "onSurface/surface" to (scheme.onSurface to scheme.surface),
                            "onSurface/surfaceContainer" to (scheme.onSurface to scheme.surfaceContainer),
                            "onSurface/surfaceContainerHigh" to (scheme.onSurface to scheme.surfaceContainerHigh),
                            "onSurfaceVariant/surface" to (scheme.onSurfaceVariant to scheme.surface),
                            "onSurfaceVariant/surfaceContainer" to
                                (scheme.onSurfaceVariant to scheme.surfaceContainer),
                            "onSurfaceVariant/surfaceContainerHigh" to
                                (scheme.onSurfaceVariant to scheme.surfaceContainerHigh),
                        )

                    for ((label, pair) in pairs) {
                        assertMinContrast(
                            seed = seed,
                            dark = dark,
                            label = label,
                            fg = pair.first,
                            bg = pair.second,
                        )
                    }
                }
            }
        }
    }

    private fun assertMinContrast(
        seed: Int,
        dark: Boolean,
        label: String,
        fg: Color,
        bg: Color,
    ) {
        val ratio = ColorUtils.calculateContrast(fg.toArgb(), bg.toArgb())
        assertTrue(
            "Expected contrast >= 4.5 for $label (seed=0x${seed.toUInt().toString(16)}, dark=$dark) but was $ratio",
            ratio >= 4.5,
        )
    }
}
