package com.amir.musicplayer.playback

import com.amir.musicplayer.testing.aTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QueueStateMachineTest {
    private val tracks = (1L..6L).map { id -> aTrack(id = id, title = "Track $id") }

    @Test
    fun `fisher-yates shuffle anchors current track, preserves history, and restores original order`() {
        val machine = QueueStateMachine(random = Random(42))
        machine.setQueue(tracks = tracks, startIndex = 2)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), machine.state.activeQueue.map { it.id })
        assertEquals(2, machine.state.currentIndex)

        val enabled =
            machine.setShuffleEnabled(true) as QueueStateMachine.ShuffleTransition.Updated
        assertEquals(0, enabled.currentIndex)
        assertEquals(3L, enabled.activeQueue.first().id)
        assertEquals(tracks.map { it.id }.toSet(), enabled.activeQueue.map { it.id }.toSet())
        assertEquals(6, enabled.activeQueue.size)

        // Advance to index 2 (simulating 3 tracks played in history: 0, 1, 2).
        machine.onPlayerIndexChanged(2)
        val historyBeforeReshuffle =
            machine.state.activeQueue
                .subList(0, 3)
                .map { it.id }

        val newTail = machine.reshuffleUpcoming()!!
        assertEquals(3, newTail.size)
        assertEquals(
            historyBeforeReshuffle,
            machine.state.activeQueue
                .subList(0, 3)
                .map { it.id },
        )
        assertEquals(
            tracks.map { it.id }.toSet(),
            machine.state.activeQueue
                .map { it.id }
                .toSet(),
        )

        // Backward navigation steps through exact played history.
        val prev =
            machine.resolvePreviousActionForUserAction(positionMs = 500L)
                as QueueStateMachine.PreviousAction.SeekToIndex
        assertEquals(1, prev.index)
        assertEquals(historyBeforeReshuffle[1], machine.state.activeQueue[prev.index].id)

        // Disabling shuffle restores canonical unshuffled order anchored on active track.
        val currentTrackId = machine.state.activeQueue[2].id
        val disabled =
            machine.setShuffleEnabled(false) as QueueStateMachine.ShuffleTransition.Updated
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), disabled.activeQueue.map { it.id })
        assertEquals(currentTrackId, disabled.activeQueue[disabled.currentIndex].id)
    }

    @Test
    fun `playNext, addToQueue, moveItem, and removeItem maintain consistent indices`() {
        val machine = QueueStateMachine(random = Random(7))
        machine.setQueue(tracks = tracks.take(3), startIndex = 0)

        val extraA = aTrack(id = 99L, title = "Play Next")
        val extraB = aTrack(id = 100L, title = "Add End")

        val nextMutation = machine.playNext(extraA) as QueueStateMachine.EnqueueMutation.InsertAt
        assertEquals(1, nextMutation.index)
        assertEquals(listOf(1L, 99L, 2L, 3L), machine.state.activeQueue.map { it.id })

        val endMutation = machine.addToQueue(extraB)
        assertTrue(endMutation is QueueStateMachine.EnqueueMutation.Append)
        assertEquals(listOf(1L, 99L, 2L, 3L, 100L), machine.state.activeQueue.map { it.id })

        assertTrue(machine.moveItem(fromIndex = 4, toIndex = 0))
        assertEquals(listOf(100L, 1L, 99L, 2L, 3L), machine.state.activeQueue.map { it.id })
        assertEquals(1, machine.state.currentIndex)

        assertTrue(machine.removeItem(0))
        assertEquals(listOf(1L, 99L, 2L, 3L), machine.state.activeQueue.map { it.id })
        assertEquals(0, machine.state.currentIndex)
    }

    @Test
    fun `repeat modes behave deterministically across user actions and auto transitions`() {
        val machine = QueueStateMachine(random = Random(1))
        machine.setQueue(tracks = tracks.take(3), startIndex = 2)

        // RepeatMode.Off at last index
        machine.setRepeatMode(RepeatMode.Off)
        assertNull(machine.resolveNextIndexForUserAction())
        assertNull(machine.resolveNextIndexForAutoTransition())

        // RepeatMode.One: auto-transition repeats current index; explicit next stops at end / advances in middle
        machine.setRepeatMode(RepeatMode.One)
        assertEquals(2, machine.resolveNextIndexForAutoTransition())
        assertNull(machine.resolveNextIndexForUserAction())
        machine.onPlayerIndexChanged(1)
        assertEquals(2, machine.resolveNextIndexForUserAction())
        assertEquals(1, machine.resolveNextIndexForAutoTransition())

        // RepeatMode.All: wraps forward and backward deterministically
        machine.setRepeatMode(RepeatMode.All)
        machine.onPlayerIndexChanged(2)
        assertEquals(0, machine.resolveNextIndexForUserAction())
        assertEquals(0, machine.resolveNextIndexForAutoTransition())

        machine.onPlayerIndexChanged(0)
        val wrapBack =
            machine.resolvePreviousActionForUserAction(positionMs = 1_000L)
                as QueueStateMachine.PreviousAction.SeekToIndex
        assertEquals(2, wrapBack.index)

        // Threshold > 3s restarts current track instead of stepping backward
        assertEquals(
            QueueStateMachine.PreviousAction.RestartCurrent,
            machine.resolvePreviousActionForUserAction(positionMs = 4_500L),
        )
    }

    @Test
    fun `handles empty queues, active item removal, restored order mismatches, and 3s threshold boundary`() {
        val emptyMachine = QueueStateMachine(random = Random(3))
        assertEquals(
            QueueStateMachine.ShuffleTransition.NoChange,
            emptyMachine.setShuffleEnabled(true),
        )
        assertTrue(emptyMachine.state.shuffleEnabled)
        assertNull(emptyMachine.reshuffleUpcoming())
        assertEquals(false, emptyMachine.moveItem(0, 1))
        assertEquals(false, emptyMachine.removeItem(0))

        val machine = QueueStateMachine(random = Random(9))
        machine.setQueue(tracks = tracks.take(4), startIndex = 2)
        // Remove active item at index 2; currentIndex stays at index 2 (now track 4)
        assertTrue(machine.removeItem(2))
        assertEquals(listOf(1L, 2L, 4L), machine.state.activeQueue.map { it.id })
        assertEquals(2, machine.state.currentIndex)

        // Remove last item while active; currentIndex clamps to index 1
        assertTrue(machine.removeItem(2))
        assertEquals(listOf(1L, 2L), machine.state.activeQueue.map { it.id })
        assertEquals(1, machine.state.currentIndex)

        // Exact 3_000ms threshold steps back; 3_001ms restarts
        assertEquals(
            QueueStateMachine.PreviousAction.SeekToIndex(0),
            machine.resolvePreviousActionForUserAction(positionMs = 3_000L),
        )
        assertEquals(
            QueueStateMachine.PreviousAction.RestartCurrent,
            machine.resolvePreviousActionForUserAction(positionMs = 3_001L),
        )

        // applyRestoredMetadata filters stale IDs and falls back cleanly
        machine.applyRestoredMetadata(
            activeTracks = tracks.take(2),
            shuffleEnabled = true,
            originalTrackIds = listOf(999L, 2L, 1L),
            currentIndex = 1,
            repeatMode = RepeatMode.All,
        )
        assertEquals(listOf(2L, 1L), machine.state.originalOrder.map { it.id })
        assertEquals(RepeatMode.All, machine.state.repeatMode)
    }
}
