package com.amir.musicplayer.playback

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaBrowser
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amir.musicplayer.data.local.db.AppDatabase
import com.amir.musicplayer.data.local.db.DatabaseMigrations
import com.amir.musicplayer.data.local.db.entity.TrackEntity
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

private const val SAMPLE_TRACK_ID = 9_999_001L
private const val CORRUPT_TRACK_ID = 9_999_002L
private const val UNKNOWN_TRACK_ID = 9_999_999L
private const val TEST_TIMEOUT_MS = 15_000L
private const val SEEK_TARGET_MS = 2_500L
private const val SEEK_MIN_EXPECTED_MS = 2_200L
private const val SAMPLE_DURATION_MS = 5_000L
private const val FOCUS_POLL_STEP_MS = 100L
private const val FOCUS_SETTLE_WAIT_MS = 500L

@RunWith(AndroidJUnit4::class)
class PlaybackServiceTest {
    private lateinit var targetContext: Context
    private lateinit var database: AppDatabase
    private lateinit var sampleFile: File
    private lateinit var corruptFile: File
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var browserFuture: ListenableFuture<MediaBrowser>? = null

    @Before
    fun setUp() {
        runBlocking {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            targetContext = instrumentation.targetContext
            database =
                Room
                    .databaseBuilder(
                        targetContext,
                        AppDatabase::class.java,
                        "soul_play_library.db",
                    ).addMigrations(DatabaseMigrations.MIGRATION_1_2)
                    .build()

            withContext(Dispatchers.IO) {
                val assets = instrumentation.context.assets
                sampleFile = File(targetContext.cacheDir, "test_sample_5s.wav")
                corruptFile = File(targetContext.cacheDir, "test_corrupt.mp3")

                assets.open("sample_5s.wav").use { input ->
                    sampleFile.outputStream().use { output -> input.copyTo(output) }
                }
                assets.open("corrupt.mp3").use { input ->
                    corruptFile.outputStream().use { output -> input.copyTo(output) }
                }

                database.trackDao().upsertAll(
                    listOf(
                        createTestTrackEntity(
                            id = SAMPLE_TRACK_ID,
                            uri = Uri.fromFile(sampleFile).toString(),
                            title = "Sample 5s",
                            durationMs = SAMPLE_DURATION_MS,
                            mimeType = "audio/wav",
                            sizeBytes = sampleFile.length(),
                        ),
                        createTestTrackEntity(
                            id = CORRUPT_TRACK_ID,
                            uri = Uri.fromFile(corruptFile).toString(),
                            title = "Corrupt Audio",
                            durationMs = SAMPLE_DURATION_MS,
                            mimeType = "audio/mpeg",
                            sizeBytes = corruptFile.length(),
                        ),
                    ),
                )
            }
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            withContext(Dispatchers.Main.immediate) {
                controllerFuture?.let { future ->
                    if (future.isDone && !future.isCancelled) {
                        val controller = future.get()
                        controller.stop()
                        controller.clearMediaItems()
                    }
                    MediaController.releaseFuture(future)
                }
                controllerFuture = null
                browserFuture?.let { future ->
                    if (future.isDone && !future.isCancelled) {
                        val browser = future.get()
                        browser.stop()
                        browser.clearMediaItems()
                    }
                    MediaBrowser.releaseFuture(future)
                }
                browserFuture = null
            }
            withContext(Dispatchers.IO) {
                if (::database.isInitialized) {
                    database.openHelper.writableDatabase.execSQL(
                        "DELETE FROM tracks WHERE id IN ($SAMPLE_TRACK_ID, $CORRUPT_TRACK_ID)",
                    )
                    database.close()
                }
                if (::sampleFile.isInitialized) {
                    sampleFile.delete()
                }
                if (::corruptFile.isInitialized) {
                    corruptFile.delete()
                }
                File(targetContext.filesDir, "datastore/playback_resumption.pb").delete()
            }
        }
    }

