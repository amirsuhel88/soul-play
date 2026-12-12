package com.amir.musicplayer.ui.visualizer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin

private const val FFT_SIZE = 128
const val VISUALIZER_BAND_COUNT = 64
private const val DB_FLOOR = -55f
private const val DB_RANGE = 55f
private const val LOG_EPSILON = 1e-6f
private const val FALLBACK_BASE_AMP = 0.18f
private const val FALLBACK_WAVE_AMP = 0.26f
private const val FALLBACK_MIN_BAND = 0.05f
private const val FALLBACK_SEED_MOD = 31L
private const val FALLBACK_SEED_STEP = 0.21f
private const val FALLBACK_ENV_SLOPE = 0.45f
private const val FALLBACK_FREQ_A = 3.1f
private const val FALLBACK_FREQ_B = 5.3f
private const val FALLBACK_SPATIAL_A = 10f
private const val FALLBACK_SPATIAL_B = 17f
private const val FALLBACK_WEIGHT_BASE = 0.5f
private const val FALLBACK_WEIGHT_A = 0.3f
private const val FALLBACK_WEIGHT_B = 0.2f

/**
 * Pure-Kotlin 128-point radix-2 FFT processor producing 64 normalized frequency band magnitudes.
 */
object FftEngine {
    private val hannWindow =
        FloatArray(FFT_SIZE) { i ->
            (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
        }

    /**
     * Computes [VISUALIZER_BAND_COUNT] normalized `[0f..1f]` frequency magnitudes from normalized
     * mono PCM samples (`[-1f..1f]`) into [outBands].
     */
    fun computeBands(
        monoSamples: FloatArray,
        sampleCount: Int,
        outBands: FloatArray,
    ) {
        require(outBands.size >= VISUALIZER_BAND_COUNT) {
            "Expected outBands size >= $VISUALIZER_BAND_COUNT"
        }
        if (sampleCount <= 0 || monoSamples.isEmpty()) {
            outBands.fill(0f, 0, VISUALIZER_BAND_COUNT)
            return
        }

        val real = FloatArray(FFT_SIZE)
        val imag = FloatArray(FFT_SIZE)
        val copyLen = minOf(sampleCount, monoSamples.size, FFT_SIZE)
        for (i in 0 until copyLen) {
            real[i] = monoSamples[i] * hannWindow[i]
        }

        fftRadix2(real = real, imag = imag)

        val normFactor = 2f / FFT_SIZE
        for (bin in 0 until VISUALIZER_BAND_COUNT) {
            val mag = hypot(real[bin], imag[bin]) * normFactor
            val db = 20f * (ln(mag + LOG_EPSILON) / ln(10f))
            outBands[bin] = ((db - DB_FLOOR) / DB_RANGE).coerceIn(0f, 1f)
        }
    }

    /**
     * Generates a smooth, track-seeded harmonic spectrum when live PCM is unavailable (e.g., when
     * hardware audio offload is active or in UI previews).
     */
    fun synthesizeFallbackBands(
        timeSec: Float,
        trackSeed: Long,
        outBands: FloatArray,
    ) {
        require(outBands.size >= VISUALIZER_BAND_COUNT) {
            "Expected outBands size >= $VISUALIZER_BAND_COUNT"
        }
        val phaseOffset = (trackSeed % FALLBACK_SEED_MOD) * FALLBACK_SEED_STEP
        for (i in 0 until VISUALIZER_BAND_COUNT) {
            val norm = i / VISUALIZER_BAND_COUNT.toFloat()
            val envelope = 1f - (norm * FALLBACK_ENV_SLOPE)
            val wave1 = sin(timeSec * FALLBACK_FREQ_A + norm * FALLBACK_SPATIAL_A + phaseOffset)
            val wave2 = cos(timeSec * FALLBACK_FREQ_B - norm * FALLBACK_SPATIAL_B + phaseOffset * FALLBACK_WEIGHT_BASE)
            val combined = FALLBACK_WEIGHT_BASE + FALLBACK_WEIGHT_A * wave1 + FALLBACK_WEIGHT_B * wave2
            val raw = FALLBACK_BASE_AMP + FALLBACK_WAVE_AMP * combined
            outBands[i] = (raw * envelope).coerceIn(FALLBACK_MIN_BAND, 1f)
        }
    }

    private fun fftRadix2(
        real: FloatArray,
        imag: FloatArray,
    ) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tmpR = real[i]
                real[i] = real[j]
                real[j] = tmpR
                val tmpI = imag[i]
                imag[i] = imag[j]
                imag[j] = tmpI
            }
        }

        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val angle = -2.0 * PI / len
            val wLenR = cos(angle).toFloat()
            val wLenI = sin(angle).toFloat()
            var start = 0
            while (start < n) {
                var wR = 1f
                var wI = 0f
                for (k in 0 until halfLen) {
                    val evenIdx = start + k
                    val oddIdx = evenIdx + halfLen
                    val tR = wR * real[oddIdx] - wI * imag[oddIdx]
                    val tI = wR * imag[oddIdx] + wI * real[oddIdx]
                    real[oddIdx] = real[evenIdx] - tR
                    imag[oddIdx] = imag[evenIdx] - tI
                    real[evenIdx] += tR
                    imag[evenIdx] += tI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                start += len
            }
            len = len shl 1
        }
    }
}
