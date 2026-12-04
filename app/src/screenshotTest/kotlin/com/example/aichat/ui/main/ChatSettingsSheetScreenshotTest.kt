package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.components.ModalSideSheetContent
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ChatSettingsWebSearchOffPortrait() {
    AIChatTheme {
        ChatSettingsOnScreen(webSearchEnabled = false)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ChatSettingsWebSearchOnPortrait() {
    AIChatTheme {
        ChatSettingsOnScreen(webSearchEnabled = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ChatSettingsWebSearchOnLandscape() {
    AIChatTheme {
        ChatSettingsOnScreen(webSearchEnabled = true)
    }
}

// Places the sheet panel at the end edge, as the dialog does on screen.
@Composable
private fun ChatSettingsOnScreen(webSearchEnabled: Boolean) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        ModalSideSheetContent(headline = "Chat settings", onCloseClick = {}) {
            ChatSettingsContent(
                webSearchEnabled = webSearchEnabled,
                onWebSearchChange = {},
                onWebSearchSettingsClick = {},
            )
        }
    }
}
