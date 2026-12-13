package com.amir.musicplayer.playback.dsp

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.amir.musicplayer.domain.model.AudioEffectsCapabilities
import com.amir.musicplayer.domain.model.DEFAULT_BAND_FREQUENCIES_HZ
import com.amir.musicplayer.domain.model.DEFAULT_MAX_BAND_LEVEL_MB
import com.amir.musicplayer.domain.model.DEFAULT_MIN_BAND_LEVEL_MB
import com.amir.musicplayer.domain.model.MAX_LOUDNESS_GAIN_MB
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

private const val MILLIHERTZ_PER_HZ = 1_000

/**
 * Production [AudioEffectsBackendFactory] binding native `android.media.audiofx` DSP nodes.
 */
@Singleton
class AndroidAudioEffectsBackendFactory
    @Inject
    constructor() : AudioEffectsBackendFactory {
        override fun create(audioSessionId: Int): AudioEffectsBackend = AndroidAudioEffectsBackend(audioSessionId)
    }

/**
 * Live [AudioEffectsBackend] wrapping [Equalizer], [BassBoost], and [Virtualizer] for one session.
 */
@Suppress("DEPRECATION") // Virtualizer is required per-session for Phase 6 spatial effect support on API 26+.
internal class AndroidAudioEffectsBackend(
    audioSessionId: Int,
) : AudioEffectsBackend {
    private var equalizer: Equalizer? = createEqualizer(audioSessionId)
    private var bassBoost: BassBoost? = createBassBoost(audioSessionId)
    private var virtualizer: android.media.audiofx.Virtualizer? = createVirtualizer(audioSessionId)
    private var loudnessEnhancer: LoudnessEnhancer? = createLoudnessEnhancer(audioSessionId)

    override val capabilities: AudioEffectsCapabilities = readCapabilities()

    override fun setEqualizerEnabled(enabled: Boolean) {
        runDspCall("setEqualizerEnabled") {
            equalizer?.enabled = enabled
        }
    }

    override fun setBandLevel(
        bandIndex: Int,
        levelMb: Int,
    ) {
        val eq = equalizer ?: return
        if (bandIndex !in 0 until capabilities.bandCount) return
        val clamped = levelMb.coerceIn(capabilities.minBandLevelMb, capabilities.maxBandLevelMb).toShort()
        runDspCall("setBandLevel") {
            eq.setBandLevel(bandIndex.toShort(), clamped)
        }
    }

    override fun useSystemPreset(presetIndex: Int): List<Int>? {
        val eq = equalizer
        val valid = eq != null && presetIndex in capabilities.systemPresets.indices
        return if (!valid) {
            null
        } else {
            runDspCall("useSystemPreset") {
                eq.usePreset(presetIndex.toShort())
                List(capabilities.bandCount) { band ->
                    eq.getBandLevel(band.toShort()).toInt()
                }
            }
        }
    }

    override fun setBassBoostEnabled(enabled: Boolean) {
        runDspCall("setBassBoostEnabled") {
            bassBoost?.enabled = enabled
        }
    }

    override fun setBassBoostStrength(strength: Int) {
        val boost = bassBoost ?: return
        if (!boost.strengthSupported) return
        runDspCall("setBassBoostStrength") {
            boost.setStrength(strength.toShort())
        }
    }

    override fun setVirtualizerEnabled(enabled: Boolean) {
        runDspCall("setVirtualizerEnabled") {
            virtualizer?.enabled = enabled
        }
    }

    override fun setVirtualizerStrength(strength: Int) {
        val virt = virtualizer ?: return
        if (!virt.strengthSupported) return
        runDspCall("setVirtualizerStrength") {
            virt.setStrength(strength.toShort())
        }
    }

    override fun setLoudnessEnhancerEnabled(enabled: Boolean) {
        runDspCall("setLoudnessEnhancerEnabled") {
            loudnessEnhancer?.enabled = enabled
        }
    }

    override fun setLoudnessGainMb(gainMb: Int) {
        val enhancer = loudnessEnhancer ?: return
        val clamped = gainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB)
        runDspCall("setLoudnessGainMb") {
            enhancer.setTargetGain(clamped)
        }
    }

    override fun release() {
        runDspCall("releaseEqualizer") { equalizer?.release() }
        equalizer = null
        runDspCall("releaseBassBoost") { bassBoost?.release() }
        bassBoost = null
        runDspCall("releaseVirtualizer") { virtualizer?.release() }
        virtualizer = null
        runDspCall("releaseLoudnessEnhancer") { loudnessEnhancer?.release() }
        loudnessEnhancer = null
    }

    private fun readCapabilities(): AudioEffectsCapabilities {
        val eq = equalizer
        if (eq == null) {
            return AudioEffectsCapabilities(
                equalizerSupported = false,
                bassBoostSupported = bassBoost?.strengthSupported == true,
                virtualizerSupported = virtualizer?.strengthSupported == true,
                loudnessEnhancerSupported = loudnessEnhancer != null,
            )
        }
        return runDspCall("readCapabilities") {
            val bandCount = eq.numberOfBands.toInt().coerceAtLeast(1)
            val range = eq.bandLevelRange
            val minMb = range.getOrNull(0)?.toInt() ?: DEFAULT_MIN_BAND_LEVEL_MB
            val maxMb = range.getOrNull(1)?.toInt() ?: DEFAULT_MAX_BAND_LEVEL_MB
            val frequencies =
                List(bandCount) { band ->
                    eq.getCenterFreq(band.toShort()) / MILLIHERTZ_PER_HZ
                }
            val presetCount = eq.numberOfPresets.toInt().coerceAtLeast(0)
            val presets =
                List(presetCount) { index ->
                    eq.getPresetName(index.toShort()).orEmpty().ifBlank { "Preset ${index + 1}" }
                }

            AudioEffectsCapabilities(
                bandCount = bandCount,
                minBandLevelMb = minMb,
                maxBandLevelMb = maxMb.coerceAtLeast(minMb),
                centerFrequenciesHz = frequencies.ifEmpty { DEFAULT_BAND_FREQUENCIES_HZ },
                systemPresets = presets,
                equalizerSupported = true,
                bassBoostSupported = bassBoost?.strengthSupported == true,
                virtualizerSupported = virtualizer?.strengthSupported == true,
                loudnessEnhancerSupported = loudnessEnhancer != null,
            )
        } ?: AudioEffectsCapabilities(
            equalizerSupported = false,
            bassBoostSupported = bassBoost?.strengthSupported == true,
            virtualizerSupported = virtualizer?.strengthSupported == true,
            loudnessEnhancerSupported = loudnessEnhancer != null,
        )
    }

    private fun createEqualizer(sessionId: Int): Equalizer? =
        runDspCreation("Equalizer", sessionId) {
            Equalizer(0, sessionId)
        }

    private fun createBassBoost(sessionId: Int): BassBoost? =
        runDspCreation("BassBoost", sessionId) {
            BassBoost(0, sessionId)
        }

    private fun createVirtualizer(sessionId: Int): android.media.audiofx.Virtualizer? =
        runDspCreation("Virtualizer", sessionId) {
            android.media.audiofx.Virtualizer(0, sessionId)
        }

    private fun createLoudnessEnhancer(sessionId: Int): LoudnessEnhancer? =
        runDspCreation("LoudnessEnhancer", sessionId) {
            LoudnessEnhancer(sessionId)
        }

    private inline fun <T> runDspCreation(
        nodeName: String,
        sessionId: Int,
        block: () -> T,
    ): T? =
        try {
            block()
        } catch (exception: IllegalStateException) {
            Timber.w(exception, "DSP %s unavailable for audioSessionId=%d", nodeName, sessionId)
            null
        } catch (exception: IllegalArgumentException) {
            Timber.w(exception, "DSP %s invalid args for audioSessionId=%d", nodeName, sessionId)
            null
        } catch (exception: UnsupportedOperationException) {
            Timber.w(exception, "DSP %s unsupported for audioSessionId=%d", nodeName, sessionId)
            null
        }

    private inline fun <T> runDspCall(
        operation: String,
        block: () -> T,
    ): T? =
        try {
            block()
        } catch (exception: IllegalStateException) {
            Timber.w(exception, "DSP operation %s failed (state)", operation)
            null
        } catch (exception: IllegalArgumentException) {
            Timber.w(exception, "DSP operation %s failed (args)", operation)
            null
        } catch (exception: UnsupportedOperationException) {
            Timber.w(exception, "DSP operation %s unsupported", operation)
            null
        }
}
