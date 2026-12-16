package com.example.aichat.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

// A picked file, with the remove button that the input bar shows.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun AudioCardPickedScreenshot() {
    AIChatTheme {
        AudioCard(name = "interview.wav", onRemove = {})
    }
}

// A name too long for the card is cut to one line with an ellipsis.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun AudioCardLongNameScreenshot() {
    AIChatTheme {
        AudioCard(name = "quarterly-board-meeting-recording-final-version-2.mp3", onRemove = {})
    }
}

// A file sent with a message, which has no remove button.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun AudioCardSentScreenshot() {
    AIChatTheme {
        AudioCard(name = "interview.wav")
    }
}
