package com.amir.musicplayer.data.local.artwork

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import coil3.disk.DiskCache
import coil3.fetch.ImageFetchResult
import coil3.fetch.SourceFetchResult
import coil3.request.CachePolicy
import coil3.request.Options
import coil3.size.Dimension
import coil3.size.Size
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlbumArtCachingTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var diskCache: DiskCache

    @Before
    fun setUp() {
        diskCache =
            DiskCache
                .Builder()
                .directory(tempFolder.newFolder("coil_art_cache").toOkioPath())
                .maxSizeBytes(2L * 1024L * 1024L)
                .build()
    }

    @After
    fun tearDown() {
        diskCache.shutdown()
    }

    @Test
    fun `keyer isolates requested dimensions and ungrouped track URIs`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val keyer = AlbumArtKeyer()
        val albumArt = AlbumArt(albumId = 42L, trackUri = "content://audio/1", albumTitle = "Moon")

        val smallKey =
            keyer.key(
                data = albumArt,
                options = Options(context = context, size = Size(144, 144)),
            )
        val largeKey =
            keyer.key(
                data = albumArt,
                options = Options(context = context, size = Size(512, 512)),
            )
        assertNotEquals(smallKey, largeKey)
        assertEquals("album:42:144x144", smallKey)

        val ungroupedA = AlbumArt(albumId = 0L, trackUri = "content://audio/10", albumTitle = "Single A")
        val ungroupedB = AlbumArt(albumId = 0L, trackUri = "content://audio/11", albumTitle = "Single B")
        val keyA = keyer.key(ungroupedA, Options(context = context, size = Size(144, 144)))
        val keyB = keyer.key(ungroupedB, Options(context = context, size = Size(144, 144)))
        assertNotEquals(keyA, keyB)
    }

    @Test
    fun `fetcher uses requested size, writes disk cache once, and serves subsequent hits from disk`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Application>()
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            var loadCount = 0
            val requestedSizes = mutableListOf<Int>()
            val fakeLoader =
                object : AlbumArtBitmapLoader {
                    override suspend fun load(
                        albumArt: AlbumArt,
                        sizePx: Int,
                    ): Bitmap {
                        loadCount += 1
                        requestedSizes += sizePx
                        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                    }
                }
            val art = AlbumArt(albumId = 7L, trackUri = "file:///nonexistent/track.mp3", albumTitle = "Pulse")
            val options =
                Options(
                    context = context,
                    size = Size(Dimension.Pixels(128), Dimension.Pixels(128)),
                )

            val firstResult =
                AlbumArtFetcher(
                    data = art,
                    loader = fakeLoader,
                    options = options,
                    diskCache = diskCache,
                    ioDispatcher = dispatcher,
                ).fetch()

            assertTrue(firstResult is SourceFetchResult)
            assertEquals(1, loadCount)
            assertEquals(listOf(128), requestedSizes)
            assertTrue(diskCache.size > 0L)
            (firstResult as SourceFetchResult).source.close()

            val secondResult =
                AlbumArtFetcher(
                    data = art,
                    loader = fakeLoader,
                    options = options,
                    diskCache = diskCache,
                    ioDispatcher = dispatcher,
                ).fetch()

            assertTrue(secondResult is SourceFetchResult)
            assertEquals(1, loadCount)
            (secondResult as SourceFetchResult).source.close()
        }

    @Test
    fun `fetcher returns null on blank URI and skips disk cache when disabled`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Application>()
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            var loadCount = 0
            val fakeLoader =
                object : AlbumArtBitmapLoader {
                    override suspend fun load(
                        albumArt: AlbumArt,
                        sizePx: Int,
                    ): Bitmap {
                        loadCount += 1
                        return Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                    }
                }

            val blankResult =
                AlbumArtFetcher(
                    data = AlbumArt(albumId = 1L, trackUri = "  ", albumTitle = "Empty"),
                    loader = fakeLoader,
                    options = Options(context = context),
                    diskCache = diskCache,
                    ioDispatcher = dispatcher,
                ).fetch()
            assertNull(blankResult)
            assertEquals(0, loadCount)

            val noCacheResult =
                AlbumArtFetcher(
                    data = AlbumArt(albumId = 2L, trackUri = "file:///missing/song.mp3", albumTitle = "Direct"),
                    loader = fakeLoader,
                    options =
                        Options(
                            context = context,
                            size = Size(Dimension.Pixels(96), Dimension.Pixels(96)),
                            diskCachePolicy = CachePolicy.DISABLED,
                        ),
                    diskCache = diskCache,
                    ioDispatcher = dispatcher,
                ).fetch()
            assertTrue(noCacheResult is ImageFetchResult)
            assertEquals(1, loadCount)
            assertEquals(0L, diskCache.size)
        }
}
