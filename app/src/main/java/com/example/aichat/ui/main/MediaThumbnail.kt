package com.example.aichat.ui.main

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.chat.loadMediaPreview
import com.example.aichat.ui.components.ImageViewer
import com.example.aichat.ui.components.decodeDownsampledImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val MediaThumbnailTestTag = "MediaThumbnail"

/**
 * A preview of a picked image or video, cropped to fill [modifier]. It shows an empty tile until the preview is
 * loaded, and keeps the empty tile when the item cannot be read. The remove button at the end of the tile calls
 * [onRemove].
 */
@Composable
internal fun MediaThumbnail(uri: Uri, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val preview by produceState<LoadedMediaPreview?>(initialValue = null, uri) {
        value = loadPreview(context, uri)
    }
    var viewing by rememberSaveable(uri) { mutableStateOf(false) }
    val loaded = preview
    MediaThumbnailContent(
        preview = loaded?.bitmap,
        isImage = loaded?.isImage == true,
        onRemove = onRemove,
        onPreviewClick = { viewing = true },
        modifier = modifier,
    )
    if (viewing && loaded?.isImage == true) {
        ImageViewer(
            image = loaded.bitmap,
            contentDescription = stringResource(R.string.selected_media),
            onDismissRequest = { viewing = false },
        )
    }
}

@Composable
internal fun MediaThumbnailContent(
    preview: ImageBitmap?,
    isImage: Boolean,
    onRemove: () -> Unit,
    onPreviewClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .testTag(MediaThumbnailTestTag),
        contentAlignment = Alignment.Center,
    ) {
        preview?.let {
            Image(
                bitmap = it,
                contentDescription = stringResource(R.string.selected_media),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(
                    if (isImage) {
                        Modifier.clickable(
                            onClickLabel = stringResource(R.string.view_image),
                            onClick = onPreviewClick,
                        )
                    } else {
                        Modifier
                    },
                ),
            )
        }
        // The tile has a fixed size, so maxHeight is its height. The remove button is half of that, and its icon keeps
        // the default ratio of icon to button.
        val buttonSize = maxHeight / 2
        FilledTonalIconButton(
            onClick = onRemove,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(buttonSize),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.remove_media),
                modifier = Modifier.size(buttonSize * 0.6f),
            )
        }
    }
}

private data class LoadedMediaPreview(val bitmap: ImageBitmap, val isImage: Boolean)

/** Loads a preview of the picked item on a background thread. Returns null when it cannot be read. */
private suspend fun loadPreview(context: Context, uri: Uri): LoadedMediaPreview? = withContext(Dispatchers.IO) {
    try {
        val isImage = context.contentResolver.getType(uri)?.startsWith("image/") == true
        val decoded = if (isImage) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { decodeDownsampledImage(it.readBytes()) }
            }.getOrNull()
        } else {
            null
        }
        val bitmap = decoded ?: context.contentResolver.loadMediaPreview(uri)?.asImageBitmap()
        bitmap?.let { LoadedMediaPreview(it, isImage) }
    } catch (error: Exception) {
        null
    }
}
