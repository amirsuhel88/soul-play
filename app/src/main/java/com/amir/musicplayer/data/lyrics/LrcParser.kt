package com.amir.musicplayer.data.lyrics

import com.amir.musicplayer.domain.model.LyricLine
import com.amir.musicplayer.domain.model.LyricWord
import com.amir.musicplayer.domain.model.LyricsSource
import com.amir.musicplayer.domain.model.TrackLyrics
import javax.inject.Inject
import javax.inject.Singleton

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val MINUTES_PER_HOUR = 60L
private const val FRACTION_DIGITS = 3
private const val GROUP_HOURS = 1
private const val GROUP_MINUTES = 2
private const val GROUP_SECONDS = 3
private const val GROUP_FRACTION = 4

/**
 * Multi-format LRC parser supporting standard `[mm:ss.xx]`, millisecond `[mm:ss.xxx]`,
 * `[hh:mm:ss.xx]`, multi-timestamp lines, `[offset:]` metadata, enhanced word-level
 * `<mm:ss.xx>` karaoke tags, and plain unsynchronized lyrics fallback.
 */
@Singleton
class LrcParser
    @Inject
    constructor() {
        fun parse(
            rawText: String,
            syncedSource: LyricsSource,
            fallbackSource: LyricsSource = LyricsSource.EMBEDDED_UNSYNCED,
        ): TrackLyrics {
            val normalized = rawText.replace("\r\n", "\n").replace('\r', '\n')
            var offsetMs = 0L
            val timedLines = mutableListOf<LyricLine>()
            val plainFallbackLines = mutableListOf<String>()

            if (normalized.isNotBlank()) {
                normalized.lineSequence().forEach { rawLine ->
                    val parsedOffset = parseLineIntoCollections(rawLine.trim(), timedLines, plainFallbackLines)
                    if (parsedOffset != null) offsetMs = parsedOffset
                }
            }

            return when {
                timedLines.isNotEmpty() ->
                    TrackLyrics.Synchronized(
                        lines = timedLines.sortedBy { it.timestampMs },
                        source = syncedSource,
                        offsetMs = offsetMs,
                    )
                plainFallbackLines.isNotEmpty() ->
                    TrackLyrics.Unsynchronized(
                        lines = plainFallbackLines,
                        source = fallbackSource,
                    )
                else -> TrackLyrics.Unavailable
            }
        }

        private fun parseLineIntoCollections(
            trimmed: String,
            timedLines: MutableList<LyricLine>,
            plainFallbackLines: MutableList<String>,
        ): Long? {
            var updatedOffset: Long? = null
            if (trimmed.isNotEmpty()) {
                val parsedOffset = parseOffsetTag(trimmed)
                if (parsedOffset != null) {
                    updatedOffset = parsedOffset
                } else if (!METADATA_TAG_REGEX.matches(trimmed)) {
                    val timestamps = extractLineTimestamps(trimmed)
                    if (timestamps.isEmpty()) {
                        plainFallbackLines.add(trimmed)
                    } else {
                        val body = LINE_TIMESTAMP_REGEX.replace(trimmed, "").trim()
                        val (cleanText, words) = parseEnhancedWords(body)
                        timestamps.forEach { lineTs ->
                            timedLines.add(LyricLine(timestampMs = lineTs, text = cleanText, words = words))
                        }
                    }
                }
            }
            return updatedOffset
        }

        private fun parseOffsetTag(line: String): Long? {
            val match = OFFSET_TAG_REGEX.matchEntire(line) ?: return null
            return match.groupValues[1].trim().toLongOrNull()
        }

        private fun extractLineTimestamps(line: String): List<Long> =
            LINE_TIMESTAMP_REGEX
                .findAll(line)
                .mapNotNull { match ->
                    parseTimestampComponents(
                        hoursStr = match.groupValues[GROUP_HOURS],
                        minutesStr = match.groupValues[GROUP_MINUTES],
                        secondsStr = match.groupValues[GROUP_SECONDS],
                        fractionStr = match.groupValues[GROUP_FRACTION],
                    )
                }.toList()

        private fun parseEnhancedWords(body: String): Pair<String, List<LyricWord>> {
            val matches = WORD_TIMESTAMP_REGEX.findAll(body).toList()
            if (matches.isEmpty()) {
                return body to emptyList()
            }

            val words = mutableListOf<LyricWord>()
            val plainBuilder = StringBuilder()
            val prefix = body.substring(0, matches.first().range.first)
            if (prefix.isNotEmpty()) {
                plainBuilder.append(prefix)
            }

            matches.forEachIndexed { index, match ->
                val ts =
                    parseTimestampComponents(
                        hoursStr = match.groupValues[GROUP_HOURS],
                        minutesStr = match.groupValues[GROUP_MINUTES],
                        secondsStr = match.groupValues[GROUP_SECONDS],
                        fractionStr = match.groupValues[GROUP_FRACTION],
                    )
                val segmentStart = match.range.last + 1
                val segmentEnd = matches.getOrNull(index + 1)?.range?.first ?: body.length
                val segment = body.substring(segmentStart, segmentEnd)
                plainBuilder.append(segment)
                if (ts != null && segment.isNotEmpty()) {
                    words.add(LyricWord(timestampMs = ts, text = segment))
                }
            }

            val sortedWords = words.sortedBy { it.timestampMs }
            return plainBuilder.toString().trim() to sortedWords
        }

        private fun parseTimestampComponents(
            hoursStr: String,
            minutesStr: String,
            secondsStr: String,
            fractionStr: String,
        ): Long? {
            val hours = if (hoursStr.isEmpty()) 0L else hoursStr.toLongOrNull()
            val minutes = minutesStr.toLongOrNull()
            val seconds = secondsStr.toLongOrNull()
            val millis =
                if (fractionStr.isEmpty()) {
                    0L
                } else {
                    fractionStr
                        .take(FRACTION_DIGITS)
                        .padEnd(FRACTION_DIGITS, '0')
                        .toLongOrNull()
                }
            val hms =
                if (hours != null && minutes != null && seconds != null) {
                    (hours * MINUTES_PER_HOUR * SECONDS_PER_MINUTE) + (minutes * SECONDS_PER_MINUTE) + seconds
                } else {
                    null
                }
            return if (hms != null && millis != null) {
                (hms * MILLIS_PER_SECOND) + millis
            } else {
                null
            }
        }

        private companion object {
            val LINE_TIMESTAMP_REGEX =
                Regex("""\[(?:(\d{1,2}):)?(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
            val WORD_TIMESTAMP_REGEX =
                Regex("""<(?:(\d{1,2}):)?(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")
            val OFFSET_TAG_REGEX =
                Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
            val METADATA_TAG_REGEX =
                Regex("""\[[a-zA-Z]{1,12}:[^\[\]]*]""")
        }
    }
