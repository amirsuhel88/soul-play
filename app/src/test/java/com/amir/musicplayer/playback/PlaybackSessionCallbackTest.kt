package com.amir.musicplayer.playback

import android.content.Context
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import androidx.media3.test.utils.FakePlayer
import androidx.test.core.app.ApplicationProvider
import com.amir.musicplayer.testing.FakeLibraryRepository
import com.amir.musicplayer.testing.FakePlaybackResumptionStore
import com.amir.musicplayer.testing.FakePlaylistRepository
import com.amir.musicplayer.testing.aTrack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackSessionCallbackTest {
    private lateinit var appContext: Context
    private lateinit var session: MediaLibraryService.MediaLibrarySession

    @Before
    fun setUp() {
        appContext = ApplicationProvider.getApplicationContext()
        val repo = FakeLibraryRepository()
        session =
            MediaLibraryService.MediaLibrarySession
                .Builder(
                    appContext,
                    FakePlayer(),
                    PlaybackSessionCallback(
                        context = appContext,
                        libraryRepository = repo,
                        playbackResumptionStore = FakePlaybackResumptionStore(),
                        mediaLibraryBrowser = MediaLibraryBrowser(appContext, repo, FakePlaylistRepository()),
                        scope = TestScope(UnconfinedTestDispatcher()),
                    ),
                ).setId(UUID.randomUUID().toString())
                .build()
    }

    @After
    fun tearDown() {
        session.release()
    }

    @Test
    fun `onAddMediaItems resolves real DB URIs and silently drops unknown ids`() =
        runTest {
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value =
                        listOf(
                            aTrack(id = 10L, title = "Song Ten"),
                            aTrack(id = 20L, title = "Song Twenty"),
                        )
                }
            val callback = createCallback(repo = repo)
            val clientRequests =
                listOf(
                    MediaItem
                        .Builder()
                        .setMediaId("10")
                        .setUri("file:///spoofed/path")
                        .build(),
                    MediaItem.Builder().setMediaId("999").build(),
                    MediaItem.Builder().setMediaId("20").build(),
                )

            val resolved =
                callback
                    .onAddMediaItems(
                        mediaSession = session,
                        controller = testControllerInfo(),
                        mediaItems = clientRequests,
                    ).await()

            assertEquals(2, resolved.size)
            assertEquals("10", resolved[0].mediaId)
            assertEquals("content://media/external/audio/media/10", resolved[0].localConfiguration?.uri.toString())
            assertEquals("20", resolved[1].mediaId)
            assertEquals("content://media/external/audio/media/20", resolved[1].localConfiguration?.uri.toString())
        }

    @Test
    fun `onSetMediaItems adjusts startIndex when earlier unknown items are dropped`() =
        runTest {
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value = listOf(aTrack(id = 2L), aTrack(id = 3L))
                }
            val callback = createCallback(repo = repo)
            val clientRequests =
                listOf(
                    MediaItem.Builder().setMediaId("999").build(),
                    MediaItem.Builder().setMediaId("2").build(),
                    MediaItem.Builder().setMediaId("3").build(),
                )

            val result =
                callback
                    .onSetMediaItems(
                        mediaSession = session,
                        controller = testControllerInfo(),
                        mediaItems = clientRequests,
                        startIndex = 2,
                        startPositionMs = 5_000L,
                    ).await()

            assertEquals(listOf("2", "3"), result.mediaItems.map { it.mediaId })
            assertEquals(1, result.startIndex)
            assertEquals(5_000L, result.startPositionMs)
        }

    @Test
    fun `onCustomCommand rejects unknown commands`() =
        runTest {
            val callback = createCallback()

            val result =
                callback
                    .onCustomCommand(
                        session = session,
                        controller = testControllerInfo(),
                        customCommand = SessionCommand("com.attacker.UNKNOWN", Bundle.EMPTY),
                        args = Bundle.EMPTY,
                    ).await()

            assertEquals(SessionError.ERROR_NOT_SUPPORTED, result.resultCode)
        }

    @Test
    fun `onSetMediaItems with only unknown ids returns unset startIndex`() =
        runTest {
            val callback = createCallback()

            val result =
                callback
                    .onSetMediaItems(
                        mediaSession = session,
                        controller = testControllerInfo(),
                        mediaItems = listOf(MediaItem.Builder().setMediaId("bad").build()),
                        startIndex = 0,
                        startPositionMs = 1_000L,
                    ).await()

            assertEquals(0, result.mediaItems.size)
            assertEquals(C.INDEX_UNSET, result.startIndex)
        }

    @Test
    fun `onConnect accepts trusted and own-package controllers and rejects untrusted ones`() =
        runTest {
            val callback = createCallback()

            val ownResult =
                callback.onConnect(
                    session,
                    testControllerInfo(packageName = appContext.packageName, isTrusted = false),
                )
            assertTrue(ownResult.isAccepted)
            assertTrue(ownResult.availableSessionCommands.contains(PlaybackSessionCommands.TOGGLE_FAVORITE_COMMAND))

            val trustedResult =
                callback.onConnect(
                    session,
                    testControllerInfo(packageName = "com.android.systemui", isTrusted = true),
                )
            assertTrue(trustedResult.isAccepted)

            val untrustedResult =
                callback.onConnect(
                    session,
                    testControllerInfo(packageName = "com.evil.app", isTrusted = false),
                )
            assertFalse(untrustedResult.isAccepted)
        }

    @Test
    fun `onCustomCommand toggles favorite for active track`() =
        runTest {
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value = listOf(aTrack(id = 42L, isFavorite = false))
                }
            val player =
                FakePlayer().apply {
                    setMediaItem(aTrack(id = 42L).toMediaItem())
                }
            val localSession =
                MediaSession
                    .Builder(appContext, player)
                    .setId(UUID.randomUUID().toString())
                    .build()
            try {
                val callback = createCallback(repo = repo)
                val result =
                    callback
                        .onCustomCommand(
                            session = localSession,
                            controller = testControllerInfo(),
                            customCommand = PlaybackSessionCommands.TOGGLE_FAVORITE_COMMAND,
                            args = Bundle.EMPTY,
                        ).await()

                assertEquals(SessionResult.RESULT_SUCCESS, result.resultCode)
                val updated = repo.tracksFlow.value.first()
                assertTrue(updated.isFavorite)
            } finally {
                localSession.release()
            }
        }

    @Test
    fun `onPlaybackResumption restores saved queue, adjusted index, and position`() =
        runTest {
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value = listOf(aTrack(id = 20L), aTrack(id = 30L))
                }
            val resumptionStore =
                FakePlaybackResumptionStore(
                    SavedPlaybackQueue(
                        trackIds = listOf(10L, 20L, 30L),
                        startIndex = 2,
                        startPositionMs = 45_000L,
                    ),
                )
            val callback = createCallback(repo = repo, resumptionStore = resumptionStore)

            val result =
                callback
                    .onPlaybackResumption(
                        mediaSession = session,
                        controller = testControllerInfo(),
                        isForPlayback = true,
                    ).await()

            assertEquals(listOf("20", "30"), result.mediaItems.map { it.mediaId })
            assertEquals(1, result.startIndex)
            assertEquals(45_000L, result.startPositionMs)
        }

    @Test
    fun `onPlaybackResumption restores repeat mode, shuffle metadata, and currentTrackId`() =
        runTest {
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value = listOf(aTrack(id = 20L), aTrack(id = 30L))
                }
            val resumptionStore =
                FakePlaybackResumptionStore(
                    SavedPlaybackQueue(
                        trackIds = listOf(10L, 30L, 20L),
                        startIndex = 0,
                        startPositionMs = 18_500L,
                        currentTrackId = 20L,
                        originalTrackIds = listOf(10L, 20L, 30L),
                        repeatMode = RepeatMode.One,
                        shuffleEnabled = true,
                    ),
                )
            val player = FakePlayer()
            val localSession =
                MediaSession
                    .Builder(appContext, player)
                    .setId(UUID.randomUUID().toString())
                    .build()
            try {
                var syncedShuffle: Boolean? = null
                var syncedOriginal: List<Long>? = null
                val callback =
                    createCallback(repo = repo, resumptionStore = resumptionStore).apply {
                        queueMetadataListener = { shuffle, original ->
                            syncedShuffle = shuffle
                            syncedOriginal = original
                        }
                    }

                val result =
                    callback
                        .onPlaybackResumption(
                            mediaSession = localSession,
                            controller = testControllerInfo(),
                            isForPlayback = false,
                        ).await()

                assertEquals(listOf("30", "20"), result.mediaItems.map { it.mediaId })
                assertEquals(1, result.startIndex)
                assertEquals(18_500L, result.startPositionMs)
                assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode)
                assertEquals(true, syncedShuffle)
                assertEquals(listOf(20L, 30L), syncedOriginal)
            } finally {
                localSession.release()
            }
        }

    @Test(expected = UnsupportedOperationException::class)
    fun `onPlaybackResumption fails when no queue is saved`() =
        runTest {
            val callback = createCallback()

            callback
                .onPlaybackResumption(
                    mediaSession = session,
                    controller = testControllerInfo(),
                    isForPlayback = true,
                ).await()
        }

    @Test
    fun `onAddMediaItems resolves voice search query from RequestMetadata`() =
        runTest {
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value =
                        listOf(
                            aTrack(id = 1L, title = "Starlight", artistName = "Muse"),
                            aTrack(id = 2L, title = "Moonwalk", artistName = "Other"),
                        )
                }
            val callback = createCallback(repo = repo)
            val voiceItem =
                MediaItem
                    .Builder()
                    .setRequestMetadata(
                        MediaItem.RequestMetadata
                            .Builder()
                            .setSearchQuery("Starlight")
                            .build(),
                    ).build()

            val resolved =
                callback
                    .onAddMediaItems(
                        mediaSession = session,
                        controller = testControllerInfo(),
                        mediaItems = listOf(voiceItem),
                    ).await()

            assertEquals(listOf("1"), resolved.map { it.mediaId })
        }

    @Test
    fun `library browse and search reject untrusted controllers and page trusted results`() =
        runTest {
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value = listOf(aTrack(id = 1L, title = "Alpha"), aTrack(id = 2L, title = "Beta"))
                }
            val callback = createCallback(repo = repo)

            val untrustedRoot =
                callback
                    .onGetLibraryRoot(
                        session = session,
                        browser = testControllerInfo(packageName = "com.evil.app", isTrusted = false),
                        params = null,
                    ).await()
            assertEquals(SessionError.ERROR_PERMISSION_DENIED, untrustedRoot.resultCode)

            val childrenResult =
                callback
                    .onGetChildren(
                        session = session,
                        browser = testControllerInfo(),
                        parentId = MediaLibraryBrowser.ID_SONGS,
                        page = 0,
                        pageSize = 1,
                        params = null,
                    ).await()
            assertEquals(LibraryResult.RESULT_SUCCESS, childrenResult.resultCode)
            assertEquals(listOf("1"), childrenResult.value?.map { it.mediaId })

            val searchResult =
                callback
                    .onGetSearchResult(
                        session = session,
                        browser = testControllerInfo(),
                        query = "Beta",
                        page = 0,
                        pageSize = 10,
                        params = null,
                    ).await()
            assertEquals(LibraryResult.RESULT_SUCCESS, searchResult.resultCode)
            assertEquals(listOf("2"), searchResult.value?.map { it.mediaId })
        }

    private fun TestScope.createCallback(
        repo: FakeLibraryRepository = FakeLibraryRepository(),
        resumptionStore: FakePlaybackResumptionStore = FakePlaybackResumptionStore(),
    ): PlaybackSessionCallback =
        PlaybackSessionCallback(
            context = appContext,
            libraryRepository = repo,
            playbackResumptionStore = resumptionStore,
            mediaLibraryBrowser = MediaLibraryBrowser(appContext, repo, FakePlaylistRepository()),
            scope = TestScope(UnconfinedTestDispatcher(testScheduler)),
        )

    private fun testControllerInfo(
        packageName: String = "com.amir.musicplayer.test",
        isTrusted: Boolean = true,
    ): MediaSession.ControllerInfo =
        MediaSession.ControllerInfo.createTestOnlyControllerInfo(
            packageName,
            0,
            0,
            1,
            1,
            isTrusted,
            Bundle.EMPTY,
            true,
        )
}
