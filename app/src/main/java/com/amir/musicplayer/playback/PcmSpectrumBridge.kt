package com.amir.musicplayer.playback

import android.os.SystemClock
import com.amir.musicplayer.ui.visualizer.FftEngine
import com.amir.musicplayer.ui.visualizer.VISUALIZER_BAND_COUNT
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

private const val PCM_STALE_WINDOW_MS = 350L
private const val PCM_MAX_AMPLITUDE = 32_768f
private const val SAMPLE_WINDOW = 128
private const val NOT_INITIALIZED_MS = -1L

/**
 * Lock-free bridge transferring 16-bit PCM buffers from ExoPlayer's audio pipeline into 64-band
 * FFT spectrum snapshots without allocating on the UI thread or requesting `RECORD_AUDIO`.
 */
@Singleton
class PcmSpectrumBridge
    @Inject
    constructor() {
        private val latestBands = AtomicReference(FloatArray(VISUALIZER_BAND_COUNT))
        private val lastUpdateElapsedMs = AtomicLong(NOT_INITIALIZED_MS)
        private val scratchSamples = FloatArray(SAMPLE_WINDOW)

        /**
         * Copies the latest 64-band magnitudes into [destination] and returns `true` when live
         * PCM frames were received recently (i.e., hardware offload is not bypassing the pipeline).
         */
        fun readLatestBands(destination: FloatArray): Boolean {
            val lastMs = lastUpdateElapsedMs.get()
            val isFresh = lastMs >= 0L && (SystemClock.elapsedRealtime() - lastMs) <= PCM_STALE_WINDOW_MS
            if (isFresh) {
                val snapshot = latestBands.get()
                snapshot.copyInto(destination = destination, endIndex = minOf(snapshot.size, destination.size))
            }
            return isFresh
        }

        /** Resets live spectrum state when playback stops or the service tears down. */
        fun clear() {
            lastUpdateElapsedMs.set(NOT_INITIALIZED_MS)
            latestBands.set(FloatArray(VISUALIZER_BAND_COUNT))
        }

        /** Processes incoming 16-bit little-endian PCM [buffer] with [channelCount] channels. */
        fun onPcmBuffer(
            buffer: ByteBuffer,
            channelCount: Int,
        ) {
            if (channelCount <= 0) return
            val view = buffer.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
            val totalShorts = view.remaining() / 2
            val frameCount = minOf(totalShorts / channelCount, SAMPLE_WINDOW)
            if (frameCount <= 0) return

            for (frame in 0 until frameCount) {
                var sum = 0f
                for (ch in 0 until channelCount) {
                    sum += view.short.toFloat() / PCM_MAX_AMPLITUDE
                }
                scratchSamples[frame] = sum / channelCount
            }

            val nextBands = FloatArray(VISUALIZER_BAND_COUNT)
            FftEngine.computeBands(
                monoSamples = scratchSamples,
                sampleCount = frameCount,
                outBands = nextBands,
            )
            latestBands.set(nextBands)
            lastUpdateElapsedMs.set(SystemClock.elapsedRealtime())
        }
    }
