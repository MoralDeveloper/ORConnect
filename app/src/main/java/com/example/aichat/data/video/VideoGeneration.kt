package com.example.aichat.data.video

import java.io.OutputStream
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl.Companion.toHttpUrl

data class VideoGenerationRequest(
    val model: String,
    val prompt: String,
    val parameters: Map<String, JsonElement> = emptyMap(),
)

@Serializable
enum class VideoJobStatus {
    pending,
    in_progress,
    completed,
    failed,
    cancelled,
    expired,
}

@Serializable
data class VideoJob(
    val id: String,
    @SerialName("polling_url") val pollingUrl: String,
    val status: VideoJobStatus,
    @SerialName("status_detail") val statusDetail: String? = null,
    val progress: Double? = null,
    val error: String? = null,
    @SerialName("unsigned_urls") val unsignedUrls: List<String> = emptyList(),
    val urls: List<String> = emptyList(),
)

interface VideoGenerationService {
    suspend fun submit(apiKey: String, request: VideoGenerationRequest, idempotencyKey: String): VideoJob

    suspend fun status(apiKey: String, pollingUrl: String): VideoJob

    suspend fun download(apiKey: String, contentUrl: String, output: OutputStream)
}

fun videoContentUrl(pollingUrl: String): String = pollingUrl.toHttpUrl().newBuilder()
    .addPathSegment("content")
    .addQueryParameter("index", "0")
    .build()
    .toString()
