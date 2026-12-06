package com.example.aichat.ui.reply

import android.graphics.BitmapFactory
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64

/**
 * An image the model generated, drawn at the width of the reply and at its own proportions. The image is decoded in the
 * background, so the reply does not stall. With [immediate], it is decoded on the calling thread, for previews and
 * screenshots, which capture the finished image. Nothing is drawn when the image cannot be decoded.
 */
@Composable
internal fun ReplyImage(image: GeneratedImage, modifier: Modifier = Modifier, immediate: Boolean = false) {
    val bitmap: ImageBitmap? = if (immediate) {
        remember(image.url) { decodeGeneratedImage(image) }
    } else {
        produceState<ImageBitmap?>(initialValue = null, image.url) {
            value = withContext(Dispatchers.Default) { decodeGeneratedImage(image) }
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

/** Decodes the base64 payload of [image], or returns null when the payload is not an image the platform can read. */
private fun decodeGeneratedImage(image: GeneratedImage): ImageBitmap? {
    val payload = image.base64Payload() ?: return null
    val bytes = runCatching { Base64.getMimeDecoder().decode(payload) }.getOrNull() ?: return null
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}
