package com.example.aichat.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.reply.GeneratedImage
import com.example.aichat.ui.reply.SampleImageUrl
import com.example.aichat.ui.reply.prewarmGeneratedImage
import com.example.aichat.ui.theme.AIChatTheme
import kotlin.math.roundToInt

private val sampleViewerPicture: ImageBitmap by lazy {
    requireNotNull(prewarmGeneratedImage(GeneratedImage(SampleImageUrl)))
}

private val sampleViewerGlow: ImageBitmap by lazy { ambientGlow(sampleViewerPicture) }

private val sampleTallViewerPicture: ImageBitmap by lazy {
    val source = sampleViewerPicture.asAndroidBitmap()
    val targetAspect = 0.5f
    val sourceAspect = source.width / source.height.toFloat()
    val cropWidth = if (sourceAspect > targetAspect) (source.height * targetAspect).roundToInt() else source.width
    val cropHeight = if (sourceAspect > targetAspect) source.height else (source.width / targetAspect).roundToInt()
    Bitmap.createBitmap(
        source,
        (source.width - cropWidth) / 2,
        (source.height - cropHeight) / 2,
        cropWidth,
        cropHeight,
    ).asImageBitmap()
}

private val sampleTallViewerGlow: ImageBitmap by lazy { ambientGlow(sampleTallViewerPicture) }

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ImageViewerPortrait() {
    AIChatTheme {
        ImageViewerContent(sampleViewerPicture, "Sample picture", sampleViewerGlow, onCloseClick = {})
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ImageViewerTall() {
    AIChatTheme {
        ImageViewerContent(sampleTallViewerPicture, "Sample picture", sampleTallViewerGlow, onCloseClick = {})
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
