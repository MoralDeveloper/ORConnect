package com.example.aichat.data.audio

import com.example.aichat.data.OpenRouterAttribution
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class OpenRouterAudioGenerationService(
    client: OkHttpClient,
    baseUrl: String = "https://openrouter.ai/api/v1",
) : AudioGenerationService {
    private val client = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
    private val speechUrl = baseUrl.trimEnd('/') + "/audio/speech"
    private val transcriptionUrl = baseUrl.trimEnd('/') + "/audio/transcriptions"

    override suspend fun generateSpeech(
        apiKey: String,
        request: AudioSpeechRequest,
    ): AudioSpeechResult {
        val fields = buildJsonObject {
            put("model", request.model)
            put("input", request.input)
            request.parameters.forEach { (name, value) ->
                if (value !is JsonNull && name !in SpeechManagedFields) put(name, value)
            }
            request.provider?.let { put("provider", it) }
            put("output_delivery", "stream")
            put("stream_format", "audio")
        }
        val body = AudioJson.encodeToString(JsonElement.serializer(), fields)
        val httpRequest = authenticatedRequest(speechUrl, apiKey)
            .post(body.toRequestBody(JsonMediaType))
            .build()
        return execute(httpRequest) { response ->
            if (!response.isSuccessful) throw response.failure()
            response.decodeSpeech(request.model)
        }
    }

    override suspend fun transcribe(
        apiKey: String,
        request: AudioTranscriptionRequest,
    ): String {
        val fields = buildJsonObject {
            put("model", request.model)
            put("input_audio", buildJsonObject {
                put("data", Base64.getEncoder().encodeToString(request.audio.bytes))
                put("format", request.audio.format)
            })
            if (request.prompt.isNotBlank()) put("prompt", request.prompt)
            request.parameters.forEach { (name, value) ->
                if (value !is JsonNull && name !in TranscriptionManagedFields) put(name, value)
            }
            request.provider?.let { put("provider", it) }
        }
        val body = AudioJson.encodeToString(JsonElement.serializer(), fields)
        val httpRequest = authenticatedRequest(transcriptionUrl, apiKey)
            .post(body.toRequestBody(JsonMediaType))
            .build()
        return execute(httpRequest) { response ->
            if (!response.isSuccessful) throw response.failure()
            response.decodeTranscription()
        }
    }

    private fun authenticatedRequest(url: String, apiKey: String): Request.Builder = Request.Builder()
        .url(url)
        .header("Authorization", "Bearer $apiKey")
        .apply { OpenRouterAttribution.headers.forEach { (name, value) -> header(name, value) } }

    private suspend fun <T> execute(request: Request, block: (Response) -> T): T = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            continuation.resumeWith(runCatching { call.execute().use(block) })
        }
    }

    private fun Response.decodeSpeech(model: String): AudioSpeechResult {
        val mediaType = header("Content-Type")
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
        if (mediaType == null || mediaType !in SupportedAudioMediaTypes) {
            throw IOException("Invalid audio content type")
        }
        val bytes = body.bytes()
        if (bytes.isEmpty()) throw IOException("Empty audio response")
        if (bytes.isJson()) throw IOException("Invalid audio response")
        if (mediaType == AudioPcm) {
            if (bytes.size % BytesPerPcmSample != 0) throw IOException("Invalid PCM audio response")
            val sampleRate = if (model.startsWith(HeyGenModelPrefix)) HeyGenSampleRate else DefaultPcmSampleRate
            return AudioSpeechResult(bytes.toWav(sampleRate), AudioWav)
        }
        return AudioSpeechResult(bytes, mediaType)
    }

    private fun Response.decodeTranscription(): String {
        val body = body.string()
        return try {
            AudioJson.decodeFromString(AudioGenerationTranscriptionResponse.serializer(), body).text
        } catch (_: SerializationException) {
            throw IOException("Invalid transcription response")
        } catch (_: IllegalArgumentException) {
            throw IOException("Invalid transcription response")
        }
    }

    private fun ByteArray.isJson(): Boolean {
        val first = firstOrNull { byte ->
            byte != SpaceByte && byte != TabByte && byte != CarriageReturnByte && byte != LineFeedByte
        } ?: return false
        if (first != ObjectStartByte && first != ArrayStartByte) return false
        return try {
            AudioJson.parseToJsonElement(String(this, Charsets.UTF_8)).let { true }
        } catch (_: SerializationException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun ByteArray.toWav(sampleRate: Int): ByteArray {
        val buffer = ByteBuffer.allocate(WavHeaderBytes + size).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".encodeToByteArray())
        buffer.putInt(WavHeaderBytes - 8 + size)
        buffer.put("WAVE".encodeToByteArray())
        buffer.put("fmt ".encodeToByteArray())
        buffer.putInt(WavFormatChunkBytes)
        buffer.putShort(PcmFormat.toShort())
        buffer.putShort(MonoChannels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * BytesPerPcmSample)
        buffer.putShort(BytesPerPcmSample.toShort())
        buffer.putShort(BitsPerPcmSample.toShort())
        buffer.put("data".encodeToByteArray())
        buffer.putInt(size)
        buffer.put(this)
        return buffer.array()
    }

    private fun Response.failure(): IOException {
        val detail = errorDetail()
        return IOException(if (detail == null) "HTTP $code" else "HTTP $code: $detail")
    }

    private fun Response.errorDetail(): String? {
        val source = body.source()
        source.request(MaxErrorBodyBytes.toLong())
        val bytes = source.buffer.readByteArray(minOf(source.buffer.size, MaxErrorBodyBytes.toLong()))
        val root = try {
            AudioJson.parseToJsonElement(String(bytes, Charsets.UTF_8)) as? JsonObject
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return null
        val error = root["error"]
        val detail = when (error) {
            is JsonObject -> error["message"].stringContent()
            is JsonPrimitive -> error.contentOrNull
            else -> root["message"].stringContent()
        } ?: return null
        return detail.replace(ControlCharacters, " ").trim().take(MaxErrorDetailLength).ifEmpty { null }
    }

    private fun JsonElement?.stringContent(): String? = (this as? JsonPrimitive)?.contentOrNull

    private companion object {
        const val AudioPcm = "audio/pcm"
        const val AudioWav = "audio/wav"
        const val HeyGenModelPrefix = "heygen/"
        const val HeyGenSampleRate = 44_100
        const val DefaultPcmSampleRate = 24_000
        const val BytesPerPcmSample = 2
        const val BitsPerPcmSample = 16
        const val PcmFormat = 1
        const val MonoChannels = 1
        const val WavHeaderBytes = 44
        const val WavFormatChunkBytes = 16
        const val MaxErrorBodyBytes = 4 * 1024
        const val MaxErrorDetailLength = 300
        val SpaceByte = ' '.code.toByte()
        val TabByte = '\t'.code.toByte()
        val CarriageReturnByte = '\r'.code.toByte()
        val LineFeedByte = '\n'.code.toByte()
        val ObjectStartByte = '{'.code.toByte()
        val ArrayStartByte = '['.code.toByte()
        val SupportedAudioMediaTypes = setOf(
            "audio/mpeg",
            AudioWav,
            "audio/ogg",
            "audio/opus",
            "audio/flac",
            AudioPcm,
        )
        val SpeechManagedFields = setOf(
            "model",
            "input",
            "output_delivery",
            "stream_format",
            "timestamp_granularities",
            "input_references",
            "separate_tracks",
            "provider",
        )
        val TranscriptionManagedFields = setOf("model", "file", "input_audio", "prompt", "provider")
        val JsonMediaType = "application/json".toMediaType()
        val AudioJson = Json { ignoreUnknownKeys = true }
        val ControlCharacters = Regex("\\p{Cntrl}+")
    }
}

@Serializable
private data class AudioGenerationTranscriptionResponse(val text: String)
