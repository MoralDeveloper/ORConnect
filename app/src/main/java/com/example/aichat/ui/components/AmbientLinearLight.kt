package com.example.aichat.ui.components

import android.graphics.Bitmap
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow

internal const val AmbientCaptureWidth = 96
internal const val AmbientCaptureHeight = 54
internal const val AmbientGlowColumns = 32
internal const val AmbientGlowRows = 18

private const val AmbientGlowBlurRadius = 2
private const val AmbientGlowBlurPasses = 3
private const val AmbientGlowChromaBoost = 1.15f
private const val AmbientGlowGain = 0.28f
private const val AmbientTemporalSmoothingMillis = 600.0

private val ambientSrgbToLinear = FloatArray(256) { value ->
    val c = value / 255f
    if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
}

internal class AmbientLinearLight {
    private val framePixels = IntArray(AmbientCaptureWidth * AmbientCaptureHeight)
    private val target = FloatArray(AmbientGlowColumns * AmbientGlowRows * 3)
    private val blurScratch = FloatArray(target.size)
    private val current = FloatArray(target.size)
    private val presentation = FloatArray(target.size)
    private val encoded = IntArray(AmbientGlowColumns * AmbientGlowRows)
    private val published = IntArray(encoded.size)
    private var initialized = false

    fun reset() {
        initialized = false
    }

    fun process(frame: Bitmap, output: Bitmap, elapsedMillis: Long): Boolean {
        require(frame.width == AmbientCaptureWidth && frame.height == AmbientCaptureHeight) {
            "Frame must be ${AmbientCaptureWidth}x$AmbientCaptureHeight"
        }
        require(
            output.width == AmbientGlowColumns &&
                output.height == AmbientGlowRows &&
                output.config == Bitmap.Config.ARGB_8888
        ) {
            "Output must be ${AmbientGlowColumns}x$AmbientGlowRows ARGB_8888"
        }

        frame.getPixels(
            framePixels,
            0,
            AmbientCaptureWidth,
            0,
            0,
            AmbientCaptureWidth,
            AmbientCaptureHeight,
        )
        sampleAmbientGrid(framePixels, AmbientCaptureWidth, AmbientCaptureHeight, target)
        blurAmbientGrid(target, blurScratch)

        val firstFrame = !initialized
        if (firstFrame) {
            target.copyInto(current)
            initialized = true
        } else {
            val alpha = temporalSmoothingAlpha(elapsedMillis)
            var changed = false
            for (index in current.indices) {
                val previous = current[index]
                val next = previous + (target[index] - previous) * alpha
                current[index] = next
                if (next != previous) changed = true
            }
            if (!changed) return false
        }

        current.copyInto(presentation)
        boostAmbientChroma(presentation)
        writeAmbientGlowPixels(presentation, encoded)
        if (!firstFrame && encoded.contentEquals(published)) return false

        encoded.copyInto(published)
        output.setPixels(
            encoded,
            0,
            AmbientGlowColumns,
            0,
            0,
            AmbientGlowColumns,
            AmbientGlowRows,
        )
        return true
    }
}

internal fun temporalSmoothingAlpha(elapsedMillis: Long): Float {
    val elapsed = elapsedMillis.coerceAtLeast(0L).toDouble()
    return (1.0 - exp(-elapsed / AmbientTemporalSmoothingMillis)).toFloat()
}

internal fun sampleAmbientGrid(pixels: IntArray, width: Int, height: Int, out: FloatArray) {
    for (row in 0 until AmbientGlowRows) {
        val top = row * height / AmbientGlowRows
        val bottom = max(top + 1, (row + 1) * height / AmbientGlowRows)
        for (column in 0 until AmbientGlowColumns) {
            val left = column * width / AmbientGlowColumns
            val right = max(left + 1, (column + 1) * width / AmbientGlowColumns)
            var red = 0f
            var green = 0f
            var blue = 0f
            for (y in top until bottom) {
                for (x in left until right) {
                    val pixel = pixels[y * width + x]
                    red += ambientSrgbToLinear[(pixel shr 16) and 0xFF]
                    green += ambientSrgbToLinear[(pixel shr 8) and 0xFF]
                    blue += ambientSrgbToLinear[pixel and 0xFF]
                }
            }
            val count = (bottom - top) * (right - left).toFloat()
            val index = (row * AmbientGlowColumns + column) * 3
            out[index] = red / count
            out[index + 1] = green / count
            out[index + 2] = blue / count
        }
    }
}

internal fun blurAmbientGrid(grid: FloatArray, scratch: FloatArray) {
    repeat(AmbientGlowBlurPasses) {
        blurAmbientGridOnce(grid, scratch, horizontal = true)
        blurAmbientGridOnce(scratch, grid, horizontal = false)
    }
}

private fun blurAmbientGridOnce(source: FloatArray, out: FloatArray, horizontal: Boolean) {
    val span = 2 * AmbientGlowBlurRadius + 1
    for (row in 0 until AmbientGlowRows) {
        for (column in 0 until AmbientGlowColumns) {
            for (channel in 0..2) {
                var sum = 0f
                for (offset in -AmbientGlowBlurRadius..AmbientGlowBlurRadius) {
                    val r = if (horizontal) row else (row + offset).coerceIn(0, AmbientGlowRows - 1)
                    val c = if (horizontal) (column + offset).coerceIn(0, AmbientGlowColumns - 1) else column
                    sum += source[(r * AmbientGlowColumns + c) * 3 + channel]
                }
                out[(row * AmbientGlowColumns + column) * 3 + channel] = sum / span
            }
        }
    }
}

internal fun boostAmbientChroma(grid: FloatArray) {
    for (index in grid.indices step 3) {
        val luma = 0.2126f * grid[index] + 0.7152f * grid[index + 1] + 0.0722f * grid[index + 2]
        for (channel in 0..2) {
            grid[index + channel] =
                (luma + (grid[index + channel] - luma) * AmbientGlowChromaBoost).coerceIn(0f, 1f)
        }
    }
}

internal fun writeAmbientGlowPixels(grid: FloatArray, argb: IntArray) {
    for (cell in argb.indices) {
        val index = cell * 3
        val red = ambientLinearToSrgbByte(grid[index] * AmbientGlowGain)
        val green = ambientLinearToSrgbByte(grid[index + 1] * AmbientGlowGain)
        val blue = ambientLinearToSrgbByte(grid[index + 2] * AmbientGlowGain)
        argb[cell] = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
    }
}

private fun ambientLinearToSrgbByte(linear: Float): Int {
    val srgb = if (linear <= 0.0031308f) {
        linear * 12.92f
    } else {
        1.055f * linear.pow(1f / 2.4f) - 0.055f
    }
    return (srgb * 255f + 0.5f).toInt().coerceIn(0, 255)
}
