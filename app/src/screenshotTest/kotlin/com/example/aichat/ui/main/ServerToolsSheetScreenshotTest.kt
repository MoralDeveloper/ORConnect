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
fun ServerToolsWebSearchOffPortrait() {
    AIChatTheme {
        ServerToolsOnScreen(webSearchEnabled = false)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ServerToolsWebSearchOnPortrait() {
    AIChatTheme {
        ServerToolsOnScreen(webSearchEnabled = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ServerToolsWebSearchOnLandscape() {
    AIChatTheme {
        ServerToolsOnScreen(webSearchEnabled = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ServerToolsWebFetchOnPortrait() {
    AIChatTheme {
        ServerToolsOnScreen(webSearchEnabled = false, webFetchEnabled = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ServerToolsShellOnPortrait() {
    AIChatTheme {
        ServerToolsOnScreen(webSearchEnabled = false, shellEnabled = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ServerToolsChatMemoryPortrait() {
    AIChatTheme {
        ServerToolsOnScreen(webSearchEnabled = false, chatMemory = 10)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ServerToolsChatMemoryInfiniteLandscape() {
    AIChatTheme {
        ServerToolsOnScreen(webSearchEnabled = false, chatMemory = null)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ServerToolsDateTimeOnPortrait() {
    AIChatTheme {
        ServerToolsOnScreen(webSearchEnabled = false, datetimeEnabled = true)
    }
}

// Places the sheet panel at the end edge, as the dialog does on screen.
@Composable
private fun ServerToolsOnScreen(
    webSearchEnabled: Boolean,
    webFetchEnabled: Boolean = false,
    shellEnabled: Boolean = false,
    chatMemory: Int? = null,
    datetimeEnabled: Boolean = false,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        ModalSideSheetContent(headline = "Server Tools", onCloseClick = {}) {
            ServerToolsContent(
                webSearchEnabled = webSearchEnabled,
                onWebSearchChange = {},
                onWebSearchSettingsClick = {},
                webFetchEnabled = webFetchEnabled,
                onWebFetchChange = {},
                onWebFetchSettingsClick = {},
                shellEnabled = shellEnabled,
                onShellChange = {},
                chatMemory = chatMemory,
                onChatMemoryChange = {},
                datetimeEnabled = datetimeEnabled,
                onDateTimeChange = {},
                onDateTimeSettingsClick = {},
            )
        }
    }
}
