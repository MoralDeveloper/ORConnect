package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.R
import com.example.aichat.data.models.AudioGenerationCapabilities
import com.example.aichat.data.models.ModalityDescriptor
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.ModelProvider
import com.example.aichat.data.models.OpenRouterModel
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
                GenerationParameterSection(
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
                GenerationParameterSection(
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

private val SampleImageParameters = mapOf(
    "resolution" to ParameterDescriptor(
        type = "enum",
        values = listOf(JsonPrimitive("1024x1024"), JsonPrimitive("1792x1024")),
        default = JsonPrimitive("1024x1024"),
    ),
    "aspect_ratio" to ParameterDescriptor(
        type = "enum",
        values = listOf(JsonPrimitive("1:1"), JsonPrimitive("16:9")),
        default = JsonPrimitive("1:1"),
    ),
    "seed" to ParameterDescriptor(type = "integer"),
    "n" to ParameterDescriptor(type = "integer", min = 1.0, max = 4.0),
    "quality" to ParameterDescriptor(
        type = "enum",
        values = listOf(JsonPrimitive("standard"), JsonPrimitive("hd")),
        default = JsonPrimitive("standard"),
    ),
)

private val SampleImageParameterValues = mapOf(
    "resolution" to "1792x1024",
    "aspect_ratio" to "16:9",
    "seed" to "42",
    "n" to "2",
    "quality" to "hd",
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsImageParametersPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            imageParameters = SampleImageParameters,
            imageParameterValues = SampleImageParameterValues,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsImageParameterMenuPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            imageParameters = SampleImageParameters,
            imageParameterValues = SampleImageParameterValues,
            openImageParameter = "resolution",
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModelSettingsImageParametersLandscape() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.model_settings), onCloseClick = {}) {
                GenerationParameterSection(
                    parameters = SampleImageParameters,
                    values = SampleImageParameterValues,
                    enabled = true,
                    onValueChange = { _, _ -> },
                    trailingTextFields = true,
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModelSettingsImageParameterMenuLandscape() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.model_settings), onCloseClick = {}) {
                GenerationParameterSection(
                    parameters = SampleImageParameters,
                    values = SampleImageParameterValues,
                    enabled = true,
                    onValueChange = { _, _ -> },
                    trailingTextFields = true,
                    openParameter = "resolution",
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsSingleImageParametersPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            imageParameters = SampleImageParameters - "n",
            imageParameterValues = SampleImageParameterValues - "n",
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModelSettingsSingleImageParametersLandscape() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.model_settings), onCloseClick = {}) {
                GenerationParameterSection(
                    parameters = SampleImageParameters - "n",
                    values = SampleImageParameterValues - "n",
                    enabled = true,
                    onValueChange = { _, _ -> },
                    trailingTextFields = true,
                )
            }
        }
    }
}

private val SampleImageCompressionParameters = mapOf(
    "output_format" to ParameterDescriptor(
        type = "enum",
        values = listOf(
            JsonPrimitive("jpeg"),
            JsonPrimitive("webp"),
            JsonPrimitive("gif"),
            JsonPrimitive("png"),
        ),
        default = JsonPrimitive("jpeg"),
    ),
    "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsImageCompressionPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            imageParameters = SampleImageCompressionParameters,
            imageParameterValues = mapOf("output_format" to "jpeg", "output_compression" to "60"),
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModelSettingsImageCompressionLandscape() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.model_settings), onCloseClick = {}) {
                GenerationParameterSection(
                    parameters = SampleImageCompressionParameters,
                    values = mapOf("output_format" to "jpeg", "output_compression" to "60"),
                    enabled = true,
                    onValueChange = { _, _ -> },
                    trailingTextFields = true,
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsImageCompressionErrorPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            imageParameters = SampleImageCompressionParameters,
            imageParameterValues = mapOf("output_format" to "jpeg", "output_compression" to "101"),
        )
    }
}

private val SampleConditionalImageParameters = SampleImageCompressionParameters + mapOf(
    "frame_count" to ParameterDescriptor(type = "integer", min = 1.0),
    "frame_duration_ms" to ParameterDescriptor(type = "integer", min = 1.0),
    "seed" to ParameterDescriptor(type = "integer"),
)

