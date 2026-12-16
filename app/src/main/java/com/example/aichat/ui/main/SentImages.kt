package com.example.aichat.ui.main

import android.graphics.Bitmap
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.chat.PictureSize
import com.example.aichat.data.chat.isVideoDataUrl
import com.example.aichat.ui.components.MaxDecodedImageSide
import com.example.aichat.ui.components.decodeDownsampledImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64
import kotlin.math.roundToInt

// Space between the pictures of one message, and between the pictures and the text bubble below them.
private val SentImagesGap = 8.dp

// The largest box a picture may take in a message. A picture keeps its proportions and is scaled down to fit the box.
private val SentImageMaxWidth = 300.dp
private val SentImageMaxHeight = 600.dp

// A video tile whose frame is not decoded yet is 16:9, the usual shape of a video, at the width of a picture.
private val SentVideoPlaceholderHeight = 169.dp

// The play button drawn over a video's frame, and the icon inside it.
private val SentVideoButtonSize = 56.dp
private val SentVideoIconSize = 32.dp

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
 * A video sent with a user message, drawn as its first frame of the same proportions as a picture, with a play button
 * over it. While the frame is decoded, an empty tile is drawn: of the frame's final size when [size] is known, and
 * otherwise 16:9. The tile stays when no frame can be read.
 */
@Composable
internal fun SentVideo(dataUrl: String, size: PictureSize?, modifier: Modifier = Modifier) {
    val frame by produceState<ImageBitmap?>(initialValue = SentImageCache[dataUrl], dataUrl) {
        value = SentImageCache[dataUrl] ?: withContext(Dispatchers.Default) {
            decodeVideoFrame(dataUrl)?.also { SentImageCache.put(dataUrl, it) }
        }
    }
    val image = frame
    val description = stringResource(R.string.sent_video_description)
    val (width, height) = when {
        image != null -> fittedSize(image.width, image.height, SentImageMaxWidth, SentImageMaxHeight)
        size != null -> fittedSize(size.width, size.height, SentImageMaxWidth, SentImageMaxHeight)
        else -> SentImageMaxWidth to SentVideoPlaceholderHeight
    }
    Box(
        modifier = modifier
            .size(width, height)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(SentVideoButtonSize),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_play_arrow),
                contentDescription = null,
                modifier = Modifier.padding((SentVideoButtonSize - SentVideoIconSize) / 2).size(SentVideoIconSize),
            )
        }
    }
}

/**
 * Decodes [dataUrl] into the cache, so the first frame already shows the picture, and returns the decoded picture.
 * Previews call it before they compose, as they cannot wait for the background decode that [SentImage] starts. Null
 * when the picture cannot be decoded.
 */
internal fun prewarmSentImage(dataUrl: String): ImageBitmap? = prewarmDecoded(dataUrl, ::decodeSentImage)

/**
 * Decodes the media in [dataUrl] into the cache, as [prewarmSentImage] does for a picture: a video gives its first frame.
 * Call it off the main thread, as a video is decoded in full. Null when it cannot be decoded.
 */
internal fun prewarmSentMedia(dataUrl: String): ImageBitmap? =
    prewarmDecoded(dataUrl, if (isVideoDataUrl(dataUrl)) ::decodeVideoFrame else ::decodeSentImage)

/** Puts [frame] in the cache for [dataUrl], so a preview of a video can show a frame without decoding the video. */
internal fun cacheSentFrame(dataUrl: String, frame: ImageBitmap) = SentImageCache.put(dataUrl, frame)

private fun prewarmDecoded(dataUrl: String, decode: (String) -> ImageBitmap?): ImageBitmap? {
    SentImageCache[dataUrl]?.let { return it }
    val decoded = decode(dataUrl) ?: return null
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
    val bytes = base64Payload(dataUrl) ?: return null
    return decodeDownsampledImage(bytes)
}

/**
 * The first frame of the video in [dataUrl], downsampled like a picture. The video is read from memory, so no file is
 * written. Call it off the main thread. Returns null when the URL has no base64 payload or the platform cannot read a
 * frame of it.
 */
private fun decodeVideoFrame(dataUrl: String): ImageBitmap? {
    val bytes = base64Payload(dataUrl) ?: return null
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(ByteArrayMediaDataSource(bytes))
        val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
        downsampleBitmap(frame, MaxDecodedImageSide).asImageBitmap()
    } catch (error: RuntimeException) {
        // The platform throws for data it cannot parse as a video.
        null
    } finally {
        retriever.release()
    }
}

/** The bytes of the base64 payload of [dataUrl], or null when it has none or the payload is not valid base64. */
private fun base64Payload(dataUrl: String): ByteArray? {
    val payload = dataUrl.substringAfter(Base64Marker, missingDelimiterValue = "")
    return runCatching { Base64.getMimeDecoder().decode(payload) }.getOrNull()
}

/**
 * [bitmap] scaled so its longer side is at most [maxSide] pixels. [bitmap] is recycled when a smaller copy replaces it.
 */
private fun downsampleBitmap(bitmap: Bitmap, maxSide: Int): Bitmap {
    val longestSide = maxOf(bitmap.width, bitmap.height)
    if (longestSide <= maxSide) return bitmap
    val scale = maxSide.toFloat() / longestSide
    val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
    val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
    bitmap.recycle()
    return scaled
}

/** Serves an in-memory video to [MediaMetadataRetriever], which reads it by position. */
internal class ByteArrayMediaDataSource(private val bytes: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= bytes.size) return -1
        val count = minOf(size, bytes.size - position.toInt())
        System.arraycopy(bytes, position.toInt(), buffer, offset, count)
        return count
    }

    override fun getSize(): Long = bytes.size.toLong()

    override fun close() {}
}
