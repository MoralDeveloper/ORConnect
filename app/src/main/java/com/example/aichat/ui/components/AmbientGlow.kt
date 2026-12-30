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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

// The bezel falls off to this share of the scrim's opacity at the screen edge, with a knee halfway in.
private const val AmbientEdgeAlpha = 0.82f
private const val AmbientEdgeKnee = 0.30f
private const val AmbientEdgeMaskResolution = 128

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
    val grid = FloatArray(cells * 3)
    sampleAmbientGrid(pixels, width, height, grid)
    blurAmbientGrid(grid, FloatArray(grid.size))
    boostAmbientChroma(grid)

    val argb = IntArray(cells)
    writeAmbientGlowPixels(grid, argb)
    return Bitmap.createBitmap(argb, AmbientGlowColumns, AmbientGlowRows, Bitmap.Config.ARGB_8888).asImageBitmap()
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

internal fun DrawScope.drawCroppedAmbientGlow(glow: ImageBitmap, alpha: Float) {
    val destination = IntSize(size.width.roundToInt(), size.height.roundToInt())
    if (destination.width <= 0 || destination.height <= 0 || alpha <= 0f) return
    val (offset, source) = ambientCenterCrop(glow.width, glow.height, destination.width, destination.height)
    drawImage(
        image = glow,
        srcOffset = offset,
        srcSize = source,
        dstSize = destination,
        alpha = alpha.coerceIn(0f, 1f),
        filterQuality = FilterQuality.Low,
    )
}

internal fun ambientCenterCrop(
    sourceWidth: Int,
    sourceHeight: Int,
    destinationWidth: Int,
    destinationHeight: Int,
): Pair<IntOffset, IntSize> {
    require(sourceWidth > 0 && sourceHeight > 0 && destinationWidth > 0 && destinationHeight > 0)
    val sourceAspect = sourceWidth / sourceHeight.toFloat()
    val destinationAspect = destinationWidth / destinationHeight.toFloat()
    return if (sourceAspect > destinationAspect) {
        val width = (sourceHeight * destinationAspect).roundToInt().coerceIn(1, sourceWidth)
        IntOffset((sourceWidth - width) / 2, 0) to IntSize(width, sourceHeight)
    } else {
        val height = (sourceWidth / destinationAspect).roundToInt().coerceIn(1, sourceHeight)
        IntOffset(0, (sourceHeight - height) / 2) to IntSize(sourceWidth, height)
    }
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
    val key = AmbientEdgeMaskKey(size.width, size.height, picture, color.toArgb())
    drawCachedAmbientEdgeMask(createAmbientEdgeMask(key), key, alpha)
}

internal class AmbientEdgeMask {
    private var key: AmbientEdgeMaskKey? = null
    private var mask: ImageBitmap? = null

    fun draw(drawScope: DrawScope, picture: Rect, color: Color, alpha: Float) {
        if (drawScope.size.width <= 0f || drawScope.size.height <= 0f || alpha <= 0f) return
        val nextKey = AmbientEdgeMaskKey(drawScope.size.width, drawScope.size.height, picture, color.toArgb())
        val cached = mask
        val bitmap = if (key == nextKey && cached != null) {
            cached
        } else {
            createAmbientEdgeMask(nextKey).also {
                key = nextKey
                mask = it
            }
        }
        with(drawScope) { drawCachedAmbientEdgeMask(bitmap, nextKey, alpha) }
    }
}

private data class AmbientEdgeMaskKey(
    val areaWidth: Float,
    val areaHeight: Float,
    val picture: Rect,
    val color: Int,
)

private fun createAmbientEdgeMask(key: AmbientEdgeMaskKey): ImageBitmap {
    val maskScale = minOf(1f, AmbientEdgeMaskResolution / max(key.areaWidth, key.areaHeight))
    val maskWidth = (key.areaWidth * maskScale).roundToInt().coerceIn(1, AmbientEdgeMaskResolution)
    val maskHeight = (key.areaHeight * maskScale).roundToInt().coerceIn(1, AmbientEdgeMaskResolution)
    val argb = key.color
    val rgb = argb and 0x00FFFFFF
    val colorAlpha = (argb ushr 24) / 255f
    val pixels = IntArray(maskWidth * maskHeight) { index ->
        val x = (index % maskWidth + 0.5f) * key.areaWidth / maskWidth
        val y = (index / maskWidth + 0.5f) * key.areaHeight / maskHeight
        val pixelAlpha = (
            ambientEdgeFalloffAlpha(x, y, key.areaWidth, key.areaHeight, key.picture) *
                colorAlpha *
                255f
            ).roundToInt().coerceIn(0, 255)
        (pixelAlpha shl 24) or rgb
    }
    return Bitmap.createBitmap(pixels, maskWidth, maskHeight, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun DrawScope.drawCachedAmbientEdgeMask(mask: ImageBitmap, key: AmbientEdgeMaskKey, alpha: Float) {
    drawImage(
        image = mask,
        dstSize = IntSize(key.areaWidth.roundToInt(), key.areaHeight.roundToInt()),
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
