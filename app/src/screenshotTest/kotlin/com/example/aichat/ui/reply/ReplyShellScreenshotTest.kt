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
fun ReplyShellOneCommand() {
    AIChatTheme {
        ShellPreview(ShellCall(listOf("ls -la")))
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 96)
@Composable
fun ReplyShellLongCommandIsCut() {
    AIChatTheme {
        ShellPreview(
            ShellCall(
                listOf(
                    "which git curl wget",
                    "echo '---'",
                    "timeout 60 git clone --depth 1 https://github.com/octocat/Hello-World.git /tmp/hello",
                ),
            ),
        )
    }
}

@Composable
private fun ShellPreview(call: ShellCall) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.padding(16.dp)) {
            ReplyShell(call)
        }
    }
}
