package com.amir.musicplayer.domain.model

import androidx.compose.runtime.Immutable

/**
 * Origin of a track's resolved lyrics.
 */
enum class LyricsSource {
    /** Embedded synchronized tag (ID3v2 SYLT or LRC inside Vorbis/USLT). */
    EMBEDDED_SYNCED,

    /** Embedded plain lyrics tag (ID3v2 USLT, Vorbis LYRICS, or MP4 ©lyr). */
    EMBEDDED_UNSYNCED,

    /** External `.lrc` sidecar file adjacent to the audio track. */
    SIDECAR_LRC,

    /** User-imported `.lrc` file persisted locally in Room. */
    IMPORTED_LRC,

    /** Fetched on demand from LRCLIB and cached locally in Room. */
    REMOTE_LRCLIB,
}

/**
 * Single word-level timed segment inside an enhanced LRC lyric line.
 */
@Immutable
data class LyricWord(
    val timestampMs: Long,
    val text: String,
)

/**
 * Single synchronized lyric line sorted by [timestampMs].
 */
@Immutable
data class LyricLine(
    val timestampMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
)

/**
 * Immutable, time-indexed lyrics model for a track.
 */
sealed interface TrackLyrics {
    /**
     * Time-synchronized lyrics supporting O(log n) line and word binary search.
     */
    @Immutable
    data class Synchronized(
        val lines: List<LyricLine>,
        val source: LyricsSource,
        val offsetMs: Long = 0L,
    ) : TrackLyrics {
        /**
         * Returns the active line index at [positionMs], or `-1` if [lines] is empty or playback
         * has not yet reached the first lyric timestamp.
         */
        fun activeLineIndexAt(positionMs: Long): Int {
            val effectivePositionMs = positionMs - offsetMs
            return if (lines.isEmpty() || effectivePositionMs < lines.first().timestampMs) {
                -1
            } else {
                binarySearchFloor(lines.size, effectivePositionMs) { lines[it].timestampMs }
            }
        }

        /**
         * Returns the active word index inside [lines]`[lineIndex]` at [positionMs], or `-1`
         * when the line has no enhanced word-level tags or playback is before the first word.
         */
        fun activeWordIndexAt(
            lineIndex: Int,
            positionMs: Long,
        ): Int {
            val words = lines.getOrNull(lineIndex)?.words.orEmpty()
            val effectivePositionMs = positionMs - offsetMs
            return if (words.isEmpty() || effectivePositionMs < words.first().timestampMs) {
                -1
            } else {
                binarySearchFloor(words.size, effectivePositionMs) { words[it].timestampMs }
            }
        }

        private inline fun binarySearchFloor(
            size: Int,
            targetMs: Long,
            timestampAt: (Int) -> Long,
        ): Int {
            var low = 0
            var high = size - 1
            var result = -1
            while (low <= high) {
                val mid = (low + high) ushr 1
                if (timestampAt(mid) <= targetMs) {
                    result = mid
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }
            return result
        }
    }

    /** Plain text lyrics without timestamps. */
    @Immutable
    data class Unsynchronized(
        val lines: List<String>,
        val source: LyricsSource,
    ) : TrackLyrics

    /** No local or cached lyrics exist for the track. */
    data object Unavailable : TrackLyrics
}
