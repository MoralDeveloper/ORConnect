package com.example.aichat.data.image

import kotlinx.serialization.json.JsonElement

data class ImageGenerationRequest(
    val model: String,
    val prompt: String,
    val parameters: Map<String, JsonElement> = emptyMap(),
)

data class ImageGenerationResult(
    val dataUrl: String,
)

fun interface ImageGenerationService {
    suspend fun generate(apiKey: String, request: ImageGenerationRequest): List<ImageGenerationResult>
}
