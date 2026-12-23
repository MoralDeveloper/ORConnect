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

private const val SampleReasoning = "The user wants a hangman game.\n\n- Pick a word list\n- Draw the stages"

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 260)
@Composable
fun ReasoningCardExpanded() {
    AIChatTheme {
        ReasoningPreview(expanded = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 120)
@Composable
fun ReasoningCardCollapsed() {
    AIChatTheme {
        ReasoningPreview(expanded = false)
    }
}

@Composable
private fun ReasoningPreview(expanded: Boolean) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.padding(16.dp)) {
            ReasoningCard(
                text = SampleReasoning,
                style = MaterialTheme.typography.bodyLarge,
                expanded = expanded,
                onToggle = {},
            )
        }
    }
}
