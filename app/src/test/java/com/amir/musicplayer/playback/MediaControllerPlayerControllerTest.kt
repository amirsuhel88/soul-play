package com.amir.musicplayer.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import app.cash.turbine.test
import com.amir.musicplayer.testing.FakeJvmPlayer
import com.amir.musicplayer.testing.aTrack
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaControllerPlayerControllerTest {
    @Test
    fun `publishes state sequence and stops position ticker when paused`() =
        runTest {
            val controllerScope = TestScope(StandardTestDispatcher(testScheduler))
            try {
                val fake = FakeJvmPlayer()
                val connector =
                    object : MediaPlayerConnector {
                        override suspend fun connect(callbacks: PlayerSessionCallbacks): Player = fake.player
                    }
                val controller = MediaControllerPlayerController(connector, controllerScope)
                runCurrent()

                controller.state.test {
                    assertEquals(PlaybackState.Status.Idle, awaitItem().status)

                    val track1 = aTrack(id = 1L, title = "One", durationMs = 10_000L)
                    val track2 = aTrack(id = 2L, title = "Two", durationMs = 12_000L)
                    controller.play(listOf(track1, track2), startIndex = 0)
                    runCurrent()

                    val latest = expectMostRecentItem()
                    assertEquals(PlaybackState.Status.Ready, latest.status)
                    assertEquals(true, latest.isPlaying)
                    assertEquals(2, latest.queueSize)
                    assertEquals(track1, controller.currentTrack.value)
                    assertEquals(listOf(track1, track2), controller.queue.value)

                    fake.currentPositionValue = 250L
                    advanceTimeBy(250L)
                    runCurrent()
                    assertEquals(250L, controller.position.value.positionMs)

                    fake.currentPositionValue = 500L
                    advanceTimeBy(250L)
                    runCurrent()
                    assertEquals(500L, controller.position.value.positionMs)

                    controller.togglePlayPause()
                    runCurrent()
                    val pausedState = awaitItem()
                    assertEquals(false, pausedState.isPlaying)

                    fake.currentPositionValue = 999L
                    advanceTimeBy(1_000L)
                    runCurrent()
                    assertEquals(500L, controller.position.value.positionMs)

                    cancelAndIgnoreRemainingEvents()
                }
            } finally {
                controllerScope.cancel()
            }
        }

    @Test
    fun `queues cold-start play command until MediaController finishes connecting`() =
        runTest {
            val controllerScope = TestScope(StandardTestDispatcher(testScheduler))
            try {
                val fake = FakeJvmPlayer()
                val gate = CompletableDeferred<Player>()
                val connector =
                    object : MediaPlayerConnector {
                        override suspend fun connect(callbacks: PlayerSessionCallbacks): Player = gate.await()
                    }
                val controller = MediaControllerPlayerController(connector, controllerScope)
                runCurrent()

                val track = aTrack(id = 5L, title = "Cold Start")
                controller.play(listOf(track), startIndex = 0)
                runCurrent()
                assertNull(controller.currentTrack.value)

                gate.complete(fake.player)
                runCurrent()

                assertEquals(track, controller.currentTrack.value)
                assertEquals(1, fake.prepareCalls)
                assertEquals(1, fake.playCalls)
            } finally {
                controllerScope.cancel()
            }
        }

    @Test
    fun `togglePlayPause on empty queue does nothing and on STATE_ENDED restarts from zero`() =
        runTest {
            val controllerScope = TestScope(StandardTestDispatcher(testScheduler))
            try {
                val fake = FakeJvmPlayer()
                val connector =
                    object : MediaPlayerConnector {
                        override suspend fun connect(callbacks: PlayerSessionCallbacks): Player = fake.player
                    }
                val controller = MediaControllerPlayerController(connector, controllerScope)
                runCurrent()

                controller.togglePlayPause()
                runCurrent()
                assertEquals(0, fake.playCalls)

                val track = aTrack(id = 1L, durationMs = 5_000L)
                controller.play(listOf(track), startIndex = 0)
                runCurrent()
                val playsBeforeEnded = fake.playCalls

                fake.emitState(playbackState = Player.STATE_ENDED, isPlaying = false, playWhenReady = false)
                runCurrent()

                controller.togglePlayPause()
                runCurrent()

                assertEquals(0 to 0L, fake.seekCalls.last())
                assertEquals(playsBeforeEnded + 1, fake.playCalls)
            } finally {
                controllerScope.cancel()
            }
        }

    @Test
    fun `seekTo clamps within known duration and zeroes when duration is unset`() =
        runTest {
            val controllerScope = TestScope(StandardTestDispatcher(testScheduler))
            try {
                val fake = FakeJvmPlayer()
                val connector =
                    object : MediaPlayerConnector {
                        override suspend fun connect(callbacks: PlayerSessionCallbacks): Player = fake.player
                    }
                val controller = MediaControllerPlayerController(connector, controllerScope)
                runCurrent()

                fake.durationValue = C.TIME_UNSET
                controller.seekTo(4_000L)
                runCurrent()
                assertEquals(0L, fake.seekCalls.last().second)

                fake.durationValue = 10_000L
                controller.seekTo(25_000L)
                runCurrent()
                assertEquals(10_000L, fake.seekCalls.last().second)

                controller.seekTo(-500L)
                runCurrent()
                assertEquals(0L, fake.seekCalls.last().second)
            } finally {
                controllerScope.cancel()
            }
        }

    @Test
    fun `disconnects reset playing state reconnects and surfaces session error events`() =
        runTest {
            val controllerScope = TestScope(StandardTestDispatcher(testScheduler))
            try {
                val fake1 = FakeJvmPlayer()
                val fake2 = FakeJvmPlayer()
                var connectCount = 0
                lateinit var capturedCallbacks: PlayerSessionCallbacks

                val connector =
                    object : MediaPlayerConnector {
                        override suspend fun connect(callbacks: PlayerSessionCallbacks): Player {
                            capturedCallbacks = callbacks
                            connectCount += 1
                            return if (connectCount == 1) fake1.player else fake2.player
                        }
                    }
                val controller = MediaControllerPlayerController(connector, controllerScope)
                runCurrent()
                assertEquals(1, connectCount)

                controller.errors.test {
                    capturedCallbacks.onTrackSkipped(trackId = 77L)
                    assertEquals(PlaybackError.TrackUnplayable(77L), awaitItem())

                    capturedCallbacks.onPlaybackFailed()
                    assertEquals(PlaybackError.Generic, awaitItem())
                    assertEquals(PlaybackError.Generic, controller.state.value.error)

                    capturedCallbacks.onPermissionDenied()
                    assertEquals(PlaybackError.PermissionDenied, awaitItem())
                    assertEquals(PlaybackError.PermissionDenied, controller.state.value.error)

                    capturedCallbacks.onDisconnected()
                    runCurrent()
                    assertEquals(false, controller.state.value.isPlaying)

                    advanceTimeBy(500L)
                    runCurrent()
                    assertEquals(2, connectCount)

                    cancelAndIgnoreRemainingEvents()
                }
            } finally {
                controllerScope.cancel()
            }
        }

    @Test
    fun `supports playNext, addToQueue, moveQueueItem, removeQueueItem, and shuffle toggle seamlessly`() =
        runTest {
            val controllerScope = TestScope(StandardTestDispatcher(testScheduler))
            try {
                val fake = FakeJvmPlayer()
                val connector =
                    object : MediaPlayerConnector {
                        override suspend fun connect(callbacks: PlayerSessionCallbacks): Player = fake.player
                    }
                val controller = MediaControllerPlayerController(connector, controllerScope)
                runCurrent()

                val t1 = aTrack(id = 1L, title = "One")
                val t2 = aTrack(id = 2L, title = "Two")
                val t3 = aTrack(id = 3L, title = "Three")
                val tNext = aTrack(id = 10L, title = "Next")
                val tEnd = aTrack(id = 20L, title = "End")

                controller.play(listOf(t1, t2, t3), startIndex = 1)
                runCurrent()
                assertEquals(t2, controller.currentTrack.value)

                controller.playNext(tNext)
                runCurrent()
                assertEquals(listOf(1L, 2L, 10L, 3L), controller.queue.value.map { it.id })

                controller.addToQueue(tEnd)
                runCurrent()
                assertEquals(listOf(1L, 2L, 10L, 3L, 20L), controller.queue.value.map { it.id })

                controller.moveQueueItem(fromIndex = 4, toIndex = 2)
                runCurrent()
                assertEquals(listOf(1L, 2L, 20L, 10L, 3L), controller.queue.value.map { it.id })

                controller.removeQueueItem(index = 0)
                runCurrent()
                assertEquals(listOf(2L, 20L, 10L, 3L), controller.queue.value.map { it.id })
                assertEquals(2L, controller.currentTrack.value?.id)

                controller.setShuffleEnabled(true)
                runCurrent()
                assertEquals(true, controller.state.value.shuffleEnabled)
                assertEquals(2L, controller.currentTrack.value?.id)
                assertEquals(
                    setOf(2L, 20L, 10L, 3L),
                    controller.queue.value
                        .map { it.id }
                        .toSet(),
                )

                controller.setShuffleEnabled(false)
                runCurrent()
                assertEquals(false, controller.state.value.shuffleEnabled)
                assertEquals(listOf(2L, 20L, 10L, 3L), controller.queue.value.map { it.id })
                assertEquals(2L, controller.currentTrack.value?.id)
            } finally {
                controllerScope.cancel()
            }
        }

    @Test
    fun `restored queue metadata preserves shuffle state and original pre-shuffle order`() =
        runTest {
            val controllerScope = TestScope(StandardTestDispatcher(testScheduler))
            try {
                val fake = FakeJvmPlayer()
                val t1 = aTrack(id = 1L, title = "One")
                val t2 = aTrack(id = 2L, title = "Two")
                val t3 = aTrack(id = 3L, title = "Three")
                fake.setQueue(listOf(t2.toMediaItem(), t3.toMediaItem(), t1.toMediaItem()), startIndex = 0)
                fake.repeatModeValue = Player.REPEAT_MODE_ALL

                lateinit var capturedCallbacks: PlayerSessionCallbacks
                val connector =
                    object : MediaPlayerConnector {
                        override suspend fun connect(callbacks: PlayerSessionCallbacks): Player {
                            capturedCallbacks = callbacks
                            return fake.player
                        }
                    }
                val controller = MediaControllerPlayerController(connector, controllerScope)
                runCurrent()

                capturedCallbacks.onQueueMetadataUpdated(
                    shuffleEnabled = true,
                    originalTrackIds = listOf(1L, 2L, 3L),
                )
                runCurrent()

                assertEquals(true, controller.state.value.shuffleEnabled)
                assertEquals(RepeatMode.All, controller.state.value.repeatMode)
                assertEquals(listOf(2L, 3L, 1L), controller.queue.value.map { it.id })

                controller.setShuffleEnabled(false)
                runCurrent()
                assertEquals(false, controller.state.value.shuffleEnabled)
                assertEquals(listOf(1L, 2L, 3L), controller.queue.value.map { it.id })
                assertEquals(2L, controller.currentTrack.value?.id)
            } finally {
                controllerScope.cancel()
            }
        }

    @Test
    fun `forwards sleep timer commands and updates playback speed and pitch parameters`() =
        runTest {
            val controllerScope = TestScope(StandardTestDispatcher(testScheduler))
            try {
                val fake = FakeJvmPlayer()
                var requestedCountdownMs: Long? = null
                var requestedEndOfTrack = false
                var cancelled = false
                lateinit var capturedCallbacks: PlayerSessionCallbacks
                val connector =
                    object : MediaPlayerConnector {
                        override suspend fun connect(callbacks: PlayerSessionCallbacks): Player {
                            capturedCallbacks = callbacks
                            return fake.player
                        }

                        override fun setSleepTimerCountdown(durationMs: Long) {
                            requestedCountdownMs = durationMs
                        }

                        override fun setSleepTimerEndOfTrack() {
                            requestedEndOfTrack = true
                        }

                        override fun cancelSleepTimer() {
                            cancelled = true
                        }
                    }
                val controller = MediaControllerPlayerController(connector, controllerScope)
                runCurrent()

                controller.setSleepTimer(SleepTimerTarget.Countdown(600_000L))
                runCurrent()
                assertEquals(600_000L, requestedCountdownMs)

                controller.setSleepTimer(SleepTimerTarget.EndOfTrack)
                runCurrent()
                assertEquals(true, requestedEndOfTrack)

                capturedCallbacks.onSleepTimerChanged(SleepTimerState.EndOfTrack)
                assertEquals(SleepTimerState.EndOfTrack, controller.sleepTimerState.value)

                controller.setSleepTimer(SleepTimerTarget.Off)
                runCurrent()
                assertEquals(true, cancelled)

                controller.setPlaybackParameters(speed = 1.75f, pitch = 0.85f)
                runCurrent()
                assertEquals(1.75f, controller.state.value.playbackSpeed, 0.001f)
                assertEquals(0.85f, controller.state.value.playbackPitch, 0.001f)
            } finally {
                controllerScope.cancel()
            }
        }
}
