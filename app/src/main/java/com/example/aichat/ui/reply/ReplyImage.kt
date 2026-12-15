package com.example.aichat.ui.reply

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.components.decodeDownsampledImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64

private const val MaxCachedImageKilobytes = 16 * 1024

private val ImageBitmapCache = object : LruCache<String, ImageBitmap>(MaxCachedImageKilobytes) {
    override fun sizeOf(key: String, value: ImageBitmap): Int =
        ((value.width.toLong() * value.height * 4) / 1024).toInt().coerceAtLeast(1)
}

/**
 * An image the model generated, drawn at the width of the reply and at its own proportions. The image is decoded in the
 * background, so the reply does not stall. With [immediate], it is decoded on the calling thread, for previews and
 * screenshots, which capture the finished image. Decoded bitmaps are cached so scrolling keeps their height. Nothing
 * is drawn when the image cannot be decoded.
 */
@Composable
internal fun ReplyImage(image: GeneratedImage, modifier: Modifier = Modifier, immediate: Boolean = false) {
    val cached = ImageBitmapCache[image.url]
    val bitmap: ImageBitmap? = when {
        cached != null -> cached
        immediate -> remember(image.url) {
            decodeGeneratedImage(image)?.also { ImageBitmapCache.put(image.url, it) }
        }
        else -> produceState<ImageBitmap?>(initialValue = null, image.url) {
            val decoded = withContext(Dispatchers.Default) { decodeGeneratedImage(image) }
            if (decoded != null) ImageBitmapCache.put(image.url, decoded)
            value = decoded
        }.value
    }
    bitmap?.let {
        Image(
            bitmap = it,
            contentDescription = stringResource(R.string.generated_image_description),
            contentScale = ContentScale.FillWidth,
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .clip(MaterialTheme.shapes.medium),
        )
    }
}

/**
 * Decodes [image] into the cache, so its first frame is an immediate cache hit. Call it off the
 * main thread. An image that cannot be decoded is not cached, and [ReplyImage] draws nothing for
 * it, as before.
 */
internal fun prewarmGeneratedImage(image: GeneratedImage) {
    if (ImageBitmapCache[image.url] != null) return
    val decoded = decodeGeneratedImage(image) ?: return
    ImageBitmapCache.put(image.url, decoded)
}

/** The decoded [image] if it is cached, or null. */
internal fun cachedGeneratedImage(image: GeneratedImage): ImageBitmap? = ImageBitmapCache[image.url]

/**
 * Decodes the base64 payload of [image], downsampled to at most [MaxDecodedImageSide] on its longer side. Returns null
 * when the payload is not an image the platform can read.
 */
private fun decodeGeneratedImage(image: GeneratedImage): ImageBitmap? {
    val payload = image.base64Payload() ?: return null
    val bytes = runCatching { Base64.getMimeDecoder().decode(payload) }.getOrNull() ?: return null
    return decodeDownsampledImage(bytes)
}
