package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.R
import com.example.aichat.data.models.ModelProvider
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.settings.FileParserEngine
import com.example.aichat.data.settings.ModelSamplingSettings
import com.example.aichat.ui.components.ModalSideSheetContent
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.serialization.json.JsonPrimitive

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsDefaultPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen()
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsAllOnPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(zeroDataRetentionEnabled = true, streamingEnabled = true, reasoningEnabled = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModelSettingsAllOnLandscape() {
    AIChatTheme {
        ModelSettingsOnScreen(zeroDataRetentionEnabled = true, streamingEnabled = true, reasoningEnabled = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsMandatoryReasoningPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(reasoningMandatory = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsReasoningEffortMenuPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(reasoningEnabled = true, effortMenuOpen = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsProviderMenuPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(providerMenuOpen = true, activeProvider = ModelProvider("Anthropic", "anthropic"))
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsFileParserMenuPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(fileParserMenuOpen = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsSamplingPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            samplingParameters = listOf("temperature", "top_p", "top_k", "seed"),
            sampling = ModelSamplingSettings(temperature = 0.7f, seed = 42),
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModelSamplingRowsLandscape() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                ModelSamplingRows(
                    supportedParameters = listOf("temperature", "seed"),
                    sampling = ModelSamplingSettings(temperature = 0.7f, seed = 42),
                    onSamplingChange = {},
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsSamplingEmptySeedPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            samplingParameters = listOf("temperature", "seed"),
            sampling = ModelSamplingSettings(temperature = 0.7f),
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsSamplingErrorPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            samplingParameters = listOf("temperature", "seed"),
            sampling = ModelSamplingSettings(temperature = 3f, seed = 42),
        )
    }
}

private val SampleVideoParameters = mapOf(
    "duration" to ParameterDescriptor(
        type = "enum",
        values = listOf(JsonPrimitive(4), JsonPrimitive(8)),
        default = JsonPrimitive(4),
    ),
    "seed" to ParameterDescriptor(type = "integer"),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsVideoParametersPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            videoParameters = SampleVideoParameters,
            videoParameterValues = mapOf("duration" to "8", "seed" to "42"),
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsVideoParameterMenuPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            videoParameters = SampleVideoParameters,
            videoParameterValues = mapOf("duration" to "8", "seed" to "42"),
            openVideoParameter = "duration",
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModelSettingsVideoParametersLandscape() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.model_settings), onCloseClick = {}) {
                VideoParameterSection(
                    parameters = SampleVideoParameters,
                    values = mapOf("duration" to "8", "seed" to "42"),
                    enabled = true,
                    onValueChange = { _, _ -> },
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModelSettingsVideoParameterMenuLandscape() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.model_settings), onCloseClick = {}) {
                VideoParameterSection(
                    parameters = SampleVideoParameters,
                    values = mapOf("duration" to "8", "seed" to "42"),
                    enabled = true,
                    onValueChange = { _, _ -> },
                    openParameter = "duration",
                )
            }
        }
    }
}

// Places the sheet panel at the end edge, as the dialog does on screen.
@Composable
private fun ModelSettingsOnScreen(
    zeroDataRetentionEnabled: Boolean = false,
    modelProviders: List<ModelProvider> = listOf(
        ModelProvider("Google", "google-vertex/global"),
        ModelProvider("Anthropic", "anthropic"),
    ),
    activeProvider: ModelProvider? = null,
    providerMenuOpen: Boolean = false,
    streamingEnabled: Boolean = true,
    reasoningEnabled: Boolean = false,
    reasoningMandatory: Boolean = false,
    effortMenuOpen: Boolean = false,
    fileParserMenuOpen: Boolean = false,
    samplingParameters: List<String> = emptyList(),
    sampling: ModelSamplingSettings = ModelSamplingSettings(),
    videoParameters: Map<String, ParameterDescriptor> = emptyMap(),
    videoParameterValues: Map<String, String> = emptyMap(),
    openVideoParameter: String? = null,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        ModalSideSheetContent(headline = stringResource(R.string.model_settings), onCloseClick = {}) {
            ModelSettingsContent(
                zeroDataRetentionEnabled = zeroDataRetentionEnabled,
                onZeroDataRetentionChange = {},
                modelProviders = modelProviders,
                activeProvider = activeProvider,
                providerMenuOpen = providerMenuOpen,
                onProviderMenuOpenChange = {},
                onProviderChange = {},
                streamingEnabled = streamingEnabled,
                onStreamingChange = {},
                reasoningEnabled = reasoningEnabled,
                reasoningMandatory = reasoningMandatory,
                onReasoningChange = {},
                reasoningEffort = "medium",
                reasoningEffortOptions = listOf("high", "medium", "low"),
                effortMenuOpen = effortMenuOpen,
                onEffortMenuOpenChange = {},
                onReasoningEffortChange = {},
                fileParserEngine = FileParserEngine.Automatic,
                fileParserEngineOptions = FileParserEngine.entries,
                fileParserMenuOpen = fileParserMenuOpen,
                onFileParserMenuOpenChange = {},
                onFileParserEngineChange = {},
                sampling = sampling,
                samplingParameters = samplingParameters,
                onSamplingChange = {},
                videoParameters = videoParameters,
                videoParameterValues = videoParameterValues,
                onVideoParameterChange = { _, _ -> },
                openVideoParameter = openVideoParameter,
                onOpenVideoParameterChange = {},
            )
        }
    }
}

