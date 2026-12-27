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
import com.example.aichat.data.settings.WebFetchEngine
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 96)
@Composable
fun ReplyWebFetchShortUrl() {
    AIChatTheme {
        WebFetchPreview(WebFetchStatus("https://example.com/article"))
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 96)
@Composable
fun ReplyWebFetchWithEngine() {
    AIChatTheme {
        WebFetchPreview(
            WebFetchStatus("https://example.com/article", engine = WebFetchEngine.Parallel),
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 96)
@Composable
fun ReplyWebFetchLongUrlIsCut() {
    AIChatTheme {
        WebFetchPreview(
            WebFetchStatus(
                "https://docs.example.com/guides/server-tools/web-fetch/engines/firecrawl/configuration/advanced-options",
                engine = WebFetchEngine.Firecrawl,
            ),
        )
    }
}

@Composable
private fun WebFetchPreview(status: WebFetchStatus) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.padding(16.dp)) {
            ReplyWebFetch(status)
        }
    }
}
