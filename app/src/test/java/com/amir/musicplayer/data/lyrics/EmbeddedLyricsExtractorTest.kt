package com.amir.musicplayer.data.lyrics

import androidx.test.core.app.ApplicationProvider
import com.amir.musicplayer.domain.model.LyricsSource
import com.amir.musicplayer.domain.model.TrackLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EmbeddedLyricsExtractorTest {
    private val extractor =
        EmbeddedLyricsExtractor(
            contentResolver = ApplicationProvider.getApplicationContext<android.app.Application>().contentResolver,
            lrcParser = LrcParser(),
        )

    @Test
    fun `extracts synchronized ID3v2 SYLT frame with millisecond timestamps`() {
        val syltPayload =
            ByteArrayOutputStream()
                .apply {
                    write(3) // UTF-8
                    write("eng".toByteArray(Charsets.ISO_8859_1))
                    write(2) // milliseconds
                    write(1) // lyrics
                    write(0) // empty descriptor null terminator
                    write("First line".toByteArray(Charsets.UTF_8))
                    write(0)
                    writeIntBe(1_500)
                    write("Second line".toByteArray(Charsets.UTF_8))
                    write(0)
                    writeIntBe(4_200)
                }.toByteArray()

        val id3 = wrapId3v23Tag(frameId = "SYLT", payload = syltPayload)
        val result = extractor.extractFromStream(ByteArrayInputStream(id3))

        assertTrue(result is TrackLyrics.Synchronized)
        val synced = result as TrackLyrics.Synchronized
        assertEquals(LyricsSource.EMBEDDED_SYNCED, synced.source)
        assertEquals(2, synced.lines.size)
        assertEquals(1_500L, synced.lines[0].timestampMs)
        assertEquals("First line", synced.lines[0].text)
        assertEquals(4_200L, synced.lines[1].timestampMs)
        assertEquals("Second line", synced.lines[1].text)
    }

    @Test
    fun `extracts unsynchronized ID3v2 USLT frame and promotes LRC-in-USLT to synchronized`() {
        val usltPayload =
            ByteArrayOutputStream()
                .apply {
                    write(3) // UTF-8
                    write("eng".toByteArray(Charsets.ISO_8859_1))
                    write(0) // empty descriptor
                    write("[00:02.00]Embedded LRC".toByteArray(Charsets.UTF_8))
                }.toByteArray()

        val id3 = wrapId3v23Tag(frameId = "USLT", payload = usltPayload)
        val result = extractor.extractFromStream(ByteArrayInputStream(id3))

        assertTrue(result is TrackLyrics.Synchronized)
        val synced = result as TrackLyrics.Synchronized
        assertEquals(LyricsSource.EMBEDDED_SYNCED, synced.source)
        assertEquals(2_000L, synced.lines.first().timestampMs)
        assertEquals("Embedded LRC", synced.lines.first().text)
    }

    @Test
    fun `extracts FLAC Vorbis comment LYRICS block`() {
        val vendor = "SoulPlay"
        val comment = "LYRICS=Plain verse one\nPlain verse two"
        val vorbisBlock =
            ByteArrayOutputStream()
                .apply {
                    writeIntLe(vendor.length)
                    write(vendor.toByteArray(Charsets.UTF_8))
                    writeIntLe(1)
                    val commentBytes = comment.toByteArray(Charsets.UTF_8)
                    writeIntLe(commentBytes.size)
                    write(commentBytes)
                }.toByteArray()

        val flac =
            ByteArrayOutputStream()
                .apply {
                    write("fLaC".toByteArray(Charsets.ISO_8859_1))
                    write(0x84) // last block = true, type = 4 (VORBIS_COMMENT)
                    write((vorbisBlock.size ushr 16) and 0xFF)
                    write((vorbisBlock.size ushr 8) and 0xFF)
                    write(vorbisBlock.size and 0xFF)
                    write(vorbisBlock)
                }.toByteArray()

        val result = extractor.extractFromStream(ByteArrayInputStream(flac))
        assertTrue(result is TrackLyrics.Unsynchronized)
        val unsynced = result as TrackLyrics.Unsynchronized
        assertEquals(LyricsSource.EMBEDDED_UNSYNCED, unsynced.source)
        assertEquals(listOf("Plain verse one", "Plain verse two"), unsynced.lines)
    }

    @Test
    fun `returns Unavailable on corrupt or empty streams`() {
        assertEquals(
            TrackLyrics.Unavailable,
            extractor.extractFromStream(ByteArrayInputStream(byteArrayOf(1, 2, 3))),
        )
    }

    @Test
    fun `rejects integer-overflow corrupt ID3 frame and FLAC vorbis lengths without crashing`() {
        val overflowId3 =
            ByteArrayOutputStream()
                .apply {
                    write("ID3".toByteArray(Charsets.ISO_8859_1))
                    write(3)
                    write(0)
                    write(0)
                    writeSynchsafeInt(12)
                    write("USLT".toByteArray(Charsets.ISO_8859_1))
                    writeIntBe(Int.MAX_VALUE) // overflows bodyStart + rawFrameSize in 32-bit int math
                    write(0)
                    write(0)
                    write(byteArrayOf(0, 0))
                }.toByteArray()
        assertEquals(TrackLyrics.Unavailable, extractor.extractFromStream(ByteArrayInputStream(overflowId3)))

        val overflowFlac =
            ByteArrayOutputStream()
                .apply {
                    write("fLaC".toByteArray(Charsets.ISO_8859_1))
                    write(0x84)
                    write(0)
                    write(0)
                    write(12)
                    writeIntLe(Int.MAX_VALUE - 2) // overflows INT32_BYTES + vendorLen
                    writeIntLe(1)
                    writeIntLe(4)
                }.toByteArray()
        assertEquals(TrackLyrics.Unavailable, extractor.extractFromStream(ByteArrayInputStream(overflowFlac)))
    }

    @Test
    fun `extracts MP4 copyright-lyr atom and ignores overflow box sizes`() {
        val textBytes = "[00:04.00]MP4 lyrics".toByteArray(Charsets.UTF_8)
        val dataAtom = wrapMp4Atom("data", ByteArray(8) + textBytes)
        val lyrAtom = wrapMp4Atom("\u00A9lyr", dataAtom)
        val ilstAtom = wrapMp4Atom("ilst", lyrAtom)
        val metaAtom = wrapMp4Atom("meta", ByteArray(4) + ilstAtom)
        val udtaAtom = wrapMp4Atom("udta", metaAtom)
        val moovAtom = wrapMp4Atom("moov", udtaAtom)
        val mp4 =
            ByteArrayOutputStream()
                .apply {
                    write(wrapMp4Atom("ftyp", "isom\u0000\u0000\u0002\u0000".toByteArray(Charsets.ISO_8859_1)))
                    write(moovAtom)
                }.toByteArray()

        val result = extractor.extractFromStream(ByteArrayInputStream(mp4))
        assertTrue(result is TrackLyrics.Synchronized)
        val synced = result as TrackLyrics.Synchronized
        assertEquals(4_000L, synced.lines.first().timestampMs)
        assertEquals("MP4 lyrics", synced.lines.first().text)
    }

    private fun wrapMp4Atom(
        type: String,
        payload: ByteArray,
    ): ByteArray =
        ByteArrayOutputStream()
            .apply {
                writeIntBe(8 + payload.size)
                write(type.toByteArray(Charsets.ISO_8859_1))
                write(payload)
            }.toByteArray()

    private fun wrapId3v23Tag(
        frameId: String,
        payload: ByteArray,
    ): ByteArray {
        val frame =
            ByteArrayOutputStream()
                .apply {
                    write(frameId.toByteArray(Charsets.ISO_8859_1))
                    writeIntBe(payload.size)
                    write(0)
                    write(0)
                    write(payload)
                }.toByteArray()

        return ByteArrayOutputStream()
            .apply {
                write("ID3".toByteArray(Charsets.ISO_8859_1))
                write(3)
                write(0)
                write(0)
                writeSynchsafeInt(frame.size)
                write(frame)
            }.toByteArray()
    }

    private fun ByteArrayOutputStream.writeSynchsafeInt(value: Int) {
        write((value ushr 21) and 0x7F)
        write((value ushr 14) and 0x7F)
        write((value ushr 7) and 0x7F)
        write(value and 0x7F)
    }

    private fun ByteArrayOutputStream.writeIntBe(value: Int) {
        write((value ushr 24) and 0xFF)
        write((value ushr 16) and 0xFF)
        write((value ushr 8) and 0xFF)
        write(value and 0xFF)
    }

    private fun ByteArrayOutputStream.writeIntLe(value: Int) {
        write(value and 0xFF)
        write((value ushr 8) and 0xFF)
        write((value ushr 16) and 0xFF)
        write((value ushr 24) and 0xFF)
    }
}