private val SampleConditionalImageValues = mapOf(
    "output_compression" to "60",
    "frame_count" to "12",
    "frame_duration_ms" to "80",
    "seed" to "42",
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsGifImageParametersPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            imageParameters = SampleConditionalImageParameters,
            imageParameterValues = SampleConditionalImageValues + ("output_format" to "gif"),
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModelSettingsGifImageParametersLandscape() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.model_settings), onCloseClick = {}) {
                GenerationParameterSection(
                    parameters = SampleConditionalImageParameters,
                    values = SampleConditionalImageValues + ("output_format" to "gif"),
                    enabled = true,
                    onValueChange = { _, _ -> },
                    trailingTextFields = true,
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsPngImageParametersPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            imageParameters = SampleConditionalImageParameters,
            imageParameterValues = SampleConditionalImageValues + ("output_format" to "png"),
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModelSettingsPngImageParametersLandscape() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.model_settings), onCloseClick = {}) {
                GenerationParameterSection(
                    parameters = SampleConditionalImageParameters,
                    values = SampleConditionalImageValues + ("output_format" to "png"),
                    enabled = true,
                    onValueChange = { _, _ -> },
                    trailingTextFields = true,
                )
            }
        }
    }
}

private val SampleSpeechAudioModel = OpenRouterModel(
    id = "speech-model",
    architecture = ModelArchitecture(
        inputModalities = listOf("text"),
        outputModalities = listOf("speech"),
    ),
    endpoints = listOf("/api/v1/audio/speech"),
    audioGeneration = AudioGenerationCapabilities(
        inputModalities = listOf(ModalityDescriptor(type = "text")),
        outputModalities = listOf(
            ModalityDescriptor(
                type = "speech",
                supportedParameters = mapOf(
                    "voice" to ParameterDescriptor(
                        type = "enum",
                        values = listOf(JsonPrimitive("alloy"), JsonPrimitive("nova")),
                    ),
                    "speed" to ParameterDescriptor(type = "range", min = 0.7, max = 1.2),
                    "instructions" to ParameterDescriptor(type = "unknown"),
                    "response_format" to ParameterDescriptor(
                        type = "enum",
                        values = listOf(JsonPrimitive("mp3"), JsonPrimitive("wav")),
                    ),
                ),
            ),
        ),
    ),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsAudioParametersPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            audioModel = SampleSpeechAudioModel,
            audioParameterValues = mapOf(
                "voice" to "alloy",
                "speed" to "1.1",
                "instructions" to "Warm and friendly",
                "response_format" to "mp3",
            ),
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModelSettingsAudioParametersLandscape() {
    AIChatTheme {
        ModelSettingsOnScreen(
            audioModel = SampleSpeechAudioModel,
            audioParameterValues = mapOf("voice" to "alloy", "speed" to "1.1"),
            scrollToEnd = true,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModelSettingsAudioVoiceMenuPortrait() {
    AIChatTheme {
        ModelSettingsOnScreen(
            audioModel = SampleSpeechAudioModel,
            audioParameterValues = mapOf("voice" to "alloy"),
            openAudioParameter = "voice",
        )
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
    imageParameters: Map<String, ParameterDescriptor> = emptyMap(),
    imageParameterValues: Map<String, String> = emptyMap(),
    openImageParameter: String? = null,
    audioModel: OpenRouterModel? = null,
    audioParameterValues: Map<String, String> = emptyMap(),
    openAudioParameter: String? = null,
    scrollToEnd: Boolean = false,
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(scrollToEnd, scrollState.maxValue) {
        if (scrollToEnd) scrollState.scrollTo(scrollState.maxValue)
    }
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
                imageParameters = imageParameters,
                imageParameterValues = imageParameterValues,
                onImageParameterChange = { _, _ -> },
                openImageParameter = openImageParameter,
                onOpenImageParameterChange = {},
                audioModel = audioModel,
                audioParameterValues = audioParameterValues,
                onAudioParameterChange = { _, _ -> },
                openAudioParameter = openAudioParameter,
                onOpenAudioParameterChange = {},
                scrollState = scrollState,
            )
        }
    }
}

