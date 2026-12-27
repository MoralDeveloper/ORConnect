package com.example.aichat.ui.main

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
@Preview(showBackground = true, widthDp = 240, heightDp = 72)
@Composable
fun AssistantReplyActionsDefault() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            AssistantReplyActions(
                text = "A completed reply",
                onRetryReply = {},
                onDeleteReply = {},
                modifier = Modifier.padding(8.dp),
            )
        }
    }
}
