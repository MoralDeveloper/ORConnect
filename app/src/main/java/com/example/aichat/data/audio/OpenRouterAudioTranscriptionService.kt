package com.example.aichat.data.audio

import com.example.aichat.data.OpenRouterAttribution
import com.example.aichat.data.chat.errorMessageInJson
import java.io.File
import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response

class OpenRouterAudioTranscriptionService(
    client: OkHttpClient,
    private val endpoint: String = DefaultEndpoint,
) : AudioTranscriptionService {
    private val client = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override suspend fun transcribe(apiKey: String, modelId: String, file: File): String =
        suspendCancellableCoroutine { continuation ->
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("model", modelId)
                .addFormDataPart(
                    "file",
                    file.name,
                    file.asRequestBody(AudioMp4MimeType.toMediaType()),
                )
                .build()
            val request = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $apiKey")
                .apply {
                    OpenRouterAttribution.headers.forEach { (name, value) -> header(name, value) }
                }
                .post(body)
                .build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val text = response.use { it.transcription() }
                        continuation.resumeWith(Result.success(text))
                    } catch (error: Exception) {
                        continuation.resumeWithException(error)
                    }
                }
            })
        }

    private fun Response.transcription(): String {
        if (!isSuccessful) throw failure()
        val text = body.string()
        return try {
            TranscriptionJson.decodeFromString(TranscriptionResponse.serializer(), text).text
        } catch (_: SerializationException) {
            throw IOException("Invalid transcription response")
        } catch (_: IllegalArgumentException) {
            throw IOException("Invalid transcription response")
        }
    }

    private fun Response.failure(): IOException {
        val source = body.source()
        source.request(MaxErrorBodyBytes.toLong())
        val bytes = source.buffer.readByteArray(minOf(source.buffer.size, MaxErrorBodyBytes.toLong()))
        val detail = errorMessageInJson(String(bytes, Charsets.UTF_8))
            ?.replace(ControlCharacters, " ")
            ?.trim()
            ?.take(MaxErrorDetailLength)
            ?.ifEmpty { null }
        return IOException(if (detail == null) "HTTP $code" else "HTTP $code: $detail")
    }

    private companion object {
        const val DefaultEndpoint = "https://openrouter.ai/api/v1/audio/transcriptions"
        const val AudioMp4MimeType = "audio/mp4"
        const val MaxErrorBodyBytes = 4 * 1024
        const val MaxErrorDetailLength = 300
        val TranscriptionJson = Json { ignoreUnknownKeys = true }
        val ControlCharacters = Regex("\\p{Cntrl}+")
    }
}

@Serializable
private data class TranscriptionResponse(val text: String)
