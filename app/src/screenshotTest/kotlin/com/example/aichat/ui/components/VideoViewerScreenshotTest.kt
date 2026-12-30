package com.example.aichat.ui.components

import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import androidx.media3.common.PlaybackException
import androidx.media3.common.SimpleBasePlayer
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.reply.GeneratedImage
import com.example.aichat.ui.reply.SampleImageUrl
import com.example.aichat.ui.reply.prewarmGeneratedImage
import com.example.aichat.ui.theme.AIChatTheme

private val sampleVideoPreview: ImageBitmap by lazy {
    requireNotNull(prewarmGeneratedImage(GeneratedImage(SampleImageUrl)))
}

private val sampleVideoGlow: ImageBitmap by lazy { ambientGlow(sampleVideoPreview) }

private val sampleIdlePlayer by lazy {
    SamplePlayer(SimpleBasePlayer.State.Builder().build())
}

private val sampleErrorPlayer by lazy {
    SamplePlayer(
        SimpleBasePlayer.State.Builder()
            .setPlayerError(
                PlaybackException("Sample playback error", null, PlaybackException.ERROR_CODE_IO_UNSPECIFIED),
            )
            .build(),
    )
}

private class SamplePlayer(
    private val currentState: SimpleBasePlayer.State,
) : SimpleBasePlayer(Looper.getMainLooper()) {
    override fun getState(): SimpleBasePlayer.State = currentState
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoViewerPortrait() {
    AIChatTheme {
        VideoViewerLayout(
            player = sampleIdlePlayer,
            preview = sampleVideoPreview,
            contentDescription = "Sample video",
            showControls = true,
            onToggleControls = {},
            onCloseClick = {},
            glow = sampleVideoGlow,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoViewerControlsHiddenPortrait() {
    AIChatTheme {
        VideoViewerLayout(
            player = sampleIdlePlayer,
            preview = sampleVideoPreview,
            contentDescription = "Sample video",
            showControls = false,
            onToggleControls = {},
            onCloseClick = {},
            glow = sampleVideoGlow,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoViewerLandscape() {
    AIChatTheme {
        VideoViewerLayout(
            player = sampleIdlePlayer,
            preview = sampleVideoPreview,
            contentDescription = "Sample video",
            showControls = true,
            onToggleControls = {},
            onCloseClick = {},
            glow = sampleVideoGlow,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoViewerLoadingPortrait() {
    AIChatTheme {
        VideoViewerLayout(
            player = sampleIdlePlayer,
            preview = null,
            contentDescription = "Sample video",
            showControls = true,
            onToggleControls = {},
            onCloseClick = {},
            glow = sampleVideoGlow,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoViewerErrorPortrait() {
    AIChatTheme {
        VideoViewerLayout(
            player = sampleErrorPlayer,
            preview = sampleVideoPreview,
            contentDescription = "Sample video",
            showControls = true,
            onToggleControls = {},
            onCloseClick = {},
            glow = sampleVideoGlow,
        )
    }
}
