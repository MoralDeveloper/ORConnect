package com.example.aichat.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

// A picked audio file, with the remove button that the input bar shows.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun FileCardPickedAudioScreenshot() {
    AIChatTheme {
        FileCard(name = "interview.wav", isAudio = true, onRemove = {})
    }
}

// A picked document, with the file icon and the remove button that the input bar shows.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun FileCardPickedDocumentScreenshot() {
    AIChatTheme {
        FileCard(name = "report.pdf", isAudio = false, onRemove = {})
    }
}

// A name too long for the card is cut to one line with an ellipsis.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun FileCardLongNameScreenshot() {
    AIChatTheme {
        FileCard(name = "quarterly-board-meeting-recording-final-version-2.mp3", isAudio = true, onRemove = {})
    }
}

// A document sent with a message, which has no remove button.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun FileCardSentDocumentScreenshot() {
    AIChatTheme {
        FileCard(name = "report.pdf", isAudio = false)
    }
}
