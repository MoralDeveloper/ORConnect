package com.example.aichat.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 140)
@Composable
fun AudioAttachmentCardIdleScreenshot() {
    AIChatTheme {
        AudioAttachmentCardContent(
            name = "interview-final.wav",
            isPlaying = false,
            positionMs = 0L,
            durationMs = 90_000L,
            onPlayPause = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 140)
@Composable
fun AudioAttachmentCardPlayingScreenshot() {
    AIChatTheme {
        AudioAttachmentCardContent(
            name = "interview-final.wav",
            isPlaying = true,
            positionMs = 30_000L,
            durationMs = 90_000L,
            seekEnabled = true,
            onPlayPause = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 140)
@Composable
fun AudioAttachmentCardEndedScreenshot() {
    AIChatTheme {
        AudioAttachmentCardContent(
            name = "interview-final.wav",
            isPlaying = false,
            positionMs = 90_000L,
            durationMs = 90_000L,
            playbackStatus = AudioStatus.ENDED,
            onPlayPause = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 140)
@Composable
fun AudioAttachmentCardUnknownDurationScreenshot() {
    AIChatTheme {
        AudioAttachmentCardContent(
            name = "interview-final.wav",
            isPlaying = false,
            positionMs = 0L,
            durationMs = null,
            onPlayPause = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 140)
@Composable
fun AudioAttachmentCardErrorScreenshot() {
    AIChatTheme {
        AudioAttachmentCardContent(
            name = "interview-final.wav",
            isPlaying = false,
            positionMs = 0L,
            durationMs = 90_000L,
            failed = true,
            onPlayPause = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 140)
@Composable
fun AudioAttachmentCardLongNameScreenshot() {
    AIChatTheme {
        AudioAttachmentCardContent(
            name = "quarterly-board-meeting-recording-final-version-2.mp3",
            isPlaying = false,
            positionMs = 0L,
            durationMs = 3_600_000L,
            onPlayPause = {},
        )
    }
}
