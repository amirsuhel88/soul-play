package com.amir.musicplayer.ui.equalizer

import androidx.compose.runtime.Immutable
import com.amir.musicplayer.domain.model.DEFAULT_MAX_BAND_LEVEL_MB
import com.amir.musicplayer.domain.model.DEFAULT_MIN_BAND_LEVEL_MB
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MILLIBELS_PER_DB = 100f
private const val HZ_PER_KHZ = 1_000
private const val TENTHS_PER_DB = 10

/**
 * UI representation of a single equalizer frequency band.
 */
@Immutable
data class EqualizerBandUi(
    val index: Int,
    val centerFrequencyHz: Int,
    val frequencyLabel: String,
    val levelMb: Int,
    val levelDbText: String,
)

/**
 * Immutable UI state for the Equalizer screen.
 */
@Immutable
data class EqualizerUiState(
    val isEffectsEnabled: Boolean = false,
    val isSessionAttached: Boolean = false,
    val isEqualizerSupported: Boolean = true,
    val minBandLevelMb: Int = DEFAULT_MIN_BAND_LEVEL_MB,
    val maxBandLevelMb: Int = DEFAULT_MAX_BAND_LEVEL_MB,
    val bands: List<EqualizerBandUi> = emptyList(),
)

/** Formats a center frequency in Hz as `"60 Hz"` or `"3.6 kHz"`. */
internal fun formatFrequencyLabel(frequencyHz: Int): String =
    if (frequencyHz < HZ_PER_KHZ) {
        "$frequencyHz Hz"
    } else {
        val tenthsKhz = ((frequencyHz * TENTHS_PER_DB) / HZ_PER_KHZ.toFloat()).roundToInt()
        if (tenthsKhz % TENTHS_PER_DB == 0) {
            "${tenthsKhz / TENTHS_PER_DB} kHz"
        } else {
            String.format(Locale.US, "%.1f kHz", tenthsKhz / TENTHS_PER_DB.toFloat())
        }
    }

/** Formats millibels (`1500` -> `"+15.0 dB"`, `0` -> `"0.0 dB"`). */
internal fun formatDecibels(levelMb: Int): String {
    val db = levelMb / MILLIBELS_PER_DB
    return when {
        levelMb > 0 -> String.format(Locale.US, "+%.1f dB", db)
        levelMb < 0 -> String.format(Locale.US, "-%.1f dB", abs(db))
        else -> "0.0 dB"
    }
}

/** Formats compact millibel gain for narrow band column headers (`"+3.0"`, `"0.0"`). */
internal fun formatCompactDecibels(levelMb: Int): String {
    val db = levelMb / MILLIBELS_PER_DB
    return when {
        levelMb > 0 -> String.format(Locale.US, "+%.1f", db)
        levelMb < 0 -> String.format(Locale.US, "-%.1f", abs(db))
        else -> "0.0"
    }
}
