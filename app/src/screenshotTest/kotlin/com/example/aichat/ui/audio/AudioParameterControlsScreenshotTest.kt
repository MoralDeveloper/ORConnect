package com.example.aichat.ui.audio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.data.models.AudioGenerationCapabilities
import com.example.aichat.data.models.ModalityDescriptor
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.serialization.json.JsonPrimitive

private val SampleTranscriptionModel = OpenRouterModel(
    id = "transcription-model",
    architecture = ModelArchitecture(
        inputModalities = listOf("audio"),
        outputModalities = listOf("transcription"),
    ),
    endpoints = listOf("/api/v1/audio/transcriptions"),
    audioGeneration = AudioGenerationCapabilities(
        inputModalities = listOf(ModalityDescriptor(type = "audio")),
        outputModalities = listOf(
            ModalityDescriptor(
                type = "transcription",
                supportedParameters = mapOf(
                    "response_format" to ParameterDescriptor(
                        type = "enum",
                        values = listOf(JsonPrimitive("json"), JsonPrimitive("verbose_json")),
                    ),
                    "timestamp_granularities" to ParameterDescriptor(
                        type = "array",
                        items = ParameterDescriptor(
                            type = "enum",
                            values = listOf(JsonPrimitive("word"), JsonPrimitive("segment")),
                        ),
                    ),
                    "keyterms" to ParameterDescriptor(
                        type = "array",
                        items = ParameterDescriptor(type = "string"),
                        maxItems = 1,
                    ),
                    "diarize" to ParameterDescriptor(type = "boolean"),
                ),
            ),
        ),
    ),
)

@Composable
private fun AudioParametersSample(values: Map<String, String>) {
    AIChatTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.padding(16.dp)) {
                AudioParameterSection(
                    model = SampleTranscriptionModel,
                    values = values,
                    enabled = true,
                    onValueChange = { _, _ -> },
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun AudioParametersTranscriptionPortrait() {
    AudioParametersSample(
        mapOf(
            "response_format" to "verbose_json",
            "timestamp_granularities" to "word",
            "keyterms" to "AIChat",
            "diarize" to "true",
        ),
    )
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun AudioParametersTranscriptionLandscape() {
    AudioParametersSample(
        mapOf(
            "response_format" to "verbose_json",
            "timestamp_granularities" to "word",
            "keyterms" to "AIChat",
            "diarize" to "true",
        ),
    )
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun AudioParametersInvalidPortrait() {
    AudioParametersSample(
        mapOf(
            "response_format" to "verbose_json",
            "keyterms" to "first, second",
        ),
    )
}
