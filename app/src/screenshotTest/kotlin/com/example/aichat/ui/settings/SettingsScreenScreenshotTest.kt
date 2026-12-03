package com.example.aichat.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.ui.main.ModelCatalog
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun SettingsScreenEmptyPortrait() {
    AIChatTheme {
        SettingsContent(
            uiState = SettingsUiState(),
            onOpenRouterKeyChange = {},
            onAudioModelClick = {},
            onAudioModelDismiss = {},
            onAudioModelRetry = {},
            onAudioModelSelect = {},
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
            uiState = SettingsUiState(
                openRouterKey = "sk-or-v1-0123456789abcdef",
                audioModel = AudioModels.first(),
            ),
            onOpenRouterKeyChange = {},
            onAudioModelClick = {},
            onAudioModelDismiss = {},
            onAudioModelRetry = {},
            onAudioModelSelect = {},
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
            onAudioModelClick = {},
            onAudioModelDismiss = {},
            onAudioModelRetry = {},
            onAudioModelSelect = {},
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
            uiState = SettingsUiState(
                openRouterKey = "sk-or-v1-0123456789abcdef",
                audioModel = AudioModels.first(),
            ),
            onOpenRouterKeyChange = {},
            onAudioModelClick = {},
            onAudioModelDismiss = {},
            onAudioModelRetry = {},
            onAudioModelSelect = {},
            onNavigateUp = {},
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun AudioModelPickerLoadedPortrait() {
    AIChatTheme {
        AudioModelPickerOnSurface(
            catalog = ModelCatalog.Loaded(AudioModels),
            selectedModelId = AudioModels.first().id,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun AudioModelPickerEmptyPortrait() {
    AIChatTheme {
        AudioModelPickerOnSurface(catalog = ModelCatalog.Loaded(emptyList()), selectedModelId = null)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun AudioModelPickerFailedPortrait() {
    AIChatTheme {
        AudioModelPickerOnSurface(catalog = ModelCatalog.Failed, selectedModelId = null)
    }
}

/** Places the picker body on the dialog's surface color so it reads as it does inside the dialog. */
@Composable
private fun AudioModelPickerOnSurface(catalog: ModelCatalog, selectedModelId: String?) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(modifier = Modifier.padding(24.dp)) {
            AudioModelPickerContent(
                catalog = catalog,
                selectedModelId = selectedModelId,
                onModelSelect = {},
                onRetry = {},
            )
        }
    }
}

private val AudioModels = listOf(
    OpenRouterModel(
        id = "openai/gpt-4o-audio-preview",
        name = "OpenAI: GPT-4o Audio",
        architecture = ModelArchitecture(listOf("text", "audio")),
    ),
    OpenRouterModel(
        id = "google/gemini-2.5-flash",
        name = "Google: Gemini 2.5 Flash",
        architecture = ModelArchitecture(listOf("text", "audio", "image")),
    ),
)
