package com.amir.musicplayer.testing

import com.amir.musicplayer.domain.model.AudioEffectsCapabilities
import com.amir.musicplayer.playback.dsp.AudioEffectsBackend
import com.amir.musicplayer.playback.dsp.AudioEffectsBackendFactory

class FakeAudioEffectsBackendFactory(
    private val capabilitiesProvider: (Int) -> AudioEffectsCapabilities = {
        AudioEffectsCapabilities(
            bandCount = 5,
            minBandLevelMb = -1_500,
            maxBandLevelMb = 1_500,
            centerFrequenciesHz = listOf(60, 230, 910, 3_600, 14_000),
            systemPresets = listOf("Normal", "Rock", "Pop"),
            equalizerSupported = true,
            bassBoostSupported = true,
            virtualizerSupported = true,
            loudnessEnhancerSupported = true,
        )
    },
) : AudioEffectsBackendFactory {
    val createdSessions = mutableListOf<FakeAudioEffectsBackend>()

    override fun create(audioSessionId: Int): AudioEffectsBackend {
        val backend = FakeAudioEffectsBackend(audioSessionId, capabilitiesProvider(audioSessionId))
        createdSessions += backend
        return backend
    }
}

class FakeAudioEffectsBackend(
    val audioSessionId: Int,
    override val capabilities: AudioEffectsCapabilities,
) : AudioEffectsBackend {
    var equalizerEnabled: Boolean = false
        private set
    val bandLevelsMb: MutableMap<Int, Int> = mutableMapOf()
    var bassBoostEnabled: Boolean = false
        private set
    var bassBoostStrength: Int = 0
        private set
    var virtualizerEnabled: Boolean = false
        private set
    var virtualizerStrength: Int = 0
        private set
    var loudnessEnabled: Boolean = false
        private set
    var loudnessGainMb: Int = 0
        private set
    var released: Boolean = false
        private set
    var applyCount: Int = 0
        private set
    var presetLevelsProvider: (Int) -> List<Int>? = { index ->
        when (index) {
            1 -> listOf(500, 200, -100, 300, 500)
            2 -> listOf(-100, 200, 400, 200, -100)
            else -> List(capabilities.bandCount) { 0 }
        }
    }

    override fun setEqualizerEnabled(enabled: Boolean) {
        equalizerEnabled = enabled
        applyCount += 1
    }

    override fun setBandLevel(
        bandIndex: Int,
        levelMb: Int,
    ) {
        bandLevelsMb[bandIndex] = levelMb
    }

    override fun useSystemPreset(presetIndex: Int): List<Int>? =
        presetLevelsProvider(presetIndex)?.also { levels ->
            levels.forEachIndexed { index, level ->
                bandLevelsMb[index] = level
            }
        }

    override fun setBassBoostEnabled(enabled: Boolean) {
        bassBoostEnabled = enabled
    }

    override fun setBassBoostStrength(strength: Int) {
        bassBoostStrength = strength
    }

    override fun setVirtualizerEnabled(enabled: Boolean) {
        virtualizerEnabled = enabled
    }

    override fun setVirtualizerStrength(strength: Int) {
        virtualizerStrength = strength
    }

    override fun setLoudnessEnhancerEnabled(enabled: Boolean) {
        loudnessEnabled = enabled
    }

    override fun setLoudnessGainMb(gainMb: Int) {
        loudnessGainMb = gainMb
    }

    override fun release() {
        released = true
    }
}
