package com.amir.musicplayer.data.lyrics

import com.amir.musicplayer.domain.model.LyricsSource
import com.amir.musicplayer.domain.model.TrackLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
    private val parser = LrcParser()

    @Test
    fun `parses standard multi-timestamp sorted lrc with offset and binary search`() {
        val raw =
            """
            [ar:Test Artist]
            [ti:Test Song]
            [offset:250]
            [00:10.50][00:30.00]Chorus line
            [00:05.125]Opening verse
            """.trimIndent()

        val result = parser.parse(raw, syncedSource = LyricsSource.SIDECAR_LRC)
        assertTrue(result is TrackLyrics.Synchronized)
        val synced = result as TrackLyrics.Synchronized

        assertEquals(250L, synced.offsetMs)
        assertEquals(3, synced.lines.size)
        assertEquals(5_125L, synced.lines[0].timestampMs)
        assertEquals("Opening verse", synced.lines[0].text)
        assertEquals(10_500L, synced.lines[1].timestampMs)
        assertEquals("Chorus line", synced.lines[1].text)
        assertEquals(30_000L, synced.lines[2].timestampMs)

        // With +250ms offset, effective position is positionMs - 250ms
        assertEquals(-1, synced.activeLineIndexAt(5_300L))
        assertEquals(0, synced.activeLineIndexAt(5_375L))
        assertEquals(0, synced.activeLineIndexAt(10_700L))
        assertEquals(1, synced.activeLineIndexAt(10_750L))
        assertEquals(2, synced.activeLineIndexAt(45_000L))
    }

    @Test
    fun `parses enhanced word-level lrc tags and resolves active word by binary search`() {
        val raw = "[00:12.00]<00:12.00>Hello <00:12.40>bright <00:12.90>world"
        val result = parser.parse(raw, syncedSource = LyricsSource.IMPORTED_LRC) as TrackLyrics.Synchronized

        assertEquals(1, result.lines.size)
        val line = result.lines.first()
        assertEquals("Hello bright world", line.text)
        assertEquals(3, line.words.size)
        assertEquals(12_000L, line.words[0].timestampMs)
        assertEquals("Hello ", line.words[0].text)
        assertEquals(12_400L, line.words[1].timestampMs)
        assertEquals(12_900L, line.words[2].timestampMs)

        assertEquals(-1, result.activeWordIndexAt(0, 11_999L))
        assertEquals(0, result.activeWordIndexAt(0, 12_100L))
        assertEquals(1, result.activeWordIndexAt(0, 12_500L))
        assertEquals(2, result.activeWordIndexAt(0, 13_200L))
    }

    @Test
    fun `falls back to unsynchronized when no timestamps exist and unavailable when blank`() {
        val plain =
            """
            Line one
            Line two
            """.trimIndent()

        val unsynced = parser.parse(plain, syncedSource = LyricsSource.EMBEDDED_SYNCED)
        assertTrue(unsynced is TrackLyrics.Unsynchronized)
        assertEquals(listOf("Line one", "Line two"), (unsynced as TrackLyrics.Unsynchronized).lines)

        assertEquals(TrackLyrics.Unavailable, parser.parse("   \n  ", syncedSource = LyricsSource.SIDECAR_LRC))
    }

    @Test
    fun `handles negative offsets, hours format, 1 and 3 digit fractions, empty timed lines, and CRLF`() {
        val raw =
            """
            [offset:-500]
            [01:02:03.4]Hour mark
            [00:01.5]One digit fraction
            [00:02.005]Three digit fraction
            [00:03.00]
            [00:01.000]Earlier line
            """.trimIndent().replace("\n", "\r\n")

        val synced = parser.parse(raw, syncedSource = LyricsSource.SIDECAR_LRC) as TrackLyrics.Synchronized

        assertEquals(-500L, synced.offsetMs)
        assertEquals(5, synced.lines.size)
        assertEquals(1_000L, synced.lines[0].timestampMs)
        assertEquals("Earlier line", synced.lines[0].text)
        assertEquals(1_500L, synced.lines[1].timestampMs)
        assertEquals(2_005L, synced.lines[2].timestampMs)
        assertEquals(3_000L, synced.lines[3].timestampMs)
        assertEquals("", synced.lines[3].text)
        assertEquals(3_723_400L, synced.lines[4].timestampMs)

        // With -500ms offset, effective position is positionMs - (-500ms) = positionMs + 500ms.
        assertEquals(0, synced.activeLineIndexAt(500L))
        assertEquals(-1, synced.activeLineIndexAt(-1_000L))
    }
}
