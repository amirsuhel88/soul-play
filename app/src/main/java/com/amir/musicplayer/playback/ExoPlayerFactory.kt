package com.amir.musicplayer.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

private const val MIN_BUFFER_MS = 15_000
private const val MAX_BUFFER_MS = 50_000
private const val BUFFER_FOR_PLAYBACK_MS = 1_000
private const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 2_000

/**
 * Isolated factory for building and configuring [ExoPlayer] instances for local music playback.
 *
 * Isolates Media3 `@UnstableApi` opt-ins (`DefaultLoadControl`, `AudioOffloadPreferences`,
 * `DefaultRenderersFactory`, `TeeAudioProcessor`) in one file per engineering standards.
 */
@Singleton
@OptIn(UnstableApi::class)
class ExoPlayerFactory
    @Inject
    constructor(
        private val spectrumBridge: PcmSpectrumBridge,
    ) {
        /** Creates a configured [ExoPlayer] with music audio attributes, focus, noisy, and offload settings. */
        fun create(
            context: Context,
            audioOffloadEnabled: Boolean,
        ): ExoPlayer {
            val audioAttributes =
                AudioAttributes
                    .Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build()

            val loadControl =
                DefaultLoadControl
                    .Builder()
                    .setBufferDurationsMs(
                        MIN_BUFFER_MS,
                        MAX_BUFFER_MS,
                        BUFFER_FOR_PLAYBACK_MS,
                        BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
                    ).build()

            val teeSink =
                object : TeeAudioProcessor.AudioBufferSink {
                    @Volatile
                    private var channelCount: Int = 2

                    @Volatile
                    private var encoding: Int = C.ENCODING_PCM_16BIT

                    override fun flush(
                        sampleRateHz: Int,
                        channelCount: Int,
                        encoding: Int,
                    ) {
                        this.channelCount = channelCount
                        this.encoding = encoding
                    }

                    override fun handleBuffer(buffer: ByteBuffer) {
                        if (encoding == C.ENCODING_PCM_16BIT) {
                            spectrumBridge.onPcmBuffer(buffer = buffer, channelCount = channelCount)
                        }
                    }
                }

            val renderersFactory =
                object : DefaultRenderersFactory(context) {
                    override fun buildAudioSink(
                        context: Context,
                        enableFloatOutput: Boolean,
                        enableAudioTrackPlaybackParams: Boolean,
                    ): AudioSink =
                        DefaultAudioSink
                            .Builder(context)
                            .setEnableFloatOutput(enableFloatOutput)
                            .setAudioProcessors(arrayOf(TeeAudioProcessor(teeSink)))
                            .build()
                }

            return ExoPlayer
                .Builder(context, renderersFactory)
                // Let ExoPlayer manage transient/permanent audio focus and ducking directly.
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .setLoadControl(loadControl)
                .build()
                .apply {
                    repeatMode = Player.REPEAT_MODE_OFF
                    applyAudioOffloadPreference(player = this, enabled = audioOffloadEnabled)
                }
        }

        /** Updates [ExoPlayer] track selection parameters to enable or disable hardware audio offload. */
        fun applyAudioOffloadPreference(
            player: ExoPlayer,
            enabled: Boolean,
        ) {
            val offloadMode =
                if (enabled) {
                    AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                } else {
                    AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
                }
            val offloadPreferences =
                AudioOffloadPreferences
                    .Builder()
                    .setAudioOffloadMode(offloadMode)
                    .setIsGaplessSupportRequired(true)
                    .build()

            player.trackSelectionParameters =
                player.trackSelectionParameters
                    .buildUpon()
                    .setAudioOffloadPreferences(offloadPreferences)
                    .build()
        }
    }