    @Test
    fun playSampleSeekAndComplete() {
        runBlocking {
            val controller = connectController()
            val reachedReady = CompletableDeferred<Unit>()
            val reachedEnded = CompletableDeferred<Unit>()

            withContext(Dispatchers.Main.immediate) {
                controller.addListener(
                    object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY && !reachedReady.isCompleted) {
                                reachedReady.complete(Unit)
                            } else if (playbackState == Player.STATE_ENDED && !reachedEnded.isCompleted) {
                                reachedEnded.complete(Unit)
                            }
                        }
                    },
                )
                controller.setMediaItem(MediaItem.Builder().setMediaId(SAMPLE_TRACK_ID.toString()).build())
                controller.prepare()
                controller.play()
            }

            withTimeout(TEST_TIMEOUT_MS) {
                reachedReady.await()
            }

            withContext(Dispatchers.Main.immediate) {
                controller.seekTo(SEEK_TARGET_MS)
                assertTrue(controller.currentPosition >= SEEK_MIN_EXPECTED_MS)
            }

            withTimeout(TEST_TIMEOUT_MS) {
                reachedEnded.await()
            }
        }
    }

    @Test
    fun unknownMediaIdIsSilentlyIgnored() {
        runBlocking {
            val controller = connectController()

            withContext(Dispatchers.Main.immediate) {
                controller.setMediaItem(MediaItem.Builder().setMediaId(UNKNOWN_TRACK_ID.toString()).build())
                controller.prepare()
            }

            delay(FOCUS_SETTLE_WAIT_MS)
            withContext(Dispatchers.Main.immediate) {
                assertEquals(0, controller.mediaItemCount)
            }
        }
    }

    @Test
    fun corruptTrackSkipsAutomaticallyToValidNextTrack() {
        runBlocking {
            val controller = connectController()
            val playedSample = CompletableDeferred<Unit>()

            withContext(Dispatchers.Main.immediate) {
                controller.addListener(
                    object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (
                                playbackState == Player.STATE_READY &&
                                controller.currentMediaItem?.mediaId == SAMPLE_TRACK_ID.toString() &&
                                !playedSample.isCompleted
                            ) {
                                playedSample.complete(Unit)
                            }
                        }
                    },
                )
                controller.setMediaItems(
                    listOf(
                        MediaItem.Builder().setMediaId(CORRUPT_TRACK_ID.toString()).build(),
                        MediaItem.Builder().setMediaId(SAMPLE_TRACK_ID.toString()).build(),
                    ),
                    0,
                    0L,
                )
                controller.prepare()
                controller.play()
            }

            withTimeout(TEST_TIMEOUT_MS) {
                playedSample.await()
            }

            withContext(Dispatchers.Main.immediate) {
                assertEquals(SAMPLE_TRACK_ID.toString(), controller.currentMediaItem?.mediaId)
            }
        }
    }

    @Test
    fun audioFocusTransientResumesAndPermanentStaysPaused() {
        runBlocking {
            val controller = connectController()
            val startedPlaying = CompletableDeferred<Unit>()

            withContext(Dispatchers.Main.immediate) {
                controller.addListener(
                    object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            if (isPlaying && !startedPlaying.isCompleted) {
                                startedPlaying.complete(Unit)
                            }
                        }
                    },
                )
                controller.setMediaItem(MediaItem.Builder().setMediaId(SAMPLE_TRACK_ID.toString()).build())
                controller.prepare()
                controller.play()
            }

            withTimeout(TEST_TIMEOUT_MS) {
                startedPlaying.await()
            }

            val audioManager = targetContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val focusAttrs =
                AudioAttributes
                    .Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()

            val transientRequest =
                AudioFocusRequest
                    .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(focusAttrs)
                    .setOnAudioFocusChangeListener {}
                    .build()

            val transientGrant = audioManager.requestAudioFocus(transientRequest)
            assertEquals(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, transientGrant)

            awaitControllerCondition { !it.isPlaying }
            audioManager.abandonAudioFocusRequest(transientRequest)
            awaitControllerCondition { it.isPlaying }

            val permanentRequest =
                AudioFocusRequest
                    .Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(focusAttrs)
                    .setOnAudioFocusChangeListener {}
                    .build()

            val permanentGrant = audioManager.requestAudioFocus(permanentRequest)
            assertEquals(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, permanentGrant)

            awaitControllerCondition { !it.isPlaying }
            audioManager.abandonAudioFocusRequest(permanentRequest)

            delay(FOCUS_SETTLE_WAIT_MS)
            withContext(Dispatchers.Main.immediate) {
                assertFalse(controller.isPlaying)
            }
        }
    }

    @Test
    fun activePlaybackRunsServiceInForegroundAndStopsWhenPaused() {
        runBlocking {
            val controller = connectController()
            val startedPlaying = CompletableDeferred<Unit>()

            withContext(Dispatchers.Main.immediate) {
                controller.addListener(
                    object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            if (isPlaying && !startedPlaying.isCompleted) {
                                startedPlaying.complete(Unit)
                            }
                        }
                    },
                )
                controller.setMediaItem(MediaItem.Builder().setMediaId(SAMPLE_TRACK_ID.toString()).build())
                controller.prepare()
                controller.play()
            }

            withTimeout(TEST_TIMEOUT_MS) {
                startedPlaying.await()
            }

            withTimeout(TEST_TIMEOUT_MS) {
                while (!isPlaybackServiceForeground()) {
                    delay(FOCUS_POLL_STEP_MS)
                }
            }
            assertTrue(isPlaybackServiceForeground())

            withContext(Dispatchers.Main.immediate) {
                controller.pause()
            }
            awaitControllerCondition { !it.isPlaying }
        }
    }

    @Test
    fun mediaBrowserNavigatesRootAndSongsAndRejectsUnknownCommand() {
        runBlocking {
            val browser = connectBrowser()
            val rootResult =
                withContext(Dispatchers.Main.immediate) {
                    browser.getLibraryRoot(null).await()
                }
            assertEquals(LibraryResult.RESULT_SUCCESS, rootResult.resultCode)
            assertEquals(MediaLibraryBrowser.ROOT_ID, rootResult.value?.mediaId)

            val foldersResult =
                withContext(Dispatchers.Main.immediate) {
                    browser.getChildren(MediaLibraryBrowser.ROOT_ID, 0, 10, null).await()
                }
            assertEquals(LibraryResult.RESULT_SUCCESS, foldersResult.resultCode)
            assertEquals(6, foldersResult.value?.size)

            val unknownCmdResult =
                withContext(Dispatchers.Main.immediate) {
                    browser.sendCustomCommand(SessionCommand("com.test.UNKNOWN", Bundle.EMPTY), Bundle.EMPTY).await()
                }
            assertEquals(SessionError.ERROR_PERMISSION_DENIED, unknownCmdResult.resultCode)

            withContext(Dispatchers.Main.immediate) {
                browser.setMediaItem(MediaItem.Builder().setMediaId(SAMPLE_TRACK_ID.toString()).build())
                browser.prepare()
            }
            withTimeout(TEST_TIMEOUT_MS) {
                while (
                    withContext(Dispatchers.Main.immediate) {
                        browser.currentMediaItem?.mediaId != SAMPLE_TRACK_ID.toString() ||
                            browser.playbackState != Player.STATE_READY
                    }
                ) {
                    delay(FOCUS_POLL_STEP_MS)
                }
            }
            val toggleFavoriteResult =
                withContext(Dispatchers.Main.immediate) {
                    browser.sendCustomCommand(PlaybackSessionCommands.TOGGLE_FAVORITE_COMMAND, Bundle.EMPTY).await()
                }
            assertEquals(SessionResult.RESULT_SUCCESS, toggleFavoriteResult.resultCode)
        }
    }

    private fun isPlaybackServiceForeground(): Boolean {
        val am = targetContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        @Suppress("DEPRECATION")
        return am.getRunningServices(Int.MAX_VALUE).any { info ->
            info.service.className == PlaybackService::class.java.name && info.foreground
        }
    }

    private suspend fun connectBrowser(): MediaBrowser =
        withContext(Dispatchers.Main.immediate) {
            val token = SessionToken(targetContext, ComponentName(targetContext, PlaybackService::class.java))
            val future = MediaBrowser.Builder(targetContext, token).buildAsync()
            browserFuture = future
            future.await()
        }

    private suspend fun connectController(): MediaController =
        withContext(Dispatchers.Main.immediate) {
            val token = SessionToken(targetContext, ComponentName(targetContext, PlaybackService::class.java))
            val future = MediaController.Builder(targetContext, token).buildAsync()
            controllerFuture = future
            future.await()
        }

    private suspend fun awaitControllerCondition(predicate: (MediaController) -> Boolean) {
        val controller =
            withContext(Dispatchers.Main.immediate) {
                controllerFuture?.get()
            } ?: error("MediaController not connected")
        withTimeout(TEST_TIMEOUT_MS) {
            while (true) {
                val matched = withContext(Dispatchers.Main.immediate) { predicate(controller) }
                if (matched) break
                delay(FOCUS_POLL_STEP_MS)
            }
        }
    }

    private fun createTestTrackEntity(
        id: Long,
        uri: String,
        title: String,
        durationMs: Long,
        mimeType: String,
        sizeBytes: Long,
    ): TrackEntity =
        TrackEntity(
            id = id,
            uri = uri,
            title = title,
            artistId = 1L,
            artistName = "Test Artist",
            albumId = 1L,
            albumTitle = "Test Album",
            durationMs = durationMs,
            trackNumber = 1,
            discNumber = 1,
            year = 2026,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            dateAddedSec = 1L,
            dateModifiedSec = 1L,
            lastSeenScanId = Long.MAX_VALUE,
        )
}
