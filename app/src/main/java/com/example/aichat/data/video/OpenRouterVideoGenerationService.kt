package com.example.aichat.data.video

import com.example.aichat.data.OpenRouterAttribution
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

fun interface VideoUrlTrust {
    fun allows(url: HttpUrl): Boolean

    companion object {
        val OpenRouter = VideoUrlTrust { url ->
            url.scheme == "https" &&
                url.username.isEmpty() &&
                url.password.isEmpty() &&
                (url.host == OpenRouterHost || url.host.endsWith(".$OpenRouterHost"))
        }

        val Localhost = VideoUrlTrust { url ->
            (url.scheme == "http" || url.scheme == "https") &&
                url.username.isEmpty() &&
                url.password.isEmpty() &&
                url.host in LocalhostNames
        }

        private const val OpenRouterHost = "openrouter.ai"
        private val LocalhostNames = setOf("localhost", "127.0.0.1", "::1", "[::1]")
    }
}

class OpenRouterVideoGenerationService(
    client: OkHttpClient,
    baseUrl: String = "https://openrouter.ai/api/v1",
    private val urlTrust: VideoUrlTrust = VideoUrlTrust.OpenRouter,
) : VideoGenerationService {
    private val client = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
    private val submitUrl = baseUrl.trimEnd('/') + "/videos"

    override suspend fun submit(
        apiKey: String,
        request: VideoGenerationRequest,
        idempotencyKey: String,
    ): VideoJob {
        val fields = buildJsonObject {
            put("model", request.model)
            put("prompt", request.prompt)
            request.parameters.forEach { (name, value) ->
                if (value !is JsonNull) put(name, value)
            }
        }
        val body = VideoJson.encodeToString(JsonElement.serializer(), fields)
        val httpRequest = authenticatedRequest(trusted(submitUrl), apiKey)
            .header("Idempotency-Key", idempotencyKey)
            .post(body.toRequestBody(JsonMediaType))
            .build()
        return execute(httpRequest) { response ->
            if (response.code != Accepted) throw response.failure()
            response.decodeJob()
        }
    }

    override suspend fun status(apiKey: String, pollingUrl: String): VideoJob {
        val request = authenticatedRequest(trusted(pollingUrl), apiKey).get().build()
        return execute(request) { response ->
            if (!response.isSuccessful) throw response.failure()
            response.decodeJob()
        }
    }

    override suspend fun download(apiKey: String, contentUrl: String, output: OutputStream) {
        val request = authenticatedRequest(trusted(contentUrl), apiKey).get().build()
        execute(request) { response ->
            if (response.code != HttpOk) throw response.failure()
            val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()
            if (!contentType.equals(VideoMp4, ignoreCase = true)) {
                throw IOException("Invalid video content type")
            }
            val copied = response.body.source().inputStream().use { input ->
                input.copyTo(output, DownloadChunkBytes)
            }
            if (copied == 0L) throw IOException("Empty video response")
        }
    }

    private fun authenticatedRequest(url: HttpUrl, apiKey: String): Request.Builder = Request.Builder()
        .url(url)
        .header("Authorization", "Bearer $apiKey")
        .apply { OpenRouterAttribution.headers.forEach { (name, value) -> header(name, value) } }

    private fun trusted(value: String): HttpUrl {
        val url = try {
            value.toHttpUrl()
        } catch (_: IllegalArgumentException) {
            throw IOException("Invalid video URL")
        }
        if (!urlTrust.allows(url)) throw IOException("Untrusted video URL")
        return url
    }

    private suspend fun <T> execute(request: Request, block: (Response) -> T): T = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            continuation.resumeWith(runCatching { call.execute().use(block) })
        }
    }

    private fun Response.decodeJob(): VideoJob {
        val body = body.string()
        return try {
            VideoJson.decodeFromString(VideoJob.serializer(), body)
        } catch (_: SerializationException) {
            throw IOException("Invalid video job response")
        } catch (_: IllegalArgumentException) {
            throw IOException("Invalid video job response")
        }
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
            VideoJson.parseToJsonElement(String(bytes, Charsets.UTF_8)) as? JsonObject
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
        const val Accepted = 202
        const val HttpOk = 200
        const val DownloadChunkBytes = 16 * 1024
        const val VideoMp4 = "video/mp4"
        const val MaxErrorBodyBytes = 4 * 1024
        const val MaxErrorDetailLength = 300
        val JsonMediaType = "application/json".toMediaType()
        val VideoJson = Json { ignoreUnknownKeys = true }
        val ControlCharacters = Regex("\\p{Cntrl}+")
    }
}
