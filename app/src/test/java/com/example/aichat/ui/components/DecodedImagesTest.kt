package com.example.aichat.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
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

    @Test
    fun aLandscapePictureTaggedAsRotatedNinetyDegreesIsDecodedUpright() {
        // The top-left corner is red, as the sensor stored it. A quarter turn clockwise moves it to the top right.
        val sensorPixels = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        Canvas(sensorPixels).drawColor(Color.BLACK)
        for (x in 0 until 10) for (y in 0 until 10) sensorPixels.setPixel(x, y, Color.RED)
        val bytes = jpegBytesWithOrientation(sensorPixels, ExifInterface.ORIENTATION_ROTATE_90)

        val decoded = decodeDownsampledImage(bytes)

        assertSize(decoded, width = 20, height = 40)
        val pixels = decoded!!.asAndroidBitmap()
        assertTrue(isRed(pixels.getPixel(15, 5)))
        assertFalse(isRed(pixels.getPixel(5, 5)))
    }

    private fun isRed(color: Int): Boolean = Color.red(color) > 200 && Color.green(color) < 60

    private fun assertSize(bitmap: ImageBitmap?, width: Int, height: Int) {
        assertEquals(width to height, bitmap?.let { it.width to it.height })
    }
}

