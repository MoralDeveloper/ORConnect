package com.example.aichat.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
 * A picture shown over the whole window on a dark backdrop that takes its colours from the picture, fitted to the
 * window at its own proportions. The close button sits at the top start. The viewer closes on the close button, a
 * tap on the backdrop, or back.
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
        ImageViewerContent(
            image = image,
            contentDescription = contentDescription,
            glow = rememberAmbientGlow(image),
            onCloseClick = onDismissRequest,
        )
    }
}

/**
 * The viewer's screen: [image] fitted to the window, over a backdrop of its blurred [glow] that closes the viewer when
 * tapped, with the close button at the top start. It holds no state, so previews and screenshot tests can show it.
 */
@Composable
internal fun ImageViewerContent(
    image: ImageBitmap,
    contentDescription: String,
    glow: ImageBitmap?,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The glow fades in once when it is ready, and stays as it is after that.
    val glowAlpha by animateFloatAsState(
        targetValue = if (glow != null) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>(),
    )
    // Where the backdrop and the picture are in the window, so the bezel falloff follows the fitted picture.
    var backdropBounds by remember { mutableStateOf(Rect.Zero) }
    var pictureBounds by remember { mutableStateOf<Rect?>(null) }
    val edgeColor = MaterialTheme.colorScheme.scrim
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag(ImageViewerScrimTag)
            .background(edgeColor)
            .onGloballyPositioned { backdropBounds = it.boundsInRoot() }
            .drawBehind {
                glow?.let {
                    drawAmbientGlow(it, glowAlpha)
                    pictureBounds?.let { bounds ->
                        val picture = fittedRect(bounds.translate(-backdropBounds.topLeft), image.width / image.height.toFloat())
                        drawAmbientEdgeFalloff(picture, edgeColor, glowAlpha)
                    }
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onCloseClick,
            ),
    ) {
        Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize().padding(ImageViewerPictureInset),
                contentAlignment = Alignment.Center,
            ) {
                val aspectRatio = image.width / image.height.toFloat()
                val pictureWidth = minOf(maxWidth, maxHeight * aspectRatio)
                val pictureHeight = pictureWidth / aspectRatio
                Image(
                    bitmap = image,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(pictureWidth, pictureHeight)
                        .clip(MaterialTheme.shapes.medium)
                        .onGloballyPositioned { pictureBounds = it.boundsInRoot() },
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
