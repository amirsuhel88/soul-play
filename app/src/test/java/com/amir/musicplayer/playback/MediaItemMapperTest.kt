package com.amir.musicplayer.playback

import com.amir.musicplayer.testing.aTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaItemMapperTest {
    @Test
    fun `track round-trips through media item and back`() {
        val original =
            aTrack(
                id = 99L,
                title = "Midnight City",
                artistId = 12L,
                artistName = "M83",
                albumId = 34L,
                albumTitle = "Hurry Up",
                durationMs = 243_000L,
                trackNumber = 2,
                discNumber = 1,
                year = 2011,
                isFavorite = true,
            ).copy(
                mimeType = "audio/flac",
                sizeBytes = 40_000_000L,
                dateAddedSec = 1_700_000_000L,
                dateModifiedSec = 1_700_000_500L,
                albumArtUri = "content://media/external/audio/albumart/34",
            )

        val mediaItem = original.toMediaItem()
        val restored = mediaItem.toTrackOrNull()

        assertNotNull(restored)
        assertEquals(original, restored)
    }

    @Test
    fun `invalid non-numeric media id returns null track`() {
        val item =
            androidx.media3.common.MediaItem
                .Builder()
                .setMediaId("not-a-number")
                .build()

        assertNull(item.toTrackOrNull())
    }
}
