package com.example.aichat.ui.main

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64
import kotlin.math.max

// Space between the pictures of one message, and between the pictures and the text bubble below them.
private val SentImagesGap = 8.dp

// The largest box a picture may take in a message. A picture keeps its proportions and is scaled down to fit the box.
private val SentImageMaxWidth = 300.dp
private val SentImageMaxHeight = 600.dp

// Pictures are decoded no larger than this on their longer side. It is more than the bubble shows at screen density.
private const val SentImageDecodeSize = 1024

private const val MaxCachedSentImageKilobytes = 16 * 1024

private const val Base64Marker = ";base64,"

private val SentImageCache = object : LruCache<String, ImageBitmap>(MaxCachedSentImageKilobytes) {
    override fun sizeOf(key: String, value: ImageBitmap): Int =
        ((value.width.toLong() * value.height * 4) / 1024).toInt().coerceAtLeast(1)
}

/**
 * The pictures sent with a user message, one above the other, aligned to the end like the message's bubble. Each is
 * given as a base64 data URL, decoded in the background and drawn at its own proportions.
 */
@Composable
internal fun SentImages(dataUrls: List<String>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(SentImagesGap),
    ) {
        dataUrls.forEach { SentImage(it) }
    }
}

/**
 * One picture, fitted within [SentImageMaxWidth] by [SentImageMaxHeight]. It is an empty tile while it is decoded, and it
 * stays an empty tile when the data cannot be decoded.
 */
@Composable
private fun SentImage(dataUrl: String) {
    val bitmap by produceState<ImageBitmap?>(initialValue = SentImageCache[dataUrl], dataUrl) {
        value = SentImageCache[dataUrl] ?: withContext(Dispatchers.Default) {
            decodeSentImage(dataUrl)?.also { SentImageCache.put(dataUrl, it) }
        }
    }
    val shape = MaterialTheme.shapes.medium
    val image = bitmap
    if (image == null) {
        Box(
            modifier = Modifier
                .size(SentImageMaxWidth)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
    } else {
        val (width, height) = fittedSize(image.width, image.height, SentImageMaxWidth, SentImageMaxHeight)
        Image(
            bitmap = image,
            contentDescription = stringResource(R.string.sent_image_description),
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.size(width, height).clip(shape),
        )
    }
}

/**
 * Decodes [dataUrl] into the cache, so the first frame already shows the picture. Previews call it before they compose,
 * as they cannot wait for the background decode that [SentImage] starts.
 */
internal fun prewarmSentImage(dataUrl: String) {
    if (SentImageCache[dataUrl] != null) return
    decodeSentImage(dataUrl)?.let { SentImageCache.put(dataUrl, it) }
}

/**
 * The size of a picture of [pixelWidth] by [pixelHeight] that fits within [maxWidth] and [maxHeight] and keeps its
 * proportions. A picture is limited by whichever of the two it reaches first.
 */
internal fun fittedSize(pixelWidth: Int, pixelHeight: Int, maxWidth: Dp, maxHeight: Dp): Pair<Dp, Dp> {
    if (pixelWidth <= 0 || pixelHeight <= 0) return maxWidth to maxHeight
    val aspect = pixelWidth.toFloat() / pixelHeight
    val height = minOf(maxHeight, maxWidth / aspect)
    return height * aspect to height
}

/**
 * Decodes the picture in [dataUrl], downsampled so its longer side stays near [SentImageDecodeSize]. Call it off the
 * main thread. Returns null when the URL has no base64 payload or the payload is not an image the platform can read.
 */
private fun decodeSentImage(dataUrl: String): ImageBitmap? {
    val payload = dataUrl.substringAfter(Base64Marker, missingDelimiterValue = "")
    val bytes = runCatching { Base64.getMimeDecoder().decode(payload) }.getOrNull() ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val longestSide = max(bounds.outWidth, bounds.outHeight)
    var sampleSize = 1
    while (longestSide / (sampleSize * 2) >= SentImageDecodeSize) sampleSize *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}
