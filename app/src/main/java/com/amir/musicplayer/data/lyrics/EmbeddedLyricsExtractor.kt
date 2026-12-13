package com.amir.musicplayer.data.lyrics

import android.content.ContentResolver
import androidx.core.net.toUri
import com.amir.musicplayer.domain.model.LyricLine
import com.amir.musicplayer.domain.model.LyricsSource
import com.amir.musicplayer.domain.model.TrackLyrics
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.charset.Charset
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_METADATA_BYTES = 4 * 1024 * 1024
private const val BUFFER_PEEK_BYTES = 65_536
private const val HEADER_PEEK_BYTES = 16
private const val ID3_HEADER_SIZE = 10
private const val ID3_FRAME_HEADER_SIZE = 10
private const val ID3_TAG_SIZE_OFFSET = 6
private const val ID3_VERSION_OFFSET = 3
private const val ID3_FLAGS_OFFSET = 5
private const val ID3_FRAME_ID_BYTES = 4
private const val ID3_FRAME_SIZE_OFFSET = 4
private const val ID3_FRAME_FLAGS_HIGH_OFFSET = 8
private const val ID3_FRAME_FLAGS_LOW_OFFSET = 9
private const val ID3_FLAG_UNSYNC = 0x80
private const val ID3_FLAG_EXTENDED = 0x40
private const val ID3_FRAME_FLAG_UNSYNC = 0x02
private const val ID3_VERSION_3 = 3
private const val ID3_VERSION_4 = 4
private const val EXT_SIZE_HEADER_PADDING = 4
private const val INT32_BYTES = 4
private const val UINT32_MASK = 0xFFFF_FFFFL
private const val BYTE_INDEX_0 = 0
private const val BYTE_INDEX_1 = 1
private const val BYTE_INDEX_2 = 2
private const val BYTE_INDEX_3 = 3
private const val BYTE_INDEX_4 = 4
private const val BYTE_INDEX_5 = 5
private const val BYTE_INDEX_6 = 6
private const val BYTE_INDEX_7 = 7
private const val SYNCHSAFE_SHIFT_3 = 21
private const val SYNCHSAFE_SHIFT_2 = 14
private const val SYNCHSAFE_SHIFT_1 = 7
private const val SYNCHSAFE_MASK = 0x7F
private const val BYTE_MASK = 0xFF
private const val SHIFT_24 = 24
private const val SHIFT_16 = 16
private const val SHIFT_8 = 8
private const val ENCODING_ISO_8859_1 = 0
private const val ENCODING_UTF_16_BOM = 1
private const val ENCODING_UTF_16_BE = 2
private const val ENCODING_UTF_8 = 3
private const val SYLT_MIN_HEADER = 6
private const val SYLT_TIMESTAMP_FORMAT_OFFSET = 4
private const val SYLT_TIMESTAMP_MS = 2
private const val SYLT_TIMESTAMP_BYTES = 4
private const val USLT_MIN_HEADER = 4
private const val FLAC_HEADER_SIZE = 4
private const val FLAC_BLOCK_HEADER_SIZE = 4
private const val FLAC_LAST_BLOCK_BIT = 0x80
private const val FLAC_BLOCK_TYPE_MASK = 0x7F
private const val FLAC_VORBIS_COMMENT_TYPE = 4
private const val VORBIS_MIN_HEADER_BYTES = 8
private const val MAX_VORBIS_COMMENTS = 512
private const val MP4_HEADER_SIZE = 8
private const val MP4_FULLBOX_SKIP = 4
private const val MP4_DATA_HEADER_SKIP = 8

/**
 * Extracts embedded lyrics from MP3 ID3v2 (`SYLT`, `USLT`), FLAC Vorbis comments (`LYRICS`,
 * `SYNCEDLYRICS`, `UNSYNCEDLYRICS`), and MP4/M4A (`©lyr`) containers.
 */
