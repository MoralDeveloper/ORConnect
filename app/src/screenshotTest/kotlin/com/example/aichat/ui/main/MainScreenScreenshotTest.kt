package com.example.aichat.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenIdlePortrait() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(),
            onInputChange = {},
            onAddModelsOpenChange = {},
            onModelMenuOpenChange = {},
            onModelToggle = {},
            onOpenSettings = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenTypedPortrait() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(inputText = "Hello"),
            onInputChange = {},
            onAddModelsOpenChange = {},
            onModelMenuOpenChange = {},
            onModelToggle = {},
            onOpenSettings = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenOneModelSelectedPortrait() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(selectedModels = AddModelsSamples.models.take(1)),
            onInputChange = {},
            onAddModelsOpenChange = {},
            onModelMenuOpenChange = {},
            onModelToggle = {},
            onOpenSettings = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenSeveralModelsSelectedLandscape() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(selectedModels = AddModelsSamples.models.take(2)),
            onInputChange = {},
            onAddModelsOpenChange = {},
            onModelMenuOpenChange = {},
            onModelToggle = {},
            onOpenSettings = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenIdleLandscape() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(),
            onInputChange = {},
            onAddModelsOpenChange = {},
            onModelMenuOpenChange = {},
            onModelToggle = {},
            onOpenSettings = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenTypedLandscape() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(inputText = "Hello"),
            onInputChange = {},
            onAddModelsOpenChange = {},
            onModelMenuOpenChange = {},
            onModelToggle = {},
            onOpenSettings = {},
        )
    }
}
