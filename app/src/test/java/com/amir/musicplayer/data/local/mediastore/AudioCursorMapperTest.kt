package com.amir.musicplayer.data.local.mediastore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AudioCursorMapperTest {
    private fun baseRow(
        id: Long = 42L,
        title: String? = "Midnight Echo",
        artist: String? = "Neon Pulse",
        album: String? = "Horizon",
        durationMs: Long? = 185_000L,
        rawTrack: Int = 7,
        rawDisc: String? = null,
        mimeType: String? = "audio/mpeg",
        displayName: String? = "07_midnight_echo.mp3",
    ) = RawMediaStoreRow(
        id = id,
        contentUri = "content://media/external/audio/media/$id",
        title = title,
        artistId = 11L,
        artist = artist,
        albumId = 22L,
        album = album,
        durationMs = durationMs,
        rawTrack = rawTrack,
        rawDisc = rawDisc,
        year = 2025,
        mimeType = mimeType,
        sizeBytes = 5_000_000L,
        dateAddedSec = 1_700_000_000L,
        dateModifiedSec = 1_700_000_100L,
        displayName = displayName,
    )

    @Test
    fun `decodes packed disc and track numbers when rawTrack is 1000 or greater`() {
        val mapped =
            AudioCursorMapper.mapRow(
                row = baseRow(rawTrack = 2005, rawDisc = null),
                minDurationMs = 30_000L,
            )

        assertNotNull(mapped)
        assertEquals(2, mapped?.discNumber)
        assertEquals(5, mapped?.trackNumber)
    }

    @Test
    fun `prefers explicit DISC_NUMBER tag over packed prefix when available`() {
        val mapped =
            AudioCursorMapper.mapRow(
                row = baseRow(rawTrack = 1004, rawDisc = "3/4"),
                minDurationMs = 30_000L,
            )

        assertNotNull(mapped)
        assertEquals(3, mapped?.discNumber)
        assertEquals(4, mapped?.trackNumber)
    }

    @Test
    fun `replaces unknown artist tag and blank title with display name fallback`() {
        val mapped =
            AudioCursorMapper.mapRow(
                row =
                    baseRow(
                        title = "   ",
                        artist = "<unknown>",
                        album = "",
                        displayName = "ambient_rain.flac",
                    ),
                minDurationMs = 30_000L,
            )

        assertNotNull(mapped)
        assertEquals("Unknown Artist", mapped?.artistName)
        assertEquals("Unknown Album", mapped?.albumTitle)
        assertEquals("ambient_rain", mapped?.title)
    }

    @Test
    fun `skips rows below minimum duration or with null zero duration`() {
        assertNull(AudioCursorMapper.mapRow(baseRow(durationMs = null), minDurationMs = 30_000L))
        assertNull(AudioCursorMapper.mapRow(baseRow(durationMs = 0L), minDurationMs = 30_000L))
        assertNull(AudioCursorMapper.mapRow(baseRow(durationMs = 29_999L), minDurationMs = 30_000L))
        assertNotNull(AudioCursorMapper.mapRow(baseRow(durationMs = 30_000L), minDurationMs = 30_000L))
    }

    @Test
    fun `skips non-audio mime types while accepting standard audio and ogg`() {
        assertNull(AudioCursorMapper.mapRow(baseRow(mimeType = "video/mp4"), minDurationMs = 30_000L))
        assertNotNull(
            AudioCursorMapper.mapRow(baseRow(mimeType = "application/ogg"), minDurationMs = 30_000L),
        )
        assertNotNull(
            AudioCursorMapper.mapRow(baseRow(mimeType = "audio/flac"), minDurationMs = 30_000L),
        )
    }

    @Test
    fun `skips blank content URIs and replaces unknown title tags with display name or default`() {
        val blankUriRow = baseRow().copy(contentUri = "   ")
        assertNull(AudioCursorMapper.mapRow(blankUriRow, minDurationMs = 30_000L))

        val unknownTitleRow =
            baseRow(title = "<unknown>", displayName = null, artist = null, album = null)
        val mapped = AudioCursorMapper.mapRow(unknownTitleRow, minDurationMs = 30_000L)
        assertNotNull(mapped)
        assertEquals("Unknown Track", mapped?.title)
        assertEquals("Unknown Artist", mapped?.artistName)
        assertEquals("Unknown Album", mapped?.albumTitle)
    }

    @Test
    fun `resolves folder path and name from scoped RELATIVE_PATH and legacy DATA path`() {
        val scoped =
            AudioCursorMapper.mapRow(
                row = baseRow().copy(rawRelativePath = "Music/Synthwave/"),
                minDurationMs = 30_000L,
            )
        assertEquals("Music/Synthwave", scoped?.folderPath)
        assertEquals("Synthwave", scoped?.folderName)

        val legacy =
            AudioCursorMapper.mapRow(
                row =
                    baseRow().copy(
                        rawRelativePath = null,
                        rawDataPath = "/storage/emulated/0/Podcasts/Daily/episode.mp3",
                    ),
                minDurationMs = 30_000L,
            )
        assertEquals("Podcasts/Daily", legacy?.folderPath)
        assertEquals("Daily", legacy?.folderName)

        val fallback =
            AudioCursorMapper.mapRow(
                row = baseRow().copy(rawRelativePath = null, rawDataPath = null),
                minDurationMs = 30_000L,
            )
        assertEquals("", fallback?.folderPath)
        assertEquals("Internal Storage", fallback?.folderName)
    }
}
