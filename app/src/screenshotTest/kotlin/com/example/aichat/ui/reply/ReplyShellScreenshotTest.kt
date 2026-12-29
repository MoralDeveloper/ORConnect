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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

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

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 420)
@Composable
fun ReplyShellExpanded() {
    val command = "which git curl; curl -sI --max-time 20 https://github.com/Flow-Tube/Flow | " +
        "head -5; echo \"curl exit: ${'$'}?\""
    AIChatTheme {
        ShellPreview(
            ShellCall(
                listOf(command),
                shellItem(("/usr/bin/git\n/usr/bin/curl\ncurl exit: 0") to ""),
            ),
            expanded = true,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 520)
@Composable
fun ReplyShellExpandedMultipleCommands() {
    AIChatTheme {
        ShellPreview(
            ShellCall(
                listOf("printf 'first\\n'", "echo 'problem' >&2"),
                shellItem("first\n" to "", "" to "problem\n"),
            ),
            expanded = true,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 240)
@Composable
fun ReplyShellExpandedWithoutOutput() {
    AIChatTheme {
        ShellPreview(ShellCall(listOf("ls -la")), expanded = true)
    }
}

@Composable
private fun ShellPreview(call: ShellCall, expanded: Boolean = false) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.padding(16.dp)) {
            ShellCard(
                call = call,
                style = MaterialTheme.typography.bodyLarge,
                expanded = expanded,
                onToggle = {},
            )
        }
    }
}

private fun shellItem(vararg outputs: Pair<String, String>): JsonObject = buildJsonObject {
    putJsonArray("output") {
        outputs.forEach { (stdout, stderr) ->
            addJsonObject {
                put("stdout", stdout)
                put("stderr", stderr)
            }
        }
    }
}
