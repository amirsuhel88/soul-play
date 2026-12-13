package com.amir.musicplayer.playback

import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.data.local.artwork.AlbumArtBitmapLoader
import com.amir.musicplayer.testing.FakeLibraryRepository
import com.amir.musicplayer.testing.aTrack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppBitmapLoaderTest {
    @Test
    fun `supportsMimeType accepts image mime types only`() =
        runTest {
            val loader = createLoader(bitmap = null)
            assertTrue(loader.supportsMimeType("image/png"))
            assertTrue(loader.supportsMimeType("image/jpeg"))
            assertFalse(loader.supportsMimeType("audio/mpeg"))
        }

    @Test
    fun `loadBitmap resolves albumart URI through album track URI at 512 px`() =
        runTest {
            val expectedBitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            var capturedArt: AlbumArt? = null
            var capturedSize: Int? = null
            val repo =
                FakeLibraryRepository().apply {
                    tracksFlow.value =
                        listOf(
                            aTrack(
                                id = 5L,
                                albumId = 77L,
                                albumTitle = "Moonlight",
                            ),
                        )
                }
            val fakeArtLoader =
                object : AlbumArtBitmapLoader {
                    override suspend fun load(
                        albumArt: AlbumArt,
                        sizePx: Int,
                    ): Bitmap? {
                        capturedArt = albumArt
                        capturedSize = sizePx
                        return expectedBitmap
                    }
                }
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val loader =
                AppBitmapLoader(
                    artworkLoader = fakeArtLoader,
                    libraryRepository = repo,
                    ioDispatcher = dispatcher,
                    scope = TestScope(dispatcher),
                )

            val loaded = loader.loadBitmap(Uri.parse("content://media/external/audio/albumart/77")).await()

            assertSame(expectedBitmap, loaded)
            assertEquals(512, capturedSize)
            assertEquals(77L, capturedArt?.albumId)
            assertEquals("content://media/external/audio/media/5", capturedArt?.trackUri)
        }

    @Test(expected = IllegalStateException::class)
    fun `loadBitmap fails cleanly when artwork is unavailable`() =
        runTest {
            val loader = createLoader(bitmap = null)
            loader.loadBitmap(Uri.parse("content://media/external/audio/albumart/999")).await()
        }

    private fun kotlinx.coroutines.test.TestScope.createLoader(bitmap: Bitmap?): AppBitmapLoader {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        return AppBitmapLoader(
            artworkLoader =
                object : AlbumArtBitmapLoader {
                    override suspend fun load(
                        albumArt: AlbumArt,
                        sizePx: Int,
                    ): Bitmap? = bitmap
                },
            libraryRepository = FakeLibraryRepository(),
            ioDispatcher = dispatcher,
            scope = TestScope(dispatcher),
        )
    }
}
