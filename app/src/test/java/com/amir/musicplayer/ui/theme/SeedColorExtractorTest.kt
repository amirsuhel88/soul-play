package com.amir.musicplayer.ui.theme

import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SeedColorExtractorTest {
    private val extractor = SeedColorExtractor(UnconfinedTestDispatcher())

    @Test
    fun `extractSeed returns fallback for fully grey bitmap`() =
        runTest {
            val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.rgb(128, 128, 128))

            val result = extractor.extractSeed(bitmap)

            assertEquals(FALLBACK_THEME_SEED, result.seed)
        }

    @Test
    fun `extractSeed returns saturated seed for vivid colored bitmap`() =
        runTest {
            val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.rgb(230, 40, 60))

            val result = extractor.extractSeed(bitmap)

            assertTrue(
                "Expected saturated seed (> 0.20f) but got ${hslSaturation(result.seed)}",
                hslSaturation(result.seed) > 0.20f,
            )
        }
}
