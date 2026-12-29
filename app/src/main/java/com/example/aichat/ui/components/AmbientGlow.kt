package com.example.aichat.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

// The glow is a small grid of colour cells. It is stretched over the window, so the colours blur into each other.
private const val AmbientGlowColumns = 32
private const val AmbientGlowRows = 18
private const val AmbientGlowBlurRadius = 2
private const val AmbientGlowBlurPasses = 3

// Blurring and dimming grey the colours, so they are lifted a little. Grey stays grey and brightness is kept.
private const val AmbientGlowChromaBoost = 1.15f

// Dims the glow in linear light so it sits behind the picture instead of competing with it.
private const val AmbientGlowGain = 0.28f

// The bezel falls off to this share of the scrim's opacity at the screen edge, with a knee halfway in.
private const val AmbientEdgeAlpha = 0.82f
private const val AmbientEdgeKnee = 0.30f
private const val AmbientEdgeMaskResolution = 128

private val srgbToLinear = FloatArray(256) { value ->
    val c = value / 255f
    if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
}

/**
 * The colours of [picture] as a blurred glow of [AmbientGlowColumns] by [AmbientGlowRows] cells. Each cell is the
 * average of the picture pixels it covers, in linear light, then the cells are blurred and their chroma boosted.
 * It runs on the caller's thread, so call it off the main thread.
 */
