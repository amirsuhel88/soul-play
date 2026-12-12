package com.amir.musicplayer.ui.theme

import android.graphics.Bitmap
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.amir.musicplayer.di.DefaultDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

const val FALLBACK_THEME_SEED: Int = 0xFF6750A4.toInt()
private const val PALETTE_MAX_COLORS = 24
private const val MIN_SEED_SATURATION = 0.20f
private const val DARK_ART_LUMINANCE_THRESHOLD = 0.35
private const val HSL_COMPONENT_COUNT = 3
private const val HSL_SATURATION_INDEX = 1

/**
 * Extracted album artwork seed color and coarse luminance hint.
 */
data class ArtColors(
    val seed: Int,
    val isDarkArt: Boolean,
)

/**
 * Extracts a vivid, non-grey seed color from a small album-art [Bitmap] off the main thread.
 */
@Singleton
class SeedColorExtractor
    @Inject
    constructor(
        @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    ) {
        /** Extracts [ArtColors] from [bitmap], falling back to [FALLBACK_THEME_SEED] on monochrome art. */
        suspend fun extractSeed(bitmap: Bitmap): ArtColors =
            withContext(defaultDispatcher) {
                val readableBitmap =
                    if (bitmap.config == Bitmap.Config.HARDWARE) {
                        bitmap.copy(Bitmap.Config.ARGB_8888, false)
                    } else {
                        bitmap
                    }
                val palette = Palette.from(readableBitmap).maximumColorCount(PALETTE_MAX_COLORS).generate()
                val candidates =
                    listOfNotNull(
                        palette.vibrantSwatch,
                        palette.dominantSwatch,
                        palette.lightVibrantSwatch,
                        palette.darkVibrantSwatch,
                        palette.mutedSwatch,
                    )
                val best = candidates.firstOrNull { hslSaturation(it.rgb) > MIN_SEED_SATURATION }
                val seed = best?.rgb ?: FALLBACK_THEME_SEED
                ArtColors(
                    seed = seed,
                    isDarkArt = ColorUtils.calculateLuminance(seed) < DARK_ART_LUMINANCE_THRESHOLD,
                )
            }
    }

internal fun hslSaturation(argb: Int): Float {
    val hsl = FloatArray(HSL_COMPONENT_COUNT)
    ColorUtils.colorToHSL(argb, hsl)
    return hsl[HSL_SATURATION_INDEX]
}
