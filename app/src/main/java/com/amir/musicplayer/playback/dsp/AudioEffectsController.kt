package com.amir.musicplayer.playback.dsp

import com.amir.musicplayer.domain.model.AudioEffectsState
import kotlinx.coroutines.flow.StateFlow

/**
 * Service-only lifecycle interface for binding DSP effects to ExoPlayer's active `audioSessionId`.
 */
interface AudioEffectsSessionBinder {
    /** Attaches or re-binds DSP effects to [audioSessionId], ignoring invalid non-positive IDs. */
    fun attachAudioSession(audioSessionId: Int)

    /** Re-applies active DSP parameters after an audio output route change (e.g., Bluetooth switch). */
    fun reapplyOnRouteChange()

    /** Releases all native DSP nodes and detaches from the current audio session. */
    fun release()
}

/**
 * Service-owned controller managing Android DSP audio effects parameters and presets.
 */
interface AudioEffectsController {
    /** Current reactive snapshot of DSP attachment, capabilities, and effect parameters. */
    val state: StateFlow<AudioEffectsState>

    /** Enables or bypasses the entire DSP effect chain. */
    fun setEffectsEnabled(enabled: Boolean)

    /** Enables or bypasses the multi-band equalizer node independently within the active DSP chain. */
    fun setEqualizerEnabled(enabled: Boolean)

    /** Sets the gain in millibels for equalizer band [bandIndex], clamped to engine bounds. */
    fun setBandLevel(
        bandIndex: Int,
        levelMb: Int,
    )

    /** Resets all equalizer bands to 0 mB (flat response) atomically. */
    fun resetBandsToFlat()

    /** Enables or disables the Bass Boost node. */
    fun setBassBoostEnabled(enabled: Boolean)

    /** Sets Bass Boost strength (`0..1000`). */
    fun setBassBoostStrength(strength: Int)

    /** Enables or disables the Virtualizer node. */
    fun setVirtualizerEnabled(enabled: Boolean)

    /** Sets Virtualizer strength (`0..1000`). */
    fun setVirtualizerStrength(strength: Int)

    /** Enables or disables the Loudness Enhancer node. */
    fun setLoudnessEnhancerEnabled(enabled: Boolean)

    /** Sets Loudness Enhancer target gain in millibels (`0..3000`). */
    fun setLoudnessGainMb(gainMb: Int)

    /** Applies a hardware-provided preset by zero-based [presetIndex]. */
    fun selectSystemPreset(presetIndex: Int)

    /** Saves the current band levels and auxiliary effects under a custom preset [name]. */
    fun saveCustomPreset(name: String)

    /** Applies a previously saved custom preset identified by [presetId]. */
    fun selectCustomPreset(presetId: String)

    /** Deletes a previously saved custom preset identified by [presetId]. */
    fun deleteCustomPreset(presetId: String)
}
