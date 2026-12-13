package com.amir.musicplayer.playback

import kotlin.random.Random

/**
 * Pure non-repeating Fisher-Yates shuffle utilities that preserve played history when shuffling
 * or re-shuffling active playback queues.
 */
object FisherYatesShuffleEngine {
    /**
     * Returns a new list containing every element of [items] in uniformly shuffled order.
     */
    fun <T> shuffle(
        items: List<T>,
        random: Random = Random.Default,
    ): List<T> {
        if (items.size <= 1) return items.toList()
        val result = items.toMutableList()
        for (i in result.lastIndex downTo 1) {
            val swapIndex = random.nextInt(i + 1)
            if (swapIndex != i) {
                val temp = result[i]
                result[i] = result[swapIndex]
                result[swapIndex] = temp
            }
        }
        return result
    }

    /**
     * Places the item at [anchorIndex] at index `0` and Fisher-Yates shuffles all remaining items.
     */
    fun <T> shuffleWithAnchor(
        items: List<T>,
        anchorIndex: Int,
        random: Random = Random.Default,
    ): List<T> =
        when {
            items.isEmpty() -> emptyList()
            items.size == 1 -> items.toList()
            else -> {
                val safeAnchor = anchorIndex.coerceIn(0, items.lastIndex)
                val anchor = items[safeAnchor]
                val remaining =
                    buildList(items.size - 1) {
                        items.forEachIndexed { index, item ->
                            if (index != safeAnchor) add(item)
                        }
                    }
                listOf(anchor) + shuffle(remaining, random)
            }
        }

    /**
     * Preserves `items[0..currentIndex]` intact (full backward navigation history) and
     * Fisher-Yates shuffles only the upcoming slice `items[currentIndex + 1 .. lastIndex]`.
     */
    fun <T> reshufflePreservingHistory(
        items: List<T>,
        currentIndex: Int,
        random: Random = Random.Default,
    ): List<T> {
        val safeCurrent = currentIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        return if (items.size <= 1 || safeCurrent >= items.lastIndex - 1) {
            items.toList()
        } else {
            val historyPrefix = items.subList(0, safeCurrent + 1)
            val upcoming = items.subList(safeCurrent + 1, items.size)
            historyPrefix + shuffle(upcoming, random)
        }
    }
}
