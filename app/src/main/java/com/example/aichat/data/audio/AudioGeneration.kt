package com.example.aichat.data.audio

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

data class AudioInput(
    val bytes: ByteArray,
    val mimeType: String,
    val format: String,
    val name: String? = null,
)

data class AudioSpeechRequest(
    val model: String,
    val input: String,
    val parameters: Map<String, JsonElement> = emptyMap(),
    val provider: JsonObject? = null,
)

data class AudioSpeechResult(
    val bytes: ByteArray,
    val mediaType: String,
)

data class AudioTranscriptionRequest(
    val model: String,
    val audio: AudioInput,
    val prompt: String = "",
    val parameters: Map<String, JsonElement> = emptyMap(),
    val provider: JsonObject? = null,
)

interface AudioGenerationService {
    suspend fun generateSpeech(apiKey: String, request: AudioSpeechRequest): AudioSpeechResult

    suspend fun transcribe(apiKey: String, request: AudioTranscriptionRequest): String
}
