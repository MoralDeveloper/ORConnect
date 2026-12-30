package com.example.aichat.ui.components

import android.net.Uri
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.ui.compose.state.PresentationState
import androidx.media3.ui.compose.state.rememberErrorState
import androidx.media3.ui.compose.state.rememberPresentationState
import com.example.aichat.R

internal const val VideoViewerScrimTag = "VideoViewerScrim"
internal const val VideoViewerPlayerTag = "VideoViewerPlayer"

internal val VideoViewerPictureInset = 16.dp

private val VideoViewerButtonInset = 16.dp

internal fun shouldUseSoftwareDecoder(errorCode: Int, alreadyUsingSoftware: Boolean): Boolean =
    !alreadyUsingSoftware && errorCode in decoderErrorCodes

internal fun <T> emulatorDecodersLast(decoders: List<T>, name: (T) -> String): List<T> =
    decoders.sortedBy { decoder -> if (isEmulatorDecoder(name(decoder))) 1 else 0 }

private fun isEmulatorDecoder(name: String): Boolean =
    name.contains("goldfish", ignoreCase = true) || name.contains("ranchu", ignoreCase = true)

@androidx.annotation.OptIn(UnstableApi::class)
internal data class VideoDecoderConfiguration(
    val codecSelector: MediaCodecSelector,
    val enableDecoderFallback: Boolean,
)

@androidx.annotation.OptIn(UnstableApi::class)
internal fun videoDecoderConfiguration(
    useSoftwareDecoder: Boolean,
    defaultSelector: MediaCodecSelector = MediaCodecSelector.DEFAULT,
): VideoDecoderConfiguration {
    val codecSelector = if (useSoftwareDecoder) {
        MediaCodecSelector.PREFER_SOFTWARE
    } else {
        MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val decoders = defaultSelector.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder,
            )
            emulatorDecodersLast(decoders) { it.name }
        }
    }
    return VideoDecoderConfiguration(codecSelector, enableDecoderFallback = true)
}

private val decoderErrorCodes = setOf(
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED,
)

