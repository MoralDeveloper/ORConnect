package com.example.aichat.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.PresentationState
import com.example.aichat.data.chat.loadVideoFrame

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun rememberVideoAmbientGlow(
    player: Player?,
    surface: TextureView?,
    preview: ImageBitmap?,
    uri: Uri?,
    presentationState: PresentationState,
): State<ImageBitmap?> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val powerManager = remember(context) {
        context.getSystemService(PowerManager::class.java)
    }
    var playing by remember(player) { mutableStateOf(player?.isPlaying == true) }
    var ready by remember(player) { mutableStateOf(player?.playbackState == Player.STATE_READY) }
    var frameRevision by remember(player) { mutableLongStateOf(0L) }
    var seekPending by remember(player) { mutableStateOf(false) }
    val glowState = remember(player, preview, uri) { mutableStateOf<ImageBitmap?>(null) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                ready = playbackState == Player.STATE_READY
            }

            override fun onRenderedFirstFrame() {
                seekPending = false
                frameRevision++
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                seekPending = true
                frameRevision++
            }
        }
        player?.addListener(listener)
        playing = player?.isPlaying == true
        ready = player?.playbackState == Player.STATE_READY
        onDispose { player?.removeListener(listener) }
    }

    LaunchedEffect(player, surface, preview, uri, presentationState, lifecycleOwner) {
        val currentPlayer = player ?: return@LaunchedEffect
        val currentSurface = surface ?: return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val storyboardFrame: (suspend (Long) -> Bitmap?)? =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    uri?.let { videoUri ->
                        { position ->
                            context.contentResolver.loadVideoFrame(
                                videoUri,
                                position,
                                AmbientCaptureWidth,
                                AmbientCaptureHeight,
                            )
                        }
                    }
                } else {
                    null
                }
            AmbientFramePipeline().run(
                surface = currentSurface,
                preview = if (glowState.value == null) preview else null,
                captureRequests = snapshotFlow {
                    val canCapture = ready && !presentationState.coverSurface
                    AmbientCaptureRequest(
                        canCapture = canCapture,
                        continuous = playing && canCapture,
                        frameRevision = frameRevision,
                        preferStoryboard = !playing && seekPending,
                    )
                },
                positionMillis = { currentPlayer.currentPosition },
                storyboardFrame = storyboardFrame,
                onGlow = { glowState.value = it },
                captureSuspended = {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        powerManager != null &&
                        powerManager.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
                },
            )
        }
    }
    return glowState
}
