package com.example.aichat.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun SettingsScreenEmptyPortrait() {
    AIChatTheme {
        SettingsContent(
            uiState = SettingsUiState(),
            onOpenRouterKeyChange = {},
            onNavigateUp = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun SettingsScreenTypedPortrait() {
    AIChatTheme {
        SettingsContent(
            uiState = SettingsUiState(openRouterKey = "sk-or-v1-0123456789abcdef"),
            onOpenRouterKeyChange = {},
            onNavigateUp = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun SettingsScreenEmptyLandscape() {
    AIChatTheme {
        SettingsContent(
            uiState = SettingsUiState(),
            onOpenRouterKeyChange = {},
            onNavigateUp = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun SettingsScreenTypedLandscape() {
    AIChatTheme {
        SettingsContent(
            uiState = SettingsUiState(openRouterKey = "sk-or-v1-0123456789abcdef"),
            onOpenRouterKeyChange = {},
            onNavigateUp = {},
        )
    }
}
