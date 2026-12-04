package com.example.aichat.ui.reply

import androidx.compose.foundation.layout.Column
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
@Preview(showBackground = true, widthDp = 360, heightDp = 96)
@Composable
fun ReplyWebSearchFiveResults() {
    AIChatTheme {
        WebSearchPreview(WebSearchStatus("latest Android news December 2026", results = 5))
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 96)
@Composable
fun ReplyWebSearchLongQueryIsCut() {
    AIChatTheme {
        WebSearchPreview(
            WebSearchStatus(
                "what changed in the Android 17 permission model for background location and notifications",
                results = 1,
            ),
        )
    }
}

@Composable
private fun WebSearchPreview(status: WebSearchStatus) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.padding(16.dp)) {
            ReplyWebSearch(status)
        }
    }
}
