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
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.ui.theme.AIChatTheme

private val SampleSources = listOf(
    "https://www.android.com/new-features-on-android/featured/?hl=en",
    "https://www.bleepingcomputer.com/news/security/new-ghostbroker-android-malware-uses-133-exploits-to-root-devices",
    "https://blog.google/products-and-platforms/platforms/android/android-17-december-2026-release",
    "https://120hertz.com/android-developer-verification-global-january-2027-galaxy-store-warnings",
    "https://therecord.media/germany-android-malware-infection",
)

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 96)
@Composable
fun ReplyWebSearchFiveResults() {
    AIChatTheme {
        WebSearchPreview(
            WebSearchStatus("latest Android news December 2026", results = 5, sources = SampleSources),
            expanded = false,
        )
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
                sources = SampleSources.take(1),
            ),
            expanded = false,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
fun ReplyWebSearchExpanded() {
    AIChatTheme {
        WebSearchPreview(
            WebSearchStatus(
                "Android news December 2026",
                results = 5,
                sources = SampleSources,
                engine = WebSearchEngine.Parallel,
            ),
            expanded = true,
        )
    }
}

@Composable
private fun WebSearchPreview(status: WebSearchStatus, expanded: Boolean) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.padding(16.dp)) {
            WebSearchCard(
                status = status,
                style = MaterialTheme.typography.bodyLarge,
                expanded = expanded,
                onToggle = {},
            )
        }
    }
}
