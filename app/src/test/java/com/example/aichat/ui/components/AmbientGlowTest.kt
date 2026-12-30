package com.example.aichat.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AmbientGlowTest {

    @Test
    fun theGlowIsAGridOfCells() {
        val glow = ambientGlow(solidPicture(Color.GREEN, width = 4, height = 3))

        assertEquals(32, glow.width)
        assertEquals(18, glow.height)
    }

    @Test
    fun aSolidPictureGivesAGlowOfItsColourDimmedInLinearLight() {
        val glow = ambientGlow(solidPicture(Color.RED, width = 4, height = 3)).asAndroidBitmap()

        // 0.28 of full red in linear light encodes to about 144 in sRGB; green and blue stay at zero.
        for (pixel in listOf(glow.getPixel(16, 9), glow.getPixel(0, 0), glow.getPixel(31, 17))) {
            assertTrue(Color.red(pixel) in 142..146)
            assertEquals(0, Color.green(pixel))
            assertEquals(0, Color.blue(pixel))
        }
    }

    @Test
    fun theFittedPictureIsCentredAtItsOwnProportions() {
        val picture = fittedRect(Rect(0f, 0f, 100f, 200f), aspect = 1f)

        assertEquals(Rect(0f, 50f, 100f, 150f), picture)
    }

    @Test
    fun theLeftAndRightColoursOfThePictureStayOnTheirSides() {
        val picture = Bitmap.createBitmap(8, 2, Bitmap.Config.ARGB_8888).apply {
            for (x in 0 until 8) {
                for (y in 0 until 2) setPixel(x, y, if (x < 4) Color.RED else Color.BLUE)
            }
        }
        val glow = ambientGlow(picture.asImageBitmap()).asAndroidBitmap()

        val left = glow.getPixel(0, 9)
        val right = glow.getPixel(31, 9)
        assertTrue(Color.red(left) > Color.blue(left))
        assertTrue(Color.blue(right) > Color.red(right))
    }

    @Test
    fun theEdgeFalloffIsSymmetricAroundACentredPicture() {
        val picture = Rect(20f, 40f, 80f, 160f)
        fun alpha(x: Float, y: Float) = ambientEdgeFalloffAlpha(x, y, 100f, 200f, picture)

        assertEquals(alpha(0f, 100f), alpha(100f, 100f), 0.0001f)
        assertEquals(alpha(50f, 0f), alpha(50f, 200f), 0.0001f)
        assertEquals(alpha(0f, 0f), alpha(100f, 200f), 0.0001f)
        assertEquals(alpha(0f, 200f), alpha(100f, 0f), 0.0001f)
    }

    @Test
    fun theCornerFalloffDoesNotDarkenTwice() {
        val picture = Rect(20f, 40f, 80f, 160f)

        val side = ambientEdgeFalloffAlpha(0f, 100f, 100f, 200f, picture)
        val corner = ambientEdgeFalloffAlpha(0f, 0f, 100f, 200f, picture)

        assertEquals(side, corner, 0.0001f)
    }

    @Test
    fun theEdgeFalloffKeepsOppositeBezelsSymmetricForATallPicture() {
        val picture = Rect(40f, 20f, 60f, 380f)
        fun alpha(x: Float, y: Float) = ambientEdgeFalloffAlpha(x, y, 100f, 400f, picture)

        assertEquals(alpha(0f, 200f), alpha(100f, 200f), 0.0001f)
        assertEquals(alpha(50f, 0f), alpha(50f, 400f), 0.0001f)
        assertEquals(alpha(0f, 0f), alpha(100f, 400f), 0.0001f)
        assertEquals(alpha(0f, 400f), alpha(100f, 0f), 0.0001f)
        assertEquals(0f, alpha(50f, 200f), 0.0001f)
    }

    @Test
    fun theGlowCropKeepsTheCenterForASquareDestination() {
        val (offset, size) = ambientCenterCrop(32, 18, 100, 100)

        assertEquals(IntOffset(7, 0), offset)
        assertEquals(IntSize(18, 18), size)
    }

    @Test
    fun theGlowCropKeepsTheCenterForAWideDestination() {
        val (offset, size) = ambientCenterCrop(32, 18, 200, 100)

        assertEquals(IntOffset(0, 1), offset)
        assertEquals(IntSize(32, 16), size)
    }

    @Test
    fun theGlowCropKeepsTheWholeGridAtTheSameAspectRatio() {
        val (offset, size) = ambientCenterCrop(32, 18, 160, 90)

        assertEquals(IntOffset.Zero, offset)
        assertEquals(IntSize(32, 18), size)
    }

    private fun solidPicture(color: Int, width: Int, height: Int) =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.asImageBitmap()
}
