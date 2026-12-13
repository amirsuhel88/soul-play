package com.amir.musicplayer.ui.equalizer

import androidx.compose.runtime.Immutable
import com.amir.musicplayer.domain.model.DEFAULT_MAX_BAND_LEVEL_MB
import com.amir.musicplayer.domain.model.DEFAULT_MIN_BAND_LEVEL_MB
import com.amir.musicplayer.domain.model.MAX_EFFECT_STRENGTH
import com.amir.musicplayer.domain.model.MAX_LOUDNESS_GAIN_MB
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MILLIBELS_PER_DB = 100f
private const val HZ_PER_KHZ = 1_000
private const val TENTHS_PER_DB = 10
private const val PERCENT_MAX = 100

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
 * UI representation of a selectable equalizer preset (hardware-provided or user-defined).
 */
@Immutable
data class EqPresetChipUi(
    val key: String,
    val label: String,
    val selected: Boolean,
    val isCustom: Boolean,
    val systemIndex: Int? = null,
    val customId: String? = null,
)

/**
 * Immutable UI state for the Equalizer screen.
 */
@Immutable
data class EqualizerUiState(
    val audioSessionId: Int = 0,
    val isEffectsEnabled: Boolean = false,
    val isEqualizerEnabled: Boolean = true,
    val isSessionAttached: Boolean = false,
    val isEqualizerSupported: Boolean = true,
    val minBandLevelMb: Int = DEFAULT_MIN_BAND_LEVEL_MB,
    val maxBandLevelMb: Int = DEFAULT_MAX_BAND_LEVEL_MB,
    val bands: List<EqualizerBandUi> = emptyList(),
    val presets: List<EqPresetChipUi> = emptyList(),
    val bassBoostSupported: Boolean = true,
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 0,
    val bassBoostPercentLabel: String = "0%",
    val virtualizerSupported: Boolean = true,
    val virtualizerEnabled: Boolean = false,
    val virtualizerStrength: Int = 0,
    val virtualizerPercentLabel: String = "0%",
    val loudnessSupported: Boolean = true,
    val loudnessEnabled: Boolean = false,
    val loudnessGainMb: Int = 0,
    val maxLoudnessGainMb: Int = MAX_LOUDNESS_GAIN_MB,
    val loudnessDbLabel: String = "0.0 dB",
)

/** Formats a `0..1000` audio effect strength as a percentage (`"50%"`). */
internal fun formatStrengthPercent(strength: Int): String {
    val clamped = strength.coerceIn(0, MAX_EFFECT_STRENGTH)
    val percent = ((clamped * PERCENT_MAX) / MAX_EFFECT_STRENGTH.toFloat()).roundToInt()
    return "$percent%"
}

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
