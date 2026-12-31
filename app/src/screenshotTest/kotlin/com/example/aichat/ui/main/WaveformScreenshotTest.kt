package com.example.aichat.ui.main

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 320, heightDp = 80)
@Composable
fun WaveformMotionStartScreenshot() {
    WaveformMotionScreenshot(slidSampleCount = 7f)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 320, heightDp = 80)
@Composable
fun WaveformMotionHalfScreenshot() {
    WaveformMotionScreenshot(slidSampleCount = 7.5f)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 320, heightDp = 80)
@Composable
fun WaveformMotionEndScreenshot() {
    WaveformMotionScreenshot(slidSampleCount = 8f)
}

@Composable
private fun WaveformMotionScreenshot(slidSampleCount: Float) {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            WaveformContent(
                samples = listOf(0f, 0.2f, 0.5f, 1f, 0.7f, 0.3f, 0.9f, 0.4f),
                sampleCount = 8,
                slidSampleCount = slidSampleCount,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .height(48.dp),
            )
        }
    }
}
