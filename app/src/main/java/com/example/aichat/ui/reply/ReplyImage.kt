package com.example.aichat.ui.reply

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.components.ImageViewer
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
 * background, so the reply does not stall. While it decodes, a tile of the height it will have is drawn, when the block
 * records its size. With [immediate], it is decoded on the calling thread, for previews and screenshots, which capture
 * the finished image. Decoded bitmaps are cached so scrolling keeps their height. Nothing is drawn when the image
 * cannot be decoded and its size is not known.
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
    val shape = MaterialTheme.shapes.medium
    val ratio = image.aspectRatio
    var viewing by rememberSaveable { mutableStateOf(false) }
    if (bitmap != null) {
        val description = stringResource(R.string.generated_image_description)
        Image(
            bitmap = bitmap,
            contentDescription = description,
            contentScale = ContentScale.FillWidth,
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .clip(shape)
                .clickable(onClickLabel = stringResource(R.string.view_image)) { viewing = true },
        )
        if (viewing) {
            ImageViewer(bitmap, description, onDismissRequest = { viewing = false })
        }
    } else if (ratio != null) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .aspectRatio(ratio)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
    }
}

/**
 * Decodes [image] into the cache, so its first frame is an immediate cache hit, and returns the decoded picture. Call
 * it off the main thread. An image that cannot be decoded is not cached, and it returns null.
 */
internal fun prewarmGeneratedImage(image: GeneratedImage): ImageBitmap? {
    ImageBitmapCache[image.url]?.let { return it }
    val decoded = decodeGeneratedImage(image) ?: return null
    ImageBitmapCache.put(image.url, decoded)
    return decoded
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
