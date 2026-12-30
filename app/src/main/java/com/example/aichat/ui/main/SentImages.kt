package com.example.aichat.ui.main

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.PictureSize
import com.example.aichat.data.chat.loadVideoPreview
import com.example.aichat.ui.components.ImageViewer
import com.example.aichat.ui.components.VideoViewer
import com.example.aichat.ui.components.decodeDownsampledImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The attachments of the chat on screen, which the pictures and video previews of its messages are read from. */
internal val LocalChatAttachments = staticCompositionLocalOf<ChatAttachments?> { null }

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

private val SentImageCache = object : LruCache<String, ImageBitmap>(MaxCachedSentImageKilobytes) {
    override fun sizeOf(key: String, value: ImageBitmap): Int =
        ((value.width.toLong() * value.height * 4) / 1024).toInt().coerceAtLeast(1)
}

/**
 * The pictures sent with a user message, one above the other, aligned to the end like the message's bubble. Each is
 * given by its reference in the chat's attachments, read and decoded in the background and drawn at its own
 * proportions. [sizes] are the pictures' sizes in pixels, in the same order, when they were recorded.
 */
@Composable
internal fun SentImages(
    references: List<String>,
    sizes: List<PictureSize?> = emptyList(),
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(SentImagesGap),
    ) {
        references.forEachIndexed { index, reference -> SentImage(reference, sizes.getOrNull(index)) }
    }
}

/**
 * One picture, fitted within [SentImageMaxWidth] by [SentImageMaxHeight]. While it is decoded, an empty tile of its
 * final size is drawn when [size] is known, so the message keeps its height. The tile stays when the data cannot be
 * decoded.
 */
@Composable
private fun SentImage(reference: String, size: PictureSize?) {
    val attachments = LocalChatAttachments.current
    val bitmap by produceState<ImageBitmap?>(initialValue = SentImageCache[reference], reference, attachments) {
        value = SentImageCache[reference] ?: withContext(Dispatchers.Default) {
            decodeSentImageFile(attachments, reference)
        }
    }
    val shape = MaterialTheme.shapes.medium
    var viewing by rememberSaveable { mutableStateOf(false) }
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
        val description = stringResource(R.string.sent_image_description)
        Image(
            bitmap = image,
            contentDescription = description,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .size(width, height)
                .clip(shape)
                .clickable(onClickLabel = stringResource(R.string.view_image)) { viewing = true },
        )
        if (viewing) {
            ImageViewer(image, description, onDismissRequest = { viewing = false })
        }
    }
}

/**
 * A video shown by its [preview], the reference of the thumbnail the input showed for it, with a play button over it.
 * The preview is drawn at its own proportions like a picture. While it is decoded, an empty tile is drawn: of the
 * preview's final size when [size] is known, and otherwise 16:9. The tile stays when there is no preview or it cannot
 * be decoded.
 */
@Composable
internal fun SentVideo(
    reference: String,
    preview: String?,
    size: PictureSize?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    fillAvailableWidth: Boolean = false,
) {
    val attachments = LocalChatAttachments.current
    val videoUri = attachments?.playableUri(reference)
    val context = LocalContext.current
    val frameReference = preview ?: reference
    val frame by produceState<ImageBitmap?>(
        initialValue = SentImageCache[frameReference],
        frameReference,
        preview,
        attachments,
        videoUri,
    ) {
        value = SentImageCache[frameReference] ?: if (preview != null) {
            withContext(Dispatchers.Default) {
                decodeSentImageFile(attachments, preview)
            }
        } else {
            withContext(Dispatchers.IO) {
                videoUri?.let {
                    runCatching {
                        context.contentResolver.loadVideoPreview(it)?.asImageBitmap()?.also { frame ->
                            SentImageCache.put(reference, frame)
                        }
                    }.getOrNull()
                }
            }
        }
    }
    val image = frame
    val description = contentDescription ?: stringResource(R.string.sent_video_description)
    var viewing by rememberSaveable(reference) { mutableStateOf(false) }
    BoxWithConstraints(modifier = modifier) {
        val availableWidth = if (fillAvailableWidth) maxWidth else SentImageMaxWidth
        val availableHeight = if (fillAvailableWidth) Dp.Infinity else SentImageMaxHeight
        val (width, height) = when {
            image != null -> fittedSize(image.width, image.height, availableWidth, availableHeight)
            size != null -> fittedSize(size.width, size.height, availableWidth, availableHeight)
            fillAvailableWidth -> availableWidth to availableWidth * (9f / 16f)
            else -> SentImageMaxWidth to SentVideoPlaceholderHeight
        }
        Box(
            modifier = Modifier
                .size(width, height)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .semantics { this.contentDescription = description }
                .then(
                    if (videoUri != null) {
                        Modifier.clickable(onClickLabel = stringResource(R.string.view_video)) { viewing = true }
                    } else {
                        Modifier
                    },
                ),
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
    if (viewing && videoUri != null) {
        VideoViewer(
            uri = videoUri,
            mimeType = attachments.labelOf(reference),
            preview = image,
            contentDescription = description,
            onDismissRequest = { viewing = false },
        )
    }
}

/**
 * Decodes the picture of [bytes] into the cache under [reference], so the first frame already shows the picture, and
 * returns the decoded picture. Previews call it before they compose, as they cannot wait for the background decode that
 * [SentImage] starts. Null when the picture cannot be decoded.
 */
internal fun prewarmSentImage(reference: String, bytes: ByteArray): ImageBitmap? {
    SentImageCache[reference]?.let { return it }
    val decoded = decodeDownsampledImage(bytes) ?: return null
    SentImageCache.put(reference, decoded)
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

/** The decoded picture for [reference] if it is cached, or null. */
internal fun cachedSentImage(reference: String): ImageBitmap? = SentImageCache[reference]

/**
 * The picture in the file [reference] of [attachments], decoded into the cache, or null when there are no attachments,
 * the file is missing, or it is not an image the platform can read. Call it off the main thread.
 */
private fun decodeSentImageFile(attachments: ChatAttachments?, reference: String): ImageBitmap? {
    SentImageCache[reference]?.let { return it }
    val bytes = attachments?.read(reference) ?: return null
    return prewarmSentImage(reference, bytes)
}
