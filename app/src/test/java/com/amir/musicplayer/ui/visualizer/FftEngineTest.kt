package com.amir.musicplayer.ui.visualizer

import com.amir.musicplayer.playback.PcmSpectrumBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FftEngineTest {
    @Test
    fun `computeBands outputs zeros for silence and empty input`() {
        val out = FloatArray(VISUALIZER_BAND_COUNT) { 1f }
        FftEngine.computeBands(monoSamples = FloatArray(128), sampleCount = 128, outBands = out)
        assertTrue(out.all { it == 0f })

        FftEngine.computeBands(monoSamples = FloatArray(0), sampleCount = 0, outBands = out)
        assertTrue(out.all { it == 0f })
    }

    @Test
    fun `computeBands detects dominant bin for pure sine wave and stays within unit range`() {
        val targetBin = 8
        val samples =
            FloatArray(128) { i ->
                sin(2.0 * PI * targetBin * i / 128.0).toFloat()
            }
        val out = FloatArray(VISUALIZER_BAND_COUNT)

        FftEngine.computeBands(monoSamples = samples, sampleCount = samples.size, outBands = out)

        assertTrue(out.all { it in 0f..1f })
        val peakBin = out.indices.maxByOrNull { out[it] } ?: -1
        assertEquals(targetBin, peakBin)
        assertTrue(out[targetBin] > 0.7f)
    }

    @Test
    fun `synthesizeFallbackBands produces bounded smooth positive magnitudes`() {
        val out = FloatArray(VISUALIZER_BAND_COUNT)
        FftEngine.synthesizeFallbackBands(timeSec = 1.5f, trackSeed = 7L, outBands = out)
        assertTrue(out.all { it in 0.05f..1f })
    }

    @Test
    fun `PcmSpectrumBridge reads 16-bit PCM without mutating input buffer and clears cleanly`() {
        val bridge = PcmSpectrumBridge()
        val dest = FloatArray(VISUALIZER_BAND_COUNT)
        assertFalse(bridge.readLatestBands(dest))

        val pcm = ByteBuffer.allocate(128 * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 128) {
            val sample = (sin(2.0 * PI * 6 * i / 128.0) * 20_000.0).toInt().toShort()
            pcm.putShort(sample)
            pcm.putShort(sample)
        }
        pcm.flip()

        bridge.onPcmBuffer(buffer = pcm, channelCount = 2)
        assertEquals(0, pcm.position())
        assertTrue(bridge.readLatestBands(dest))
        assertTrue(dest[6] > 0.5f)

        bridge.clear()
        assertFalse(bridge.readLatestBands(dest))
    }
}
