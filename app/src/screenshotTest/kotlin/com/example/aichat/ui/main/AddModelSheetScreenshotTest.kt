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
fun AddModelLoadedPortrait() {
    AIChatTheme {
        AddModelOnScreen(uiState = AddModelSamples.loaded)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun AddModelLoadedLandscape() {
    AIChatTheme {
        AddModelOnScreen(uiState = AddModelSamples.loaded)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun AddModelSearchResultsPortrait() {
    AIChatTheme {
        AddModelOnScreen(uiState = AddModelSamples.loaded.copy(query = "claude"))
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun AddModelSearchResultsLandscape() {
    AIChatTheme {
        AddModelOnScreen(uiState = AddModelSamples.loaded.copy(query = "claude"))
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun AddModelFailedPortrait() {
    AIChatTheme {
        AddModelOnScreen(uiState = AddModelUiState(catalog = ModelCatalog.Failed))
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun AddModelNoFavoritesPortrait() {
    AIChatTheme {
        AddModelOnScreen(
            uiState = AddModelSamples.loaded.copy(
                favoriteIds = emptyList(),
                selectedTab = ModelTab.Favorite,
            ),
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun AddSttModelLoadedPortrait() {
    AIChatTheme {
        AddModelOnScreen(
            uiState = AddModelSamples.transcriptionLoaded,
            selectedModelId = AddModelSamples.transcriptionModels.first().id,
            headline = "Add microphone model",
        )
    }
}

// Places the sheet panel at the end edge, as the dialog does on screen.
@Composable
private fun AddModelOnScreen(
    uiState: AddModelUiState,
    headline: String = "Add model",
    selectedModelId: String = AddModelSamples.selectedId,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        ModalSideSheetContent(headline = headline, onCloseClick = {}) {
            AddModelContent(
                uiState = uiState,
                selectedModelId = selectedModelId,
                onQueryChange = {},
                onTabSelect = {},
                onFavoriteClick = {},
                onModelClick = {},
                onRetry = {},
            )
        }
    }
}
