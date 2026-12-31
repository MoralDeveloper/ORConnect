package com.example.aichat.data.image

import com.example.aichat.data.OpenRouterAttribution
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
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
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

fun interface ImageUrlTrust {
    fun allows(url: HttpUrl): Boolean

    companion object {
        val OpenRouter = ImageUrlTrust { url ->
            url.scheme == "https" &&
                url.username.isEmpty() &&
                url.password.isEmpty() &&
                (url.host == OpenRouterHost || url.host.endsWith(".$OpenRouterHost"))
        }

        val Localhost = ImageUrlTrust { url ->
            (url.scheme == "http" || url.scheme == "https") &&
                url.username.isEmpty() &&
                url.password.isEmpty() &&
                url.host in LocalhostNames
        }

        private const val OpenRouterHost = "openrouter.ai"
        private val LocalhostNames = setOf("localhost", "127.0.0.1", "::1", "[::1]")
    }
}

class OpenRouterImageGenerationService(
    client: OkHttpClient,
    baseUrl: String = "https://openrouter.ai/api/v1",
    private val urlTrust: ImageUrlTrust = ImageUrlTrust.OpenRouter,
) : ImageGenerationService {
    private val client = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
    private val imagesUrl = baseUrl.trimEnd('/') + "/images"

    override suspend fun generate(
        apiKey: String,
        request: ImageGenerationRequest,
    ): List<ImageGenerationResult> {
        val fields = buildJsonObject {
            put("model", request.model)
            put("prompt", request.prompt)
            request.parameters.forEach { (name, value) ->
                if (value !is JsonNull && name !in ManagedFields) put(name, value)
            }
            put("response_format", "b64_json")
            put("stream", false)
        }
        val body = ImageJson.encodeToString(JsonElement.serializer(), fields)
        val httpRequest = authenticatedRequest(trusted(imagesUrl), apiKey)
            .post(body.toRequestBody(JsonMediaType))
            .build()
        return execute(httpRequest) { response ->
            if (response.code != HttpOk) throw response.failure()
            response.decodeImages()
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
            throw IOException("Invalid image URL")
        }
        if (!urlTrust.allows(url)) throw IOException("Untrusted image URL")
        return url
    }

    private suspend fun <T> execute(request: Request, block: (Response) -> T): T = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            continuation.resumeWith(runCatching { call.execute().use(block) })
        }
    }

    private fun Response.decodeImages(): List<ImageGenerationResult> {
        val body = body.string()
        val decoded = try {
            ImageJson.decodeFromString(ImageResponse.serializer(), body)
        } catch (_: SerializationException) {
            throw IOException("Invalid image response")
        } catch (_: IllegalArgumentException) {
            throw IOException("Invalid image response")
        }
        if (decoded.data.isEmpty()) throw IOException("Invalid image response")
        return decoded.data.map { image ->
            val content = image.b64Json
            if (content.isNullOrBlank()) throw IOException("Invalid image response")
            val mediaType = (image.mediaType ?: DefaultMediaType).lowercase()
            if (!SafeImageMediaType.matches(mediaType)) throw IOException("Invalid image media type")
            ImageGenerationResult("data:$mediaType;base64,$content")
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
            ImageJson.parseToJsonElement(String(bytes, Charsets.UTF_8)) as? JsonObject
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
        const val HttpOk = 200
        const val DefaultMediaType = "image/png"
        const val MaxErrorBodyBytes = 4 * 1024
        const val MaxErrorDetailLength = 300
        val ManagedFields = setOf("model", "prompt", "response_format", "stream")
        val JsonMediaType = "application/json".toMediaType()
        val ImageJson = Json { ignoreUnknownKeys = true }
        val ControlCharacters = Regex("\\p{Cntrl}+")
        val SafeImageMediaType = Regex("^image/[a-z0-9][a-z0-9.+_-]*$", RegexOption.IGNORE_CASE)
    }
}

@Serializable
private data class ImageResponse(
    val created: Long,
    val data: List<ImageResponseItem>,
)

@Serializable
private data class ImageResponseItem(
    @SerialName("b64_json") val b64Json: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
    val url: String? = null,
)
