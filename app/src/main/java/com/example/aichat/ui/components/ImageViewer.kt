package com.example.aichat.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.aichat.R

internal const val ImageViewerScrimTag = "ImageViewerScrim"

// Space between the close button and the edges of the screen, inside the system bars.
private val ImageViewerButtonInset = 16.dp

// Space between the picture and the edges of the viewer, so it never reaches them.
internal val ImageViewerPictureInset = 16.dp

/**
 * A picture shown over the whole window on a dark backdrop, fitted to the window at its own proportions. The close
 * button sits at the top start. The viewer closes on the close button, a tap on the backdrop, or back.
 */
@Composable
fun ImageViewer(
    image: ImageBitmap,
    contentDescription: String,
    onDismissRequest: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ImageViewerContent(image, contentDescription, onCloseClick = onDismissRequest)
    }
}

/**
 * The viewer's screen: [image] fitted to the window, over a backdrop that closes the viewer when tapped, with the close
 * button at the top start. It holds no state, so previews and screenshot tests can show it.
 */
@Composable
internal fun ImageViewerContent(
    image: ImageBitmap,
    contentDescription: String,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag(ImageViewerScrimTag)
            .background(MaterialTheme.colorScheme.scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onCloseClick,
            ),
    ) {
        Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Box(modifier = Modifier.fillMaxSize().padding(ImageViewerPictureInset)) {
                Image(
                    bitmap = image,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            IconButton(
                onClick = onCloseClick,
                modifier = Modifier.align(Alignment.TopStart).padding(ImageViewerButtonInset),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.close),
                )
            }
        }
    }
}
