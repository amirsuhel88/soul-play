package com.amir.musicplayer.playback.dsp

import com.amir.musicplayer.domain.model.AudioEffectsCapabilities

/**
 * Abstraction over a live Android DSP session (`Equalizer`, `BassBoost`, `Virtualizer`).
 *
 * Isolates native `android.media.audiofx` calls so lifecycle and parameter management can be
 * verified deterministically on the JVM.
 */
interface AudioEffectsBackend {
    /** Capabilities reported by the attached hardware audio session. */
    val capabilities: AudioEffectsCapabilities

    /** Enables or disables the equalizer node. */
    fun setEqualizerEnabled(enabled: Boolean)

    /** Sets the equalizer gain in millibels for [bandIndex]. */
    fun setBandLevel(
        bandIndex: Int,
        levelMb: Int,
    )

    /** Applies the hardware preset at [presetIndex] and returns the resulting band levels in millibels. */
    fun useSystemPreset(presetIndex: Int): List<Int>?

    /** Enables or disables the bass boost node. */
    fun setBassBoostEnabled(enabled: Boolean)

    /** Sets bass boost strength (`0..1000`). */
    fun setBassBoostStrength(strength: Int)

    /** Enables or disables the virtualizer node. */
    fun setVirtualizerEnabled(enabled: Boolean)

    /** Sets virtualizer strength (`0..1000`). */
    fun setVirtualizerStrength(strength: Int)

    /** Enables or disables the loudness enhancer node. */
    fun setLoudnessEnhancerEnabled(enabled: Boolean)

    /** Sets loudness enhancer target gain in millibels (`0..3000`). */
    fun setLoudnessGainMb(gainMb: Int)

    /** Releases all native DSP nodes held by this session. */
    fun release()
}

/**
 * Factory creating [AudioEffectsBackend] instances bound to a specific Android `audioSessionId`.
 */
interface AudioEffectsBackendFactory {
    /** Opens native DSP nodes for [audioSessionId]. */
    fun create(audioSessionId: Int): AudioEffectsBackend
}
