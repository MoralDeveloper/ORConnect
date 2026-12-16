package com.example.aichat.ui.main

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.chat.loadMediaPreview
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
    val preview by produceState<ImageBitmap?>(initialValue = null, uri) {
        value = loadPreview(context, uri)
    }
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
                modifier = Modifier.fillMaxSize(),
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

/** Loads a preview of the picked item on a background thread. Returns null when it cannot be read. */
private suspend fun loadPreview(context: Context, uri: Uri): ImageBitmap? = withContext(Dispatchers.IO) {
    context.contentResolver.loadMediaPreview(uri)?.asImageBitmap()
}