@Singleton
class EmbeddedLyricsExtractor
    @Inject
    constructor(
        private val contentResolver: ContentResolver,
        private val lrcParser: LrcParser,
    ) {
        fun extractFromUri(uriString: String): TrackLyrics {
            val uri = runCatching { uriString.toUri() }.getOrNull() ?: return TrackLyrics.Unavailable
            return runCatching {
                contentResolver.openInputStream(uri)?.use { stream ->
                    extractFromStream(stream)
                } ?: TrackLyrics.Unavailable
            }.getOrElse { error ->
                Timber.d(error, "Unable to read embedded lyrics from URI")
                TrackLyrics.Unavailable
            }
        }

        internal fun extractFromStream(inputStream: InputStream): TrackLyrics {
            val buffered = BufferedInputStream(inputStream, BUFFER_PEEK_BYTES)
            buffered.mark(HEADER_PEEK_BYTES)
            val header = ByteArray(HEADER_PEEK_BYTES)
            val read = readUpTo(buffered, header, HEADER_PEEK_BYTES)
            if (read < FLAC_HEADER_SIZE) return TrackLyrics.Unavailable
            buffered.reset()

            return when {
                isId3Header(header) -> parseId3v2(buffered)
                isFlacHeader(header) -> parseFlac(buffered)
                read >= MP4_HEADER_SIZE && isMp4Header(header) -> parseMp4(buffered)
                else -> TrackLyrics.Unavailable
            }
        }

        private fun isId3Header(header: ByteArray): Boolean =
            header[BYTE_INDEX_0] == 'I'.code.toByte() &&
                header[BYTE_INDEX_1] == 'D'.code.toByte() &&
                header[BYTE_INDEX_2] == '3'.code.toByte()

        private fun isFlacHeader(header: ByteArray): Boolean =
            header[BYTE_INDEX_0] == 'f'.code.toByte() &&
                header[BYTE_INDEX_1] == 'L'.code.toByte() &&
                header[BYTE_INDEX_2] == 'a'.code.toByte() &&
                header[BYTE_INDEX_3] == 'C'.code.toByte()

        private fun isMp4Header(header: ByteArray): Boolean =
            header[BYTE_INDEX_4] == 'f'.code.toByte() &&
                header[BYTE_INDEX_5] == 't'.code.toByte() &&
                header[BYTE_INDEX_6] == 'y'.code.toByte() &&
                header[BYTE_INDEX_7] == 'p'.code.toByte()

        private fun parseId3v2(stream: InputStream): TrackLyrics {
            val header = readExactOrNull(stream, ID3_HEADER_SIZE)
            val majorVersion = header?.get(ID3_VERSION_OFFSET)?.toInt()?.and(BYTE_MASK) ?: 0
            val flags = header?.get(ID3_FLAGS_OFFSET)?.toInt()?.and(BYTE_MASK) ?: 0
            val tagSize =
                if (header != null) {
                    readSynchsafeInt(header, ID3_TAG_SIZE_OFFSET).coerceAtMost(MAX_METADATA_BYTES)
                } else {
                    0
                }
            val supportedVersion = majorVersion == ID3_VERSION_3 || majorVersion == ID3_VERSION_4
            val rawTag = if (supportedVersion && tagSize > 0) readExactOrNull(stream, tagSize) else null
            return if (rawTag == null) {
                TrackLyrics.Unavailable
            } else {
                val tagData =
                    if ((flags and ID3_FLAG_UNSYNC) != 0 && majorVersion == ID3_VERSION_3) {
                        removeUnsynchronisation(rawTag)
                    } else {
                        rawTag
                    }
                val startCursor = skipId3ExtendedHeader(tagData, majorVersion, flags)
                scanId3Frames(tagData, startCursor, majorVersion)
            }
        }

        private fun skipId3ExtendedHeader(
            tagData: ByteArray,
            majorVersion: Int,
            flags: Int,
        ): Int {
            val hasExt = (flags and ID3_FLAG_EXTENDED) != 0 && INT32_BYTES <= tagData.size
            if (!hasExt) return 0
            val extSize =
                if (majorVersion == ID3_VERSION_4) {
                    readSynchsafeInt(tagData, 0)
                } else {
                    readBigEndianInt(tagData, 0) + EXT_SIZE_HEADER_PADDING
                }
            return if (extSize > 0 && extSize <= tagData.size) extSize else 0
        }

        private fun scanId3Frames(
            tagData: ByteArray,
            startCursor: Int,
            majorVersion: Int,
        ): TrackLyrics {
            var cursor = startCursor
            var synced: TrackLyrics.Synchronized? = null
            var fallback: TrackLyrics = TrackLyrics.Unavailable
            var keepScanning = true

            while (keepScanning && cursor + ID3_FRAME_HEADER_SIZE <= tagData.size) {
                val frameHeader = readNextId3Frame(tagData, cursor, majorVersion)
                if (frameHeader == null) {
                    keepScanning = false
                } else {
                    cursor = frameHeader.nextCursor
                    val frameResult = parseId3FrameBody(frameHeader.id, frameHeader.payload)
                    if (frameResult is TrackLyrics.Synchronized) {
                        synced = frameResult
                        keepScanning = false
                    } else if (frameResult is TrackLyrics.Unsynchronized && fallback is TrackLyrics.Unavailable) {
                        fallback = frameResult
                    }
                }
            }
            return synced ?: fallback
        }

        private fun readNextId3Frame(
            tagData: ByteArray,
            cursor: Int,
            majorVersion: Int,
        ): Id3Frame? {
            if (tagData[cursor].toInt() == 0) return null
            val frameId = String(tagData, cursor, ID3_FRAME_ID_BYTES, Charsets.ISO_8859_1)
            val rawFrameSize =
                if (majorVersion == ID3_VERSION_4) {
                    readSynchsafeInt(tagData, cursor + ID3_FRAME_SIZE_OFFSET)
                } else {
                    readBigEndianInt(tagData, cursor + ID3_FRAME_SIZE_OFFSET)
                }
            val bodyStart = cursor + ID3_FRAME_HEADER_SIZE
            val validBounds =
                rawFrameSize > 0 &&
                    bodyStart.toLong() + rawFrameSize.toLong() <= tagData.size.toLong()
            return if (!validBounds) {
                null
            } else {
                val frameFlags =
                    ((tagData[cursor + ID3_FRAME_FLAGS_HIGH_OFFSET].toInt() and BYTE_MASK) shl SHIFT_8) or
                        (tagData[cursor + ID3_FRAME_FLAGS_LOW_OFFSET].toInt() and BYTE_MASK)
                val frameBytes = tagData.copyOfRange(bodyStart, bodyStart + rawFrameSize)
                val payload =
                    if (majorVersion == ID3_VERSION_4 && (frameFlags and ID3_FRAME_FLAG_UNSYNC) != 0) {
                        removeUnsynchronisation(frameBytes)
                    } else {
                        frameBytes
                    }
                Id3Frame(id = frameId, payload = payload, nextCursor = bodyStart + rawFrameSize)
            }
        }

        private fun parseId3FrameBody(
            frameId: String,
            payload: ByteArray,
        ): TrackLyrics =
            when (frameId) {
                "SYLT" -> parseSyltFrame(payload)
                "USLT" -> parseUsltFrame(payload)
                else -> TrackLyrics.Unavailable
            }

        private fun parseSyltFrame(payload: ByteArray): TrackLyrics {
            val encoding = payload.getOrNull(0)?.toInt()?.and(BYTE_MASK) ?: return TrackLyrics.Unavailable
            val format = payload.getOrNull(SYLT_TIMESTAMP_FORMAT_OFFSET)?.toInt()?.and(BYTE_MASK)
            val descriptorEnd =
                if (payload.size > SYLT_MIN_HEADER && format == SYLT_TIMESTAMP_MS) {
                    findNullTerminatorEnd(payload, start = SYLT_MIN_HEADER, encoding = encoding)
                } else {
                    -1
                }
            return if (descriptorEnd < 0) {
                TrackLyrics.Unavailable
            } else {
                decodeSyltEntries(payload, descriptorEnd, encoding)
            }
        }

        private fun decodeSyltEntries(
            payload: ByteArray,
            startCursor: Int,
            encoding: Int,
        ): TrackLyrics {
            var cursor = startCursor
            val lines = mutableListOf<LyricLine>()
            val pendingBuilder = StringBuilder()
            var pendingTimestampMs: Long? = null
            var keepReading = true

            while (keepReading && cursor < payload.size) {
                val textEnd = findNullTerminatorEnd(payload, start = cursor, encoding = encoding)
                if (textEnd < 0 || textEnd + SYLT_TIMESTAMP_BYTES > payload.size) {
                    keepReading = false
                } else {
                    val piece = decodeText(payload, cursor, textEnd - terminatorWidth(encoding), encoding)
                    val timestampMs = readBigEndianUInt32(payload, textEnd)
                    cursor = textEnd + SYLT_TIMESTAMP_BYTES
                    pendingTimestampMs = appendSyltPiece(piece, timestampMs, lines, pendingBuilder, pendingTimestampMs)
                }
            }

            val trailing = pendingBuilder.toString().trim()
            if (trailing.isNotEmpty() && pendingTimestampMs != null) {
                lines.add(LyricLine(timestampMs = pendingTimestampMs, text = trailing))
            }
            return if (lines.isNotEmpty()) {
                TrackLyrics.Synchronized(lines.sortedBy { it.timestampMs }, LyricsSource.EMBEDDED_SYNCED)
            } else {
                TrackLyrics.Unavailable
            }
        }

        private fun appendSyltPiece(
            rawPiece: String,
            timestampMs: Long,
            lines: MutableList<LyricLine>,
            pendingBuilder: StringBuilder,
            currentPendingTs: Long?,
        ): Long? {
            if (!rawPiece.contains('\n') && !rawPiece.contains('\r')) {
                val trimmed = rawPiece.trim()
                if (trimmed.isNotEmpty()) {
                    lines.add(LyricLine(timestampMs = timestampMs, text = trimmed))
                }
                return currentPendingTs
            }

            var nextPendingTs = currentPendingTs
            val parts = rawPiece.replace("\r\n", "\n").replace('\r', '\n').split('\n')
            parts.forEachIndexed { idx, part ->
                nextPendingTs =
                    processSyltLinePart(
                        index = idx,
                        lastIndex = parts.lastIndex,
                        part = part,
                        timestampMs = timestampMs,
                        lines = lines,
                        pendingBuilder = pendingBuilder,
                        pendingTs = nextPendingTs,
                    )
            }
            return nextPendingTs
        }

        private fun processSyltLinePart(
            index: Int,
            lastIndex: Int,
            part: String,
            timestampMs: Long,
            lines: MutableList<LyricLine>,
            pendingBuilder: StringBuilder,
            pendingTs: Long?,
        ): Long? =
            when {
                index == 0 -> {
                    val resolvedTs = pendingTs ?: timestampMs
                    pendingBuilder.append(part)
                    val flushed = pendingBuilder.toString().trim()
                    if (flushed.isNotEmpty()) {
                        lines.add(LyricLine(timestampMs = resolvedTs, text = flushed))
                    }
                    pendingBuilder.clear()
                    null
                }
                index < lastIndex -> {
                    val trimmed = part.trim()
                    if (trimmed.isNotEmpty()) {
                        lines.add(LyricLine(timestampMs = timestampMs, text = trimmed))
                    }
                    pendingTs
                }
                part.isNotEmpty() -> {
                    pendingBuilder.append(part)
                    timestampMs
                }
                else -> pendingTs
            }

        private fun parseUsltFrame(payload: ByteArray): TrackLyrics {
            val bodyStart =
                if (payload.size > USLT_MIN_HEADER) {
                    val encoding = payload[0].toInt() and BYTE_MASK
                    findNullTerminatorEnd(payload, start = USLT_MIN_HEADER, encoding = encoding)
                } else {
                    -1
                }
            return if (bodyStart < 0 || bodyStart >= payload.size) {
                TrackLyrics.Unavailable
            } else {
                val encoding = payload[0].toInt() and BYTE_MASK
                lrcParser.parse(
                    rawText = decodeText(payload, bodyStart, payload.size, encoding),
                    syncedSource = LyricsSource.EMBEDDED_SYNCED,
                    fallbackSource = LyricsSource.EMBEDDED_UNSYNCED,
                )
            }
        }

        private fun parseFlac(stream: InputStream): TrackLyrics {
            val magic = readExactOrNull(stream, FLAC_HEADER_SIZE)
            if (magic == null || String(magic, Charsets.ISO_8859_1) != "fLaC") {
                return TrackLyrics.Unavailable
            }
            var totalRead = FLAC_HEADER_SIZE
            var result: TrackLyrics = TrackLyrics.Unavailable
            var keepReading = true

            while (keepReading && totalRead < MAX_METADATA_BYTES) {
                val blockHeader = readExactOrNull(stream, FLAC_BLOCK_HEADER_SIZE)
                if (blockHeader == null) {
                    keepReading = false
                } else {
                    totalRead += FLAC_BLOCK_HEADER_SIZE
                    val b0 = blockHeader[BYTE_INDEX_0].toInt() and BYTE_MASK
                    val isLast = (b0 and FLAC_LAST_BLOCK_BIT) != 0
                    val blockType = b0 and FLAC_BLOCK_TYPE_MASK
                    val length = readUInt24(blockHeader, BYTE_INDEX_1)

                    if (length < 0 || totalRead + length > MAX_METADATA_BYTES) {
                        keepReading = false
                    } else if (blockType == FLAC_VORBIS_COMMENT_TYPE) {
                        val blockData = readExactOrNull(stream, length)
                        result = if (blockData != null) parseVorbisComment(blockData) else TrackLyrics.Unavailable
                        keepReading = false
                    } else {
                        keepReading = !isLast && skipFully(stream, length.toLong())
                        totalRead += length
                    }
                }
            }
            return result
        }

        private fun parseVorbisComment(data: ByteArray): TrackLyrics {
            val commentsStart = locateVorbisCommentList(data) ?: return TrackLyrics.Unavailable
            var cursor = commentsStart.offset
            var syncedCandidate: TrackLyrics.Synchronized? = null
            var unsyncedCandidate: TrackLyrics.Unsynchronized? = null
            var remaining = commentsStart.count

            while (remaining > 0 && cursor + INT32_BYTES <= data.size) {
                remaining--
                val commentLen = readLittleEndianInt(data, cursor)
                cursor += INT32_BYTES
                if (commentLen <= 0 || cursor.toLong() + commentLen.toLong() > data.size.toLong()) {
                    remaining = 0
                } else {
                    val entry = String(data, cursor, commentLen, Charsets.UTF_8)
                    cursor += commentLen
                    val parsed = parseVorbisEntry(entry)
                    if (parsed is TrackLyrics.Synchronized && syncedCandidate == null) {
                        syncedCandidate = parsed
                    } else if (parsed is TrackLyrics.Unsynchronized && unsyncedCandidate == null) {
                        unsyncedCandidate = parsed
                    }
                }
            }
            return syncedCandidate ?: unsyncedCandidate ?: TrackLyrics.Unavailable
        }

        private fun locateVorbisCommentList(data: ByteArray): VorbisListHeader? {
            val vendorLen = if (data.size >= VORBIS_MIN_HEADER_BYTES) readLittleEndianInt(data, 0) else -1
            val countOffsetLong = INT32_BYTES.toLong() + vendorLen.toLong()
            val valid = vendorLen >= 0 && countOffsetLong + INT32_BYTES <= data.size.toLong()
            return if (!valid) {
                null
            } else {
                val countOffset = countOffsetLong.toInt()
                val count = readLittleEndianInt(data, countOffset).coerceIn(0, MAX_VORBIS_COMMENTS)
                VorbisListHeader(count = count, offset = countOffset + INT32_BYTES)
            }
        }

        private fun parseVorbisEntry(entry: String): TrackLyrics {
            val eqIndex = entry.indexOf('=')
            val key = if (eqIndex > 0) entry.substring(0, eqIndex).uppercase() else ""
            return if (key in VORBIS_LYRIC_KEYS) {
                lrcParser.parse(
                    rawText = entry.substring(eqIndex + 1),
                    syncedSource = LyricsSource.EMBEDDED_SYNCED,
                    fallbackSource = LyricsSource.EMBEDDED_UNSYNCED,
                )
            } else {
                TrackLyrics.Unavailable
            }
        }

        private fun parseMp4(stream: InputStream): TrackLyrics {
            var remainingBudget = MAX_METADATA_BYTES.toLong()
            var result: TrackLyrics = TrackLyrics.Unavailable
            var keepReading = true

            while (keepReading && remainingBudget > MP4_HEADER_SIZE) {
                val boxHeader = readExactOrNull(stream, MP4_HEADER_SIZE)
                if (boxHeader == null) {
                    keepReading = false
                } else {
                    remainingBudget -= MP4_HEADER_SIZE
                    val size = readBigEndianUInt32(boxHeader, 0)
                    val type = String(boxHeader, MP4_FULLBOX_SKIP, INT32_BYTES, Charsets.ISO_8859_1)
                    val payloadSize = size - MP4_HEADER_SIZE
                    if (size < MP4_HEADER_SIZE) {
                        keepReading = false
                    } else if (type == "moov" && payloadSize <= MAX_METADATA_BYTES) {
                        val moovBytes = readExactOrNull(stream, payloadSize.toInt())
                        if (moovBytes != null) {
                            result = findMp4LyricsInContainer(moovBytes, 0, moovBytes.size, MP4_LYRICS_PATH)
                        }
                        keepReading = false
                    } else {
                        keepReading = skipFully(stream, payloadSize)
                        remainingBudget -= payloadSize
                    }
                }
            }
            return result
        }

        private fun findMp4LyricsInContainer(
            data: ByteArray,
            start: Int,
            end: Int,
            targetPath: List<String>,
        ): TrackLyrics {
            if (targetPath.isEmpty()) return extractMp4DataAtom(data, start, end)

            val expectedType = targetPath.first()
            var cursor = start
            var found: TrackLyrics = TrackLyrics.Unavailable

            while (found is TrackLyrics.Unavailable && cursor + MP4_HEADER_SIZE <= end) {
                val sizeLong = readBigEndianUInt32(data, cursor)
                val type = String(data, cursor + MP4_FULLBOX_SKIP, INT32_BYTES, Charsets.ISO_8859_1)
                if (sizeLong < MP4_HEADER_SIZE || cursor.toLong() + sizeLong > end.toLong()) {
                    cursor = end
                } else {
                    val size = sizeLong.toInt()
                    if (type == expectedType) {
                        val extraSkip = if (type == "meta") MP4_FULLBOX_SKIP else 0
                        val childStart = cursor + MP4_HEADER_SIZE + extraSkip
                        if (childStart <= cursor + size) {
                            found = findMp4LyricsInContainer(data, childStart, cursor + size, targetPath.drop(1))
                        }
                    }
                    cursor += size
                }
            }
            return found
        }

        private fun extractMp4DataAtom(
            data: ByteArray,
            start: Int,
            end: Int,
        ): TrackLyrics {
            var cursor = start
            var extracted: TrackLyrics = TrackLyrics.Unavailable
            while (extracted is TrackLyrics.Unavailable && cursor + MP4_HEADER_SIZE <= end) {
                val sizeLong = readBigEndianUInt32(data, cursor)
                val type = String(data, cursor + MP4_FULLBOX_SKIP, INT32_BYTES, Charsets.ISO_8859_1)
                val textStart = cursor + MP4_HEADER_SIZE + MP4_DATA_HEADER_SKIP
                if (sizeLong < MP4_HEADER_SIZE || cursor.toLong() + sizeLong > end.toLong()) {
                    cursor = end
                } else {
                    val size = sizeLong.toInt()
                    if (type == "data" && textStart < cursor + size) {
                        val text = String(data, textStart, (cursor + size) - textStart, Charsets.UTF_8)
                        extracted =
                            lrcParser.parse(
                                rawText = text,
                                syncedSource = LyricsSource.EMBEDDED_SYNCED,
                                fallbackSource = LyricsSource.EMBEDDED_UNSYNCED,
                            )
                    }
                    cursor += size
                }
            }
            return extracted
        }

        private fun removeUnsynchronisation(bytes: ByteArray): ByteArray {
            val out = ArrayList<Byte>(bytes.size)
            var idx = 0
            while (idx < bytes.size) {
                val current = bytes[idx]
                out.add(current)
                val isUnsyncPair =
                    (current.toInt() and BYTE_MASK) == BYTE_MASK &&
                        idx + 1 < bytes.size &&
                        bytes[idx + 1].toInt() == 0
                idx += if (isUnsyncPair) 2 else 1
            }
            return out.toByteArray()
        }

        private fun terminatorWidth(encoding: Int): Int =
            if (encoding == ENCODING_UTF_16_BOM || encoding == ENCODING_UTF_16_BE) 2 else 1

        private fun findNullTerminatorEnd(
            bytes: ByteArray,
            start: Int,
            encoding: Int,
        ): Int {
            val isUtf16 = encoding == ENCODING_UTF_16_BOM || encoding == ENCODING_UTF_16_BE
            val step = if (isUtf16) 2 else 1
            var idx = start
            var foundEnd = -1
            while (foundEnd < 0 && idx + (step - 1) < bytes.size) {
                val isNull =
                    if (isUtf16) {
                        bytes[idx].toInt() == 0 && bytes[idx + 1].toInt() == 0
                    } else {
                        bytes[idx].toInt() == 0
                    }
                if (isNull) {
                    foundEnd = idx + step
                } else {
                    idx += step
                }
            }
            return foundEnd
        }

        private fun decodeText(
            bytes: ByteArray,
            start: Int,
            end: Int,
            encoding: Int,
        ): String {
            if (end <= start) return ""
            val charset: Charset =
                when (encoding) {
                    ENCODING_ISO_8859_1 -> Charsets.ISO_8859_1
                    ENCODING_UTF_16_BOM -> Charsets.UTF_16
                    ENCODING_UTF_16_BE -> Charsets.UTF_16BE
                    ENCODING_UTF_8 -> Charsets.UTF_8
                    else -> Charsets.UTF_8
                }
            return String(bytes, start, end - start, charset).trimEnd('\u0000')
        }

        private fun readUInt24(
            bytes: ByteArray,
            offset: Int,
        ): Int =
            ((bytes[offset].toInt() and BYTE_MASK) shl SHIFT_16) or
                ((bytes[offset + BYTE_INDEX_1].toInt() and BYTE_MASK) shl SHIFT_8) or
                (bytes[offset + BYTE_INDEX_2].toInt() and BYTE_MASK)

        private fun readSynchsafeInt(
            bytes: ByteArray,
            offset: Int,
        ): Int =
            ((bytes[offset].toInt() and SYNCHSAFE_MASK) shl SYNCHSAFE_SHIFT_3) or
                ((bytes[offset + BYTE_INDEX_1].toInt() and SYNCHSAFE_MASK) shl SYNCHSAFE_SHIFT_2) or
                ((bytes[offset + BYTE_INDEX_2].toInt() and SYNCHSAFE_MASK) shl SYNCHSAFE_SHIFT_1) or
                (bytes[offset + BYTE_INDEX_3].toInt() and SYNCHSAFE_MASK)

        private fun readBigEndianInt(
            bytes: ByteArray,
            offset: Int,
        ): Int =
            ((bytes[offset].toInt() and BYTE_MASK) shl SHIFT_24) or
                ((bytes[offset + BYTE_INDEX_1].toInt() and BYTE_MASK) shl SHIFT_16) or
                ((bytes[offset + BYTE_INDEX_2].toInt() and BYTE_MASK) shl SHIFT_8) or
                (bytes[offset + BYTE_INDEX_3].toInt() and BYTE_MASK)

        private fun readBigEndianUInt32(
            bytes: ByteArray,
            offset: Int,
        ): Long = readBigEndianInt(bytes, offset).toLong() and UINT32_MASK

        private fun readLittleEndianInt(
            bytes: ByteArray,
            offset: Int,
        ): Int =
            (bytes[offset].toInt() and BYTE_MASK) or
                ((bytes[offset + BYTE_INDEX_1].toInt() and BYTE_MASK) shl SHIFT_8) or
                ((bytes[offset + BYTE_INDEX_2].toInt() and BYTE_MASK) shl SHIFT_16) or
                ((bytes[offset + BYTE_INDEX_3].toInt() and BYTE_MASK) shl SHIFT_24)

        private fun readUpTo(
            stream: InputStream,
            buffer: ByteArray,
            count: Int,
        ): Int {
            var total = 0
            while (total < count) {
                val n = stream.read(buffer, total, count - total)
                if (n < 0) break
                total += n
            }
            return total
        }

        private fun readExactOrNull(
            stream: InputStream,
            count: Int,
        ): ByteArray? {
            if (count < 0) return null
            val buffer = ByteArray(count)
            val read = readUpTo(stream, buffer, count)
            return if (read == count) buffer else null
        }

        private fun skipFully(
            stream: InputStream,
            bytesToSkip: Long,
        ): Boolean {
            var remaining = bytesToSkip
            var success = true
            while (success && remaining > 0) {
                val skipped =
                    try {
                        stream.skip(remaining)
                    } catch (_: EOFException) {
                        0L
                    }
                if (skipped > 0) {
                    remaining -= skipped
                } else if (stream.read() >= 0) {
                    remaining--
                } else {
                    success = false
                }
            }
            return success
        }

        private data class Id3Frame(
            val id: String,
            val payload: ByteArray,
            val nextCursor: Int,
        )

        private data class VorbisListHeader(
            val count: Int,
            val offset: Int,
        )

        private companion object {
            val VORBIS_LYRIC_KEYS = setOf("LYRICS", "SYNCEDLYRICS", "UNSYNCEDLYRICS", "UNSYNCHRONIZEDLYRICS")
            val MP4_LYRICS_PATH = listOf("udta", "meta", "ilst", "\u00A9lyr")
        }
    }
