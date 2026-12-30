package com.example.aichat.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.exp
import kotlin.math.pow

@RunWith(RobolectricTestRunner::class)
class AmbientLinearLightTest {

    @Test
    fun captureAndOutputGridsHaveExpectedDimensions() {
        assertEquals(96, AmbientCaptureWidth)
        assertEquals(54, AmbientCaptureHeight)
        assertEquals(32, AmbientGlowColumns)
        assertEquals(18, AmbientGlowRows)

        val output = newOutput()
        assertTrue(AmbientLinearLight().process(solidFrame(Color.RED), output, elapsedMillis = 0))

        assertEquals(AmbientGlowColumns, output.width)
        assertEquals(AmbientGlowRows, output.height)
        assertEquals(Bitmap.Config.ARGB_8888, output.config)
    }

    @Test
    fun processRejectsInvalidFrameAndOutputFormats() {
        val light = AmbientLinearLight()
        val output = newOutput()
        val frame = solidFrame(Color.RED)

        assertThrows(IllegalArgumentException::class.java) {
            light.process(Bitmap.createBitmap(95, 54, Bitmap.Config.ARGB_8888), output, 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            light.process(frame, Bitmap.createBitmap(32, 17, Bitmap.Config.ARGB_8888), 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            light.process(frame, Bitmap.createBitmap(32, 18, Bitmap.Config.RGB_565), 0)
        }
    }

    @Test
    fun solidColorIsDimmedInLinearLight() {
        val output = newOutput()

        assertTrue(AmbientLinearLight().process(solidFrame(Color.RED), output, elapsedMillis = 0))

        for (pixel in listOf(output.getPixel(16, 9), output.getPixel(0, 0), output.getPixel(31, 17))) {
            assertEquals(255, Color.alpha(pixel))
            assertTrue(Color.red(pixel) in 142..146)
            assertEquals(0, Color.green(pixel))
            assertEquals(0, Color.blue(pixel))
        }
    }

    @Test
    fun firstFrameAndResetPublishImmediately() {
        val light = AmbientLinearLight()
        val output = newOutput()
        assertTrue(light.process(solidFrame(Color.RED), output, elapsedMillis = 0))
        val red = output.getPixel(16, 9)

        assertFalse(light.process(solidFrame(Color.BLUE), output, elapsedMillis = 0))
        assertEquals(red, output.getPixel(16, 9))

        light.reset()
        assertTrue(light.process(solidFrame(Color.BLUE), output, elapsedMillis = 0))
        val blue = output.getPixel(16, 9)
        assertTrue(Color.blue(blue) in 142..146)
        assertEquals(0, Color.red(blue))
        assertEquals(0, Color.green(blue))
    }

    @Test
    fun temporalSmoothingAlphaUsesElapsedTime() {
        assertEquals(0f, temporalSmoothingAlpha(0), 0f)
        assertEquals(0f, temporalSmoothingAlpha(-1), 0f)
        assertEquals((1.0 - exp(-1.0)).toFloat(), temporalSmoothingAlpha(600), 0.000001f)
        assertEquals(1f, temporalSmoothingAlpha(Long.MAX_VALUE), 0f)
    }

    @Test
    fun elapsedTimeControlsTemporalInterpolation() {
        val light = AmbientLinearLight()
        val output = newOutput()
        assertTrue(light.process(solidFrame(Color.BLACK), output, elapsedMillis = 0))

        assertFalse(light.process(solidFrame(Color.WHITE), output, elapsedMillis = 0))
        assertEquals(Color.BLACK, output.getPixel(16, 9))

        assertTrue(light.process(solidFrame(Color.WHITE), output, elapsedMillis = 600))
        val expected = encodeLinear(0.28f * temporalSmoothingAlpha(600))
        val intermediate = output.getPixel(16, 9)
        assertEquals(expected, Color.red(intermediate))
        assertEquals(expected, Color.green(intermediate))
        assertEquals(expected, Color.blue(intermediate))

        assertTrue(light.process(solidFrame(Color.WHITE), output, elapsedMillis = Long.MAX_VALUE))
        val converged = output.getPixel(16, 9)
        assertEquals(encodeLinear(0.28f), Color.red(converged))
        assertEquals(encodeLinear(0.28f), Color.green(converged))
        assertEquals(encodeLinear(0.28f), Color.blue(converged))
    }

    @Test
    fun temporalStateIsNotChromaBoostedOrGainAdjusted() {
        val light = AmbientLinearLight()
        val output = newOutput()
        assertTrue(light.process(solidFrame(Color.BLACK), output, elapsedMillis = 0))

        assertTrue(light.process(solidFrame(Color.RED), output, elapsedMillis = 600))

        val alpha = temporalSmoothingAlpha(600)
        val luma = 0.2126f * alpha
        val boostedRed = luma + (alpha - luma) * 1.15f
        val pixel = output.getPixel(16, 9)
        assertEquals(encodeLinear(boostedRed * 0.28f), Color.red(pixel))
        assertEquals(0, Color.green(pixel))
        assertEquals(0, Color.blue(pixel))
    }

    @Test
    fun identicalConvergedFrameDoesNotWriteOutput() {
        val light = AmbientLinearLight()
        val output = newOutput()
        val frame = solidFrame(Color.RED)
        assertTrue(light.process(frame, output, elapsedMillis = 0))
        output.eraseColor(Color.MAGENTA)

        assertFalse(light.process(frame, output, elapsedMillis = 600))

        assertEquals(Color.MAGENTA, output.getPixel(0, 0))
        assertEquals(Color.MAGENTA, output.getPixel(31, 17))
    }

    @Test
    fun outputBitmapIsReusableAcrossFrames() {
        val light = AmbientLinearLight()
        val output = newOutput()
        assertTrue(light.process(solidFrame(Color.RED), output, elapsedMillis = 0))

        assertTrue(light.process(solidFrame(Color.BLUE), output, elapsedMillis = Long.MAX_VALUE))
        val blue = output.getPixel(16, 9)
        assertTrue(Color.blue(blue) in 142..146)
        assertEquals(0, Color.red(blue))

        assertTrue(light.process(solidFrame(Color.GREEN), output, elapsedMillis = Long.MAX_VALUE))
        val green = output.getPixel(16, 9)
        assertTrue(Color.green(green) in 142..146)
        assertEquals(0, Color.red(green))
        assertEquals(0, Color.blue(green))
        assertEquals(AmbientGlowColumns, output.width)
        assertEquals(AmbientGlowRows, output.height)
    }

    private fun newOutput() =
        Bitmap.createBitmap(AmbientGlowColumns, AmbientGlowRows, Bitmap.Config.ARGB_8888)

    private fun solidFrame(color: Int) =
        Bitmap.createBitmap(AmbientCaptureWidth, AmbientCaptureHeight, Bitmap.Config.ARGB_8888).apply {
            eraseColor(color)
        }

    private fun encodeLinear(linear: Float): Int {
        val srgb = if (linear <= 0.0031308f) {
            linear * 12.92f
        } else {
            1.055f * linear.pow(1f / 2.4f) - 0.055f
        }
        return (srgb * 255f + 0.5f).toInt().coerceIn(0, 255)
    }
}