@androidx.annotation.OptIn(UnstableApi::class)
@Suppress("DEPRECATION")
@Composable
fun VideoViewer(
    uri: Uri,
    mimeType: String?,
    preview: ImageBitmap?,
    contentDescription: String,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    var savedPositionMs by rememberSaveable(uri) { mutableLongStateOf(0L) }
    var savedPlayWhenReady by rememberSaveable(uri) { mutableStateOf(true) }
    var useSoftwareDecoder by remember(uri, mimeType) { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val transparentBarColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0f).toArgb()
        SideEffect {
            if (window != null) {
                window.statusBarColor = transparentBarColor
                window.navigationBarColor = transparentBarColor
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }
        }
        val player = remember(uri, mimeType, useSoftwareDecoder) {
            val decoderConfiguration = videoDecoderConfiguration(useSoftwareDecoder)
            val renderersFactory = DefaultRenderersFactory(context)
                .setMediaCodecSelector(decoderConfiguration.codecSelector)
                .setEnableDecoderFallback(decoderConfiguration.enableDecoderFallback)
            ExoPlayer.Builder(context, renderersFactory).build().apply {
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        if (shouldUseSoftwareDecoder(error.errorCode, useSoftwareDecoder)) {
                            savedPositionMs = currentPosition
                            savedPlayWhenReady = playWhenReady
                            useSoftwareDecoder = true
                        }
                    }
                })
                val item = MediaItem.Builder().setUri(uri).apply {
                    mimeType?.let(::setMimeType)
                }.build()
                setMediaItem(item)
                seekTo(savedPositionMs)
                prepare()
                playWhenReady = savedPlayWhenReady
            }
        }
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(player, lifecycleOwner) {
            var playOnResume = false
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> {
                        savedPositionMs = player.currentPosition
                        savedPlayWhenReady = player.playWhenReady
                        playOnResume = player.playWhenReady
                        player.pause()
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        if (playOnResume) {
                            player.play()
                            playOnResume = false
                        }
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                savedPositionMs = player.currentPosition
                lifecycleOwner.lifecycle.removeObserver(observer)
                player.release()
            }
        }
        VideoViewerContent(player, preview, contentDescription, onDismissRequest, uri = uri)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun VideoViewerContent(
    player: Player,
    preview: ImageBitmap?,
    contentDescription: String,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier,
    uri: Uri? = null,
) {
    var showControls by rememberSaveable { mutableStateOf(true) }
    val presentationState = rememberPresentationState(player)
    var surface by remember { mutableStateOf<TextureView?>(null) }
    val glowState = rememberVideoAmbientGlow(player, surface, preview, uri, presentationState)
    val hasGlow by remember(glowState) { derivedStateOf { glowState.value != null } }
    VideoViewerLayout(
        player = player,
        preview = preview,
        contentDescription = contentDescription,
        showControls = showControls,
        onToggleControls = { showControls = !showControls },
        onCloseClick = onCloseClick,
        modifier = modifier,
        glowProvider = { glowState.value },
        hasGlow = hasGlow,
        presentationState = presentationState,
        onSurfaceChange = { surface = it },
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun VideoViewerLayout(
    player: Player?,
    preview: ImageBitmap?,
    contentDescription: String,
    showControls: Boolean,
    onToggleControls: () -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier,
    glow: ImageBitmap? = null,
    glowProvider: () -> ImageBitmap? = { glow },
    hasGlow: Boolean = glow != null,
    presentationState: PresentationState = rememberPresentationState(player),
    onSurfaceChange: (TextureView?) -> Unit = {},
) {
    val description = contentDescription
    val lastGlow = remember { arrayOfNulls<ImageBitmap?>(1) }
    val glowAlpha by animateFloatAsState(
        targetValue = if (hasGlow) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>(),
    )
    var backdropBounds by remember { mutableStateOf(Rect.Zero) }
    var playerBounds by remember { mutableStateOf<Rect?>(null) }
    val edgeMask = remember { AmbientEdgeMask() }
    val edgeColor = MaterialTheme.colorScheme.scrim
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag(VideoViewerScrimTag)
            .background(edgeColor)
            .onGloballyPositioned { backdropBounds = it.boundsInRoot() }
            .drawBehind {
                val currentGlow = glowProvider()
                if (currentGlow != null) {
                    lastGlow[0] = currentGlow
                }
                val drawnGlow = currentGlow ?: lastGlow[0]
                if (drawnGlow != null && glowAlpha > 0f) {
                    drawCroppedAmbientGlow(drawnGlow, glowAlpha)
                    playerBounds?.let { bounds ->
                        val videoSize = presentationState.videoSizeDp
                        val aspect = when {
                            videoSize != null && videoSize.height > 0f -> videoSize.width / videoSize.height
                            preview != null && preview.height > 0 -> preview.width / preview.height.toFloat()
                            else -> 16f / 9f
                        }
                        val area = bounds.translate(-backdropBounds.topLeft)
                        edgeMask.draw(this, fittedRect(area, aspect), edgeColor, glowAlpha)
                    }
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(R.string.close),
                onClick = onCloseClick,
            ),
    ) {
        Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(VideoViewerPictureInset)
                    .clip(MaterialTheme.shapes.medium)
                    .testTag(VideoViewerPlayerTag)
                    .semantics { this.contentDescription = description }
                    .onGloballyPositioned { playerBounds = it.boundsInRoot() }
                    .clickable(
                        onClickLabel = stringResource(R.string.video_controls),
                        onClick = onToggleControls,
                    ),
            ) {
                VideoPlayerSurface(
                    player = player,
                    presentationState = presentationState,
                    onSurfaceChange = onSurfaceChange,
                    modifier = Modifier.fillMaxSize(),
                    shutter = { VideoViewerShutter(preview, player, hasGlow) },
                )
                VideoViewerControls(player, showControls)
            }
            IconButton(
                onClick = onCloseClick,
                modifier = Modifier.align(Alignment.TopStart).padding(VideoViewerButtonInset),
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

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoViewerShutter(preview: ImageBitmap?, player: Player?, ambientActive: Boolean = false) {
    val errorState = rememberErrorState(player)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (ambientActive) {
                    Modifier
                } else {
                    Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        preview?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (errorState.error == null) {
            CircularProgressIndicator(
                modifier = Modifier.size(72.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 4.dp,
            )
        }
    }
}
