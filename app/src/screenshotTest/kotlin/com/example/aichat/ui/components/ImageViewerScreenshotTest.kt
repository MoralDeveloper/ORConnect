package com.example.aichat.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.reply.GeneratedImage
import com.example.aichat.ui.reply.SampleImageUrl
import com.example.aichat.ui.reply.prewarmGeneratedImage
import com.example.aichat.ui.theme.AIChatTheme

private val sampleViewerPicture: ImageBitmap by lazy {
    requireNotNull(prewarmGeneratedImage(GeneratedImage(SampleImageUrl)))
}

private val sampleViewerGlow: ImageBitmap by lazy { ambientGlow(sampleViewerPicture) }

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ImageViewerPortrait() {
    AIChatTheme {
        ImageViewerContent(sampleViewerPicture, "Sample picture", sampleViewerGlow, onCloseClick = {})
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ImageViewerLandscape() {
    AIChatTheme {
        ImageViewerContent(sampleViewerPicture, "Sample picture", sampleViewerGlow, onCloseClick = {})
    }
}
