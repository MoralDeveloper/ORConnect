package com.example.aichat.ui.main

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.chat.PictureSize
import com.example.aichat.ui.components.decodeDownsampledImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64

// Space between the pictures of one message, and between the pictures and the text bubble below them.
private val SentImagesGap = 8.dp

// The largest box a picture may take in a message. A picture keeps its proportions and is scaled down to fit the box.
private val SentImageMaxWidth = 300.dp
private val SentImageMaxHeight = 600.dp

// A video tile is 16:9, the usual shape of a video, at the width of a picture.
private val SentVideoWidth = 300.dp
private val SentVideoHeight = 169.dp
private val SentVideoIconSize = 48.dp

private const val MaxCachedSentImageKilobytes = 16 * 1024

private const val Base64Marker = ";base64,"

private val SentImageCache = object : LruCache<String, ImageBitmap>(MaxCachedSentImageKilobytes) {
    override fun sizeOf(key: String, value: ImageBitmap): Int =
        ((value.width.toLong() * value.height * 4) / 1024).toInt().coerceAtLeast(1)
}

/**
 * The pictures sent with a user message, one above the other, aligned to the end like the message's bubble. Each is
 * given as a base64 data URL, decoded in the background and drawn at its own proportions. [sizes] are the pictures'
 * sizes in pixels, in the same order, when they were recorded.
 */
@Composable
internal fun SentImages(
    dataUrls: List<String>,
    sizes: List<PictureSize?> = emptyList(),
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(SentImagesGap),
    ) {
        dataUrls.forEachIndexed { index, dataUrl -> SentImage(dataUrl, sizes.getOrNull(index)) }
    }
}

/**
 * One picture, fitted within [SentImageMaxWidth] by [SentImageMaxHeight]. While it is decoded, an empty tile of its
 * final size is drawn when [size] is known, so the message keeps its height. The tile stays when the data cannot be
 * decoded.
 */
@Composable
private fun SentImage(dataUrl: String, size: PictureSize?) {
    val bitmap by produceState<ImageBitmap?>(initialValue = SentImageCache[dataUrl], dataUrl) {
        value = SentImageCache[dataUrl] ?: withContext(Dispatchers.Default) {
            decodeSentImage(dataUrl)?.also { SentImageCache.put(dataUrl, it) }
        }
    }
    val shape = MaterialTheme.shapes.medium
    val image = bitmap
    if (image == null) {
        val (width, height) = if (size != null) {
            fittedSize(size.width, size.height, SentImageMaxWidth, SentImageMaxHeight)
        } else {
            SentImageMaxWidth to SentImageMaxWidth
        }
        Box(
            modifier = Modifier
                .size(width, height)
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
 * A video sent with a user message. Its data cannot be drawn as a frame, so it is shown as a tile of the same width as
 * a picture, with a play icon.
 */
@Composable
internal fun SentVideo(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(SentVideoWidth, SentVideoHeight)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_play_arrow),
            contentDescription = stringResource(R.string.sent_video_description),
            modifier = Modifier.size(SentVideoIconSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Decodes [dataUrl] into the cache, so the first frame already shows the picture, and returns the decoded picture.
 * Previews call it before they compose, as they cannot wait for the background decode that [SentImage] starts. Null
 * when the picture cannot be decoded.
 */
internal fun prewarmSentImage(dataUrl: String): ImageBitmap? {
    SentImageCache[dataUrl]?.let { return it }
    val decoded = decodeSentImage(dataUrl) ?: return null
    SentImageCache.put(dataUrl, decoded)
    return decoded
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

/** The decoded picture for [dataUrl] if it is cached, or null. */
internal fun cachedSentImage(dataUrl: String): ImageBitmap? = SentImageCache[dataUrl]

/**
 * Decodes the picture in [dataUrl], downsampled to at most [MaxDecodedImageSide] on its longer side. Call it off the
 * main thread. Returns null when the URL has no base64 payload or the payload is not an image the platform can read.
 */
private fun decodeSentImage(dataUrl: String): ImageBitmap? {
    val payload = dataUrl.substringAfter(Base64Marker, missingDelimiterValue = "")
    val bytes = runCatching { Base64.getMimeDecoder().decode(payload) }.getOrNull() ?: return null
    return decodeDownsampledImage(bytes)
}
