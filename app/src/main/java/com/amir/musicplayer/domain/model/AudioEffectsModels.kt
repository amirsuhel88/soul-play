package com.amir.musicplayer.domain.model

import androidx.compose.runtime.Immutable

/** Default minimum equalizer gain in millibels (-15 dB) when no hardware session is attached. */
const val DEFAULT_MIN_BAND_LEVEL_MB = -1_500

/** Default maximum equalizer gain in millibels (+15 dB) when no hardware session is attached. */
const val DEFAULT_MAX_BAND_LEVEL_MB = 1_500

/** Maximum strength value in millibels supported by Android BassBoost and Virtualizer. */
const val MAX_EFFECT_STRENGTH = 1_000

/** Maximum target gain in millibels (+30 dB) exposed for Android LoudnessEnhancer. */
const val MAX_LOUDNESS_GAIN_MB = 3_000

/** Fallback 5-band center frequencies in Hz shown before an audio session reports hardware bands. */
val DEFAULT_BAND_FREQUENCIES_HZ: List<Int> = listOf(60, 230, 910, 3_600, 14_000)

/**
 * User-defined equalizer and audio effects preset persisted in DataStore.
 */
@Immutable
data class CustomEqPreset(
    val id: String,
    val name: String,
    val bandLevelsMb: List<Int>,
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 0,
    val virtualizerEnabled: Boolean = false,
    val virtualizerStrength: Int = 0,
    val loudnessEnabled: Boolean = false,
    val loudnessGainMb: Int = 0,
)

/**
 * Persisted DSP configuration snapshot stored in Jetpack Proto DataStore.
 */
@Immutable
data class PersistedAudioEffectsConfig(
    val isEffectsEnabled: Boolean = false,
    val isEqualizerEnabled: Boolean = true,
    val bandLevelsMb: List<Int> = List(DEFAULT_BAND_FREQUENCIES_HZ.size) { 0 },
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 0,
    val virtualizerEnabled: Boolean = false,
    val virtualizerStrength: Int = 0,
    val loudnessEnhancerEnabled: Boolean = false,
    val loudnessGainMb: Int = 0,
    val activeSystemPresetIndex: Int? = null,
    val activeCustomPresetId: String? = null,
    val customPresets: List<CustomEqPreset> = emptyList(),
)

/**
 * Hardware DSP capabilities exposed by the currently bound Android audio session.
 */
@Immutable
data class AudioEffectsCapabilities(
    val bandCount: Int = DEFAULT_BAND_FREQUENCIES_HZ.size,
    val minBandLevelMb: Int = DEFAULT_MIN_BAND_LEVEL_MB,
    val maxBandLevelMb: Int = DEFAULT_MAX_BAND_LEVEL_MB,
    val centerFrequenciesHz: List<Int> = DEFAULT_BAND_FREQUENCIES_HZ,
    val systemPresets: List<String> = emptyList(),
    val equalizerSupported: Boolean = false,
    val bassBoostSupported: Boolean = false,
    val virtualizerSupported: Boolean = false,
    val loudnessEnhancerSupported: Boolean = false,
)

/**
 * Immutable snapshot of the service-owned DSP audio effects chain.
 */
@Immutable
data class AudioEffectsState(
    val audioSessionId: Int = 0,
    val isAttached: Boolean = false,
    val isEffectsEnabled: Boolean = false,
    val isEqualizerEnabled: Boolean = true,
    val bandLevelsMb: List<Int> = List(DEFAULT_BAND_FREQUENCIES_HZ.size) { 0 },
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 0,
    val virtualizerEnabled: Boolean = false,
    val virtualizerStrength: Int = 0,
    val loudnessEnhancerEnabled: Boolean = false,
    val loudnessGainMb: Int = 0,
    val activeSystemPresetIndex: Int? = null,
    val activeCustomPresetId: String? = null,
    val customPresets: List<CustomEqPreset> = emptyList(),
    val capabilities: AudioEffectsCapabilities = AudioEffectsCapabilities(),
)
