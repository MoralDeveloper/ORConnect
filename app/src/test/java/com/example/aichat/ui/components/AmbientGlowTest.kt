package com.example.aichat.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
    fun aSolidPictureGivesAGlowOfItsColour() {
        val glow = ambientGlow(solidPicture(Color.RED, width = 4, height = 3)).asAndroidBitmap()

        assertEquals(Color.RED, glow.getPixel(16, 9))
        assertEquals(Color.RED, glow.getPixel(0, 0))
        assertEquals(Color.RED, glow.getPixel(31, 17))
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

    private fun solidPicture(color: Int, width: Int, height: Int) =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.asImageBitmap()
}
