package com.amir.musicplayer.playback

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExoPlayerFactoryTest {
    @Test
    fun `configures music audio attributes, repeat off, and offload preferences`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val factory = ExoPlayerFactory(PcmSpectrumBridge())
        val player = factory.create(context = context, audioOffloadEnabled = true)
        try {
            assertEquals(C.USAGE_MEDIA, player.audioAttributes.usage)
            assertEquals(C.AUDIO_CONTENT_TYPE_MUSIC, player.audioAttributes.contentType)
            assertEquals(Player.REPEAT_MODE_OFF, player.repeatMode)
            assertEquals(
                AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED,
                player.trackSelectionParameters.audioOffloadPreferences.audioOffloadMode,
            )

            factory.applyAudioOffloadPreference(player = player, enabled = false)
            assertEquals(
                AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED,
                player.trackSelectionParameters.audioOffloadPreferences.audioOffloadMode,
            )
        } finally {
            player.release()
        }
    }
}
