package com.amir.musicplayer.playback

import com.amir.musicplayer.domain.model.Track
import kotlin.random.Random

private const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L

/**
 * Deterministic queue state machine supporting Fisher-Yates shuffling with backward history,
 * Play Next, Add to End, drag-and-drop index moves, removals, and repeat-mode navigation.
 */
class QueueStateMachine(
    private val random: Random = Random.Default,
) {
    /** Immutable snapshot of the queue state machine. */
    data class Snapshot(
        val originalOrder: List<Track> = emptyList(),
        val activeQueue: List<Track> = emptyList(),
        val currentIndex: Int = -1,
        val shuffleEnabled: Boolean = false,
        val repeatMode: RepeatMode = RepeatMode.Off,
    )

    /** Result of toggling shuffle mode. */
    sealed interface ShuffleTransition {
        data object NoChange : ShuffleTransition

        data class Updated(
            val activeQueue: List<Track>,
            val currentIndex: Int,
        ) : ShuffleTransition
    }

    /** Player mutation emitted by [playNext] or [addToQueue]. */
    sealed interface EnqueueMutation {
        data class ReplaceQueue(
            val tracks: List<Track>,
            val startIndex: Int,
        ) : EnqueueMutation

        data class InsertAt(
            val index: Int,
            val track: Track,
        ) : EnqueueMutation

        data class Append(
            val track: Track,
        ) : EnqueueMutation
    }

    /** Navigation outcome for an explicit user "Previous" action. */
    sealed interface PreviousAction {
        data object None : PreviousAction

        data object RestartCurrent : PreviousAction

        data class SeekToIndex(
            val index: Int,
        ) : PreviousAction
    }

    var state: Snapshot = Snapshot()
        private set

    /** Replaces the active queue with [tracks] starting at [startIndex]. */
    fun setQueue(
        tracks: List<Track>,
        startIndex: Int,
    ): Snapshot {
        if (tracks.isEmpty()) {
            state =
                state.copy(
                    originalOrder = emptyList(),
                    activeQueue = emptyList(),
                    currentIndex = -1,
                )
            return state
        }
        val safeStart = startIndex.coerceIn(0, tracks.lastIndex)
        val newActive =
            if (state.shuffleEnabled) {
                FisherYatesShuffleEngine.shuffleWithAnchor(
                    items = tracks,
                    anchorIndex = safeStart,
                    random = random,
                )
            } else {
                tracks.toList()
            }
        val newIndex = if (state.shuffleEnabled) 0 else safeStart
        state =
            state.copy(
                originalOrder = tracks.toList(),
                activeQueue = newActive,
                currentIndex = newIndex,
            )
        return state
    }

    /** Synchronizes state from an already-populated player (e.g., after service reconnect/resumption). */
    fun syncFromPlayer(
        tracks: List<Track>,
        currentIndex: Int,
        repeatMode: RepeatMode,
    ) {
        val safeIndex =
            if (tracks.isEmpty()) {
                -1
            } else {
                currentIndex.coerceIn(0, tracks.lastIndex)
            }
        val preserveOriginal =
            state.shuffleEnabled &&
                state.activeQueue.map { it.id } == tracks.map { it.id } &&
                state.originalOrder.size == tracks.size
        state =
            state.copy(
                originalOrder = if (preserveOriginal) state.originalOrder else tracks.toList(),
                activeQueue = tracks.toList(),
                currentIndex = safeIndex,
                repeatMode = repeatMode,
            )
    }

    /** Applies restored shuffle flag and original unshuffled ordering over [activeTracks]. */
    fun applyRestoredMetadata(
        activeTracks: List<Track>,
        shuffleEnabled: Boolean,
        originalTrackIds: List<Long>,
        currentIndex: Int,
        repeatMode: RepeatMode,
    ) {
        val byId = activeTracks.associateBy { it.id }
        val resolvedOriginal =
            if (originalTrackIds.isNotEmpty()) {
                val mapped = originalTrackIds.mapNotNull { id -> byId[id] }
                val mappedIds = mapped.map { it.id }.toHashSet()
                val extras = activeTracks.filter { it.id !in mappedIds }
                (mapped + extras).ifEmpty { activeTracks.toList() }
            } else {
                activeTracks.toList()
            }
        val safeIndex =
            if (activeTracks.isEmpty()) {
                -1
            } else {
                currentIndex.coerceIn(0, activeTracks.lastIndex)
            }
        state =
            state.copy(
                originalOrder = resolvedOriginal,
                activeQueue = activeTracks.toList(),
                currentIndex = safeIndex,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
            )
    }

    /** Updates the current index when ExoPlayer transitions between items. */
    fun onPlayerIndexChanged(newIndex: Int) {
        if (state.activeQueue.isEmpty()) {
            state = state.copy(currentIndex = -1)
        } else if (newIndex in state.activeQueue.indices) {
            state = state.copy(currentIndex = newIndex)
        }
    }

    /** Toggles shuffle while keeping the currently playing track playing seamlessly. */
    fun setShuffleEnabled(enabled: Boolean): ShuffleTransition {
        if (enabled == state.shuffleEnabled) return ShuffleTransition.NoChange
        return if (state.activeQueue.isEmpty()) {
            state = state.copy(shuffleEnabled = enabled)
            ShuffleTransition.NoChange
        } else {
            val currentTrack = state.activeQueue.getOrNull(state.currentIndex)
            if (enabled) {
                val anchorInOriginal =
                    currentTrack
                        ?.let { active -> state.originalOrder.indexOfFirst { it.id == active.id } }
                        ?.takeIf { it >= 0 }
                        ?: 0
                val source = state.originalOrder.ifEmpty { state.activeQueue }
                val shuffled =
                    FisherYatesShuffleEngine.shuffleWithAnchor(
                        items = source,
                        anchorIndex = anchorInOriginal,
                        random = random,
                    )
                state =
                    state.copy(
                        originalOrder = source,
                        activeQueue = shuffled,
                        currentIndex = 0,
                        shuffleEnabled = true,
                    )
                ShuffleTransition.Updated(activeQueue = shuffled, currentIndex = 0)
            } else {
                val restored = state.originalOrder.ifEmpty { state.activeQueue }
                val restoredIndex =
                    currentTrack
                        ?.let { active -> restored.indexOfFirst { it.id == active.id } }
                        ?.takeIf { it >= 0 }
                        ?: 0
                state =
                    state.copy(
                        activeQueue = restored,
                        currentIndex = restoredIndex,
                        shuffleEnabled = false,
                    )
                ShuffleTransition.Updated(activeQueue = restored, currentIndex = restoredIndex)
            }
        }
    }

    /**
     * Re-shuffles upcoming tracks (`currentIndex + 1 .. lastIndex`) while preserving played
     * history (`0 .. currentIndex`). Returns the new upcoming tail, or `null` if unchanged.
     */
    fun reshuffleUpcoming(): List<Track>? {
        val safeCurrent = state.currentIndex.coerceIn(0, (state.activeQueue.size - 1).coerceAtLeast(0))
        val canReshuffle =
            state.shuffleEnabled &&
                state.activeQueue.size > 1 &&
                safeCurrent < state.activeQueue.lastIndex - 1
        return if (!canReshuffle) {
            null
        } else {
            val reshuffled =
                FisherYatesShuffleEngine.reshufflePreservingHistory(
                    items = state.activeQueue,
                    currentIndex = safeCurrent,
                    random = random,
                )
            state = state.copy(activeQueue = reshuffled)
            reshuffled.subList(safeCurrent + 1, reshuffled.size)
        }
    }

    /** Inserts [track] immediately after the currently playing item. */
    fun playNext(track: Track): EnqueueMutation {
        if (state.activeQueue.isEmpty()) {
            setQueue(tracks = listOf(track), startIndex = 0)
            return EnqueueMutation.ReplaceQueue(tracks = state.activeQueue, startIndex = 0)
        }
        val safeCurrent = state.currentIndex.coerceIn(0, state.activeQueue.lastIndex)
        val insertIndex = (safeCurrent + 1).coerceAtMost(state.activeQueue.size)
        val updatedActive = state.activeQueue.toMutableList().apply { add(insertIndex, track) }

        val currentTrack = state.activeQueue.getOrNull(safeCurrent)
        val originalInsertIndex =
            currentTrack
                ?.let { active -> state.originalOrder.indexOfFirst { it.id == active.id } }
                ?.takeIf { it >= 0 }
                ?.let { it + 1 }
                ?: state.originalOrder.size
        val updatedOriginal = state.originalOrder.toMutableList().apply { add(originalInsertIndex, track) }

        state =
            state.copy(
                originalOrder = updatedOriginal,
                activeQueue = updatedActive,
            )
        return EnqueueMutation.InsertAt(index = insertIndex, track = track)
    }

    /** Appends [track] to the end of the queue. */
    fun addToQueue(track: Track): EnqueueMutation {
        if (state.activeQueue.isEmpty()) {
            setQueue(tracks = listOf(track), startIndex = 0)
            return EnqueueMutation.ReplaceQueue(tracks = state.activeQueue, startIndex = 0)
        }
        val updatedActive = state.activeQueue + track
        val updatedOriginal = state.originalOrder + track
        state =
            state.copy(
                originalOrder = updatedOriginal,
                activeQueue = updatedActive,
            )
        return EnqueueMutation.Append(track = track)
    }

    /** Moves an item from [fromIndex] to [toIndex] and adjusts [Snapshot.currentIndex]. */
    fun moveItem(
        fromIndex: Int,
        toIndex: Int,
    ): Boolean {
        val queue = state.activeQueue
        if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) {
            return false
        }
        val updatedActive =
            queue.toMutableList().apply {
                val moved = removeAt(fromIndex)
                add(toIndex, moved)
            }
        val updatedCurrent =
            when {
                state.currentIndex == fromIndex -> toIndex
                fromIndex < state.currentIndex && toIndex >= state.currentIndex -> state.currentIndex - 1
                fromIndex > state.currentIndex && toIndex <= state.currentIndex -> state.currentIndex + 1
                else -> state.currentIndex
            }
        val updatedOriginal =
            if (state.shuffleEnabled) {
                state.originalOrder
            } else {
                updatedActive.toList()
            }
        state =
            state.copy(
                originalOrder = updatedOriginal,
                activeQueue = updatedActive,
                currentIndex = updatedCurrent,
            )
        return true
    }

    /** Removes the item at [index] and adjusts [Snapshot.currentIndex]. */
    fun removeItem(index: Int): Boolean {
        val queue = state.activeQueue
        if (index !in queue.indices) return false

        val removedTrack = queue[index]
        val updatedActive = queue.toMutableList().apply { removeAt(index) }
        val updatedCurrent =
            when {
                updatedActive.isEmpty() -> -1
                index < state.currentIndex -> state.currentIndex - 1
                state.currentIndex >= updatedActive.size -> updatedActive.lastIndex
                else -> state.currentIndex
            }
        val updatedOriginal =
            if (state.shuffleEnabled) {
                state.originalOrder.toMutableList().apply {
                    val originalIdx = indexOfFirst { it.id == removedTrack.id }
                    if (originalIdx >= 0) removeAt(originalIdx)
                }
            } else {
                updatedActive.toList()
            }
        state =
            state.copy(
                originalOrder = updatedOriginal,
                activeQueue = updatedActive,
                currentIndex = updatedCurrent,
            )
        return true
    }

    /** Updates [Snapshot.repeatMode]. */
    fun setRepeatMode(mode: RepeatMode) {
        state = state.copy(repeatMode = mode)
    }

    /**
     * Resolves the target index for an explicit user "Next" tap.
     *
     * Note: [RepeatMode.One] repeats only on automatic track completion; an explicit "Next"
     * advances to the following item if one exists.
     */
    fun resolveNextIndexForUserAction(): Int? {
        val queue = state.activeQueue
        val current = state.currentIndex
        if (queue.isEmpty() || current !in queue.indices) return null
        return when (state.repeatMode) {
            RepeatMode.All -> (current + 1) % queue.size
            RepeatMode.Off,
            RepeatMode.One,
            -> if (current < queue.lastIndex) current + 1 else null
        }
    }

    /**
     * Resolves the target index for an automatic track transition when playback completes.
     */
    fun resolveNextIndexForAutoTransition(): Int? {
        val queue = state.activeQueue
        val current = state.currentIndex
        if (queue.isEmpty() || current !in queue.indices) return null
        return when (state.repeatMode) {
            RepeatMode.One -> current
            RepeatMode.All -> (current + 1) % queue.size
            RepeatMode.Off -> if (current < queue.lastIndex) current + 1 else null
        }
    }

    /**
     * Resolves whether an explicit user "Previous" tap restarts the current track or moves back.
     */
    fun resolvePreviousActionForUserAction(
        positionMs: Long,
        thresholdMs: Long = PREVIOUS_RESTART_THRESHOLD_MS,
    ): PreviousAction {
        val queue = state.activeQueue
        val current = state.currentIndex
        val canMoveBack = queue.isNotEmpty() && current in queue.indices
        return when {
            !canMoveBack -> PreviousAction.None
            positionMs > thresholdMs -> PreviousAction.RestartCurrent
            current > 0 -> PreviousAction.SeekToIndex(current - 1)
            state.repeatMode == RepeatMode.All -> PreviousAction.SeekToIndex(queue.lastIndex)
            else -> PreviousAction.RestartCurrent
        }
    }

    /** Returns `true` when an explicit Next action has a valid destination. */
    fun canSkipNext(): Boolean = resolveNextIndexForUserAction() != null

    /** Returns `true` when the active queue has a valid Previous action. */
    fun canSkipPrevious(): Boolean = state.activeQueue.isNotEmpty() && state.currentIndex in state.activeQueue.indices
}
