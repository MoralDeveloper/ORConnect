package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.reply.GeneratedImage
import com.example.aichat.ui.reply.SampleImageUrl
import com.example.aichat.ui.reply.prewarmGeneratedImage
import com.example.aichat.ui.theme.AIChatTheme

private val sampleThumbnailPicture: ImageBitmap by lazy {
    requireNotNull(prewarmGeneratedImage(GeneratedImage(SampleImageUrl)))
}

@PreviewTest
@Preview(showBackground = true, widthDp = 160, heightDp = 120)
@Composable
fun MediaThumbnailImageScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MediaThumbnailContent(
                    preview = sampleThumbnailPicture,
                    isImage = true,
                    isVideo = false,
                    onRemove = {},
                    onPreviewClick = {},
                    modifier = Modifier.size(120.dp, 80.dp),
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 160, heightDp = 120)
@Composable
fun MediaThumbnailVideoScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MediaThumbnailContent(
                    preview = sampleThumbnailPicture,
                    isImage = false,
                    isVideo = true,
                    onRemove = {},
                    onPreviewClick = {},
                    modifier = Modifier.size(120.dp, 80.dp),
                )
            }
        }
    }
}
