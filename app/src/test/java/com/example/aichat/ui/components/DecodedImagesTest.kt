package com.example.aichat.ui.components

import androidx.compose.ui.graphics.ImageBitmap
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DecodedImagesTest {

    @Test
    fun aPictureLargerThanTheLimitIsSampledDownSoItsLongerSideFits() {
        val decoded = decodeDownsampledImage(pngBytes(width = 3000, height = 1000))

        assertSize(decoded, width = 1500, height = 500)
    }

    @Test
    fun aPictureWithinTheLimitKeepsItsSize() {
        val decoded = decodeDownsampledImage(pngBytes(width = 800, height = 600))

        assertSize(decoded, width = 800, height = 600)
    }

    @Test
    fun aPictureIsSampledToTheLimitForAnyLimit() {
        val decoded = decodeDownsampledImage(pngBytes(width = 1000, height = 300), maxSide = 200)

        assertSize(decoded, width = 125, height = 37)
    }

    private fun assertSize(bitmap: ImageBitmap?, width: Int, height: Int) {
        assertEquals(width to height, bitmap?.let { it.width to it.height })
    }
}