internal fun ambientGlow(picture: ImageBitmap): ImageBitmap {
    val source = picture.asAndroidBitmap()
    val width = source.width
    val height = source.height
    val pixels = IntArray(width * height).also { source.getPixels(it, 0, width, 0, 0, width, height) }

    val cells = AmbientGlowColumns * AmbientGlowRows
    var grid = FloatArray(cells * 3)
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
                    red += srgbToLinear[(pixel shr 16) and 0xFF]
                    green += srgbToLinear[(pixel shr 8) and 0xFF]
                    blue += srgbToLinear[pixel and 0xFF]
                }
            }
            val count = (bottom - top) * (right - left).toFloat()
            val index = (row * AmbientGlowColumns + column) * 3
            grid[index] = red / count
            grid[index + 1] = green / count
            grid[index + 2] = blue / count
        }
    }

    repeat(AmbientGlowBlurPasses) {
        grid = blurOnce(grid, horizontal = true)
        grid = blurOnce(grid, horizontal = false)
    }
    boostChroma(grid)

    val argb = IntArray(cells) { cell ->
        val index = cell * 3
        val red = linearToSrgbByte(grid[index] * AmbientGlowGain)
        val green = linearToSrgbByte(grid[index + 1] * AmbientGlowGain)
        val blue = linearToSrgbByte(grid[index + 2] * AmbientGlowGain)
        (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
    }
    return Bitmap.createBitmap(argb, AmbientGlowColumns, AmbientGlowRows, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Averages each cell with its neighbours along one axis, clamping at the edges of the grid. */
private fun blurOnce(source: FloatArray, horizontal: Boolean): FloatArray {
    val out = FloatArray(source.size)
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
    return out
}

/** Pushes each cell's colour away from its own brightness, so the hue stands out, and keeps it in range. */
private fun boostChroma(grid: FloatArray) {
    for (index in grid.indices step 3) {
        val luma = 0.2126f * grid[index] + 0.7152f * grid[index + 1] + 0.0722f * grid[index + 2]
        for (channel in 0..2) {
            grid[index + channel] = (luma + (grid[index + channel] - luma) * AmbientGlowChromaBoost).coerceIn(0f, 1f)
        }
    }
}

private fun linearToSrgbByte(linear: Float): Int {
    val srgb = if (linear <= 0.0031308f) linear * 12.92f else 1.055f * linear.pow(1f / 2.4f) - 0.055f
    return (srgb * 255f + 0.5f).toInt().coerceIn(0, 255)
}

/**
 * The glow of [picture], computed off the main thread once per picture. It is null until the glow is ready.
 */
@Composable
internal fun rememberAmbientGlow(picture: ImageBitmap): ImageBitmap? {
    val glow by produceState<ImageBitmap?>(initialValue = null, picture) {
        value = withContext(Dispatchers.Default) { ambientGlow(picture) }
    }
    return glow
}

/**
 * Draws [glow] stretched over the whole area at [alpha], without cropping its edge colours.
 */
internal fun DrawScope.drawAmbientGlow(glow: ImageBitmap, alpha: Float) {
    drawImage(
        image = glow,
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Low,
    )
}

/** The part of [area] that a picture of [aspect] (width over height) takes when fitted and centred in it. */
internal fun fittedRect(area: Rect, aspect: Float): Rect {
    val width = minOf(area.width, area.height * aspect)
    val height = width / aspect
    val left = area.left + (area.width - width) / 2f
    val top = area.top + (area.height - height) / 2f
    return Rect(left, top, left + width, top + height)
}

/**
 * Fades [color] in outside [picture] with one continuous distance field, without compositing adjacent side masks.
 */
internal fun DrawScope.drawAmbientEdgeFalloff(picture: Rect, color: Color, alpha: Float) {
    if (size.width <= 0f || size.height <= 0f || alpha <= 0f) return

    val maskScale = minOf(1f, AmbientEdgeMaskResolution / max(size.width, size.height))
    val maskWidth = (size.width * maskScale).roundToInt().coerceIn(1, AmbientEdgeMaskResolution)
    val maskHeight = (size.height * maskScale).roundToInt().coerceIn(1, AmbientEdgeMaskResolution)
    val argb = color.toArgb()
    val rgb = argb and 0x00FFFFFF
    val colorAlpha = (argb ushr 24) / 255f
    val pixels = IntArray(maskWidth * maskHeight) { index ->
        val x = (index % maskWidth + 0.5f) * size.width / maskWidth
        val y = (index / maskWidth + 0.5f) * size.height / maskHeight
        val pixelAlpha = (ambientEdgeFalloffAlpha(x, y, size.width, size.height, picture) * colorAlpha * 255f)
            .roundToInt()
            .coerceIn(0, 255)
        (pixelAlpha shl 24) or rgb
    }
    val mask = Bitmap.createBitmap(pixels, maskWidth, maskHeight, Bitmap.Config.ARGB_8888).asImageBitmap()
    drawImage(
        image = mask,
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        alpha = alpha.coerceIn(0f, 1f),
        filterQuality = FilterQuality.High,
    )
}

internal fun ambientEdgeFalloffAlpha(
    x: Float,
    y: Float,
    areaWidth: Float,
    areaHeight: Float,
    picture: Rect,
): Float {
    val horizontal = normalizedOutsideDistance(
        value = x,
        start = picture.left,
        end = picture.right,
        lowerDepth = picture.left,
        upperDepth = areaWidth - picture.right,
    )
    val vertical = normalizedOutsideDistance(
        value = y,
        start = picture.top,
        end = picture.bottom,
        lowerDepth = picture.top,
        upperDepth = areaHeight - picture.bottom,
    )
    val distance = sqrt(horizontal * horizontal + vertical * vertical)
    val knee = 1f - AmbientEdgeKnee
    val fraction = when {
        distance <= 0f -> 0f
        distance < knee -> 0.5f * distance / knee
        distance < 1f -> 0.5f + 0.5f * (distance - knee) / AmbientEdgeKnee
        else -> 1f
    }
    return AmbientEdgeAlpha * fraction
}

private fun normalizedOutsideDistance(
    value: Float,
    start: Float,
    end: Float,
    lowerDepth: Float,
    upperDepth: Float,
): Float = when {
    value < start -> (start - value) / lowerDepth.coerceAtLeast(1f)
    value > end -> (value - end) / upperDepth.coerceAtLeast(1f)
    else -> 0f
}
