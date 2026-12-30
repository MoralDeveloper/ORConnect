package com.example.aichat.ui.components

import android.view.TextureView
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.PresentationState

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun VideoPlayerSurface(
    player: Player?,
    presentationState: PresentationState,
    onSurfaceChange: (TextureView?) -> Unit,
    modifier: Modifier = Modifier,
    shutter: @Composable () -> Unit,
) {
    var view by remember { mutableStateOf<TextureView?>(null) }
    val currentOnSurfaceChange by rememberUpdatedState(onSurfaceChange)
    Box(modifier) {
        AndroidView(
            factory = { TextureView(it).apply { isOpaque = false } },
            modifier = Modifier.resizeWithContentScale(ContentScale.Fit, presentationState.videoSizeDp),
            update = {
                view = it
                it.alpha = if (presentationState.coverSurface) 0f else 1f
            },
        )
        if (presentationState.coverSurface) {
            shutter()
        }
    }
    val textureView = view
    if (textureView != null) {
        DisposableEffect(textureView) {
            currentOnSurfaceChange(textureView)
            onDispose { currentOnSurfaceChange(null) }
        }
        DisposableEffect(textureView, player) {
            if (player != null && player.isCommandAvailable(Player.COMMAND_SET_VIDEO_SURFACE)) {
                player.setVideoTextureView(textureView)
            }
            onDispose {
                if (player != null && player.isCommandAvailable(Player.COMMAND_SET_VIDEO_SURFACE)) {
                    player.clearVideoTextureView(textureView)
                }
            }
        }
    }
}
