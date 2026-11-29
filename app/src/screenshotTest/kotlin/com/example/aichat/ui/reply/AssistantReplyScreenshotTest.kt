package com.example.aichat.ui.reply

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

private const val MarkdownAndCode = "# Result\n\nUse **bold**, *italic* and `inline code`.\n\n" +
    "- first item\n- second item\n\n```kotlin\nval total = items.sum()\n```"

// The "$" signs inside the fence are code, so only the formula in the first block is math.
private const val MathAndCode = "Euler's identity is \$e^{i\\pi} + 1 = 0\$.\n\n" +
    "```sh\necho \"\$HOME\" costs \$5\n```\n\nThat is all."

private const val TablesAndAlerts = "| Module | Purpose |\n|---|---|\n" +
    "| `-m2` | Material 2 defaults |\n| `-m3` | Material 3 defaults |\n\n" +
    "> [!NOTE]\n> GitHub alerts render with an accent bar, an icon and a title.\n\n" +
    "> [!WARNING]\n> Every color and dimension is configurable."

private const val CheckboxesAndInlineCode = "- [x] Checked checkbox\n- [ ] Unchecked checkbox\n\n" +
    "Inline `code spans` get a rounded background."

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 360)
@Composable
fun AssistantReplyMarkdownAndCode() {
    AIChatTheme { ReplyPreview(MarkdownAndCode) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 360)
@Composable
fun AssistantReplyMathAndCode() {
    AIChatTheme { ReplyPreview(MathAndCode) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 560)
@Composable
fun AssistantReplyTablesAndAlerts() {
    AIChatTheme { ReplyPreview(TablesAndAlerts) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 240)
@Composable
fun AssistantReplyCheckboxesAndInlineCode() {
    AIChatTheme { ReplyPreview(CheckboxesAndInlineCode) }
}

@Composable
private fun ReplyPreview(text: String) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            AssistantReply(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
