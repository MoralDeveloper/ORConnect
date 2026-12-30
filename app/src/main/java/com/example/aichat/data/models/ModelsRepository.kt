package com.example.aichat.data.models

import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.WebSearchMode
import com.example.aichat.data.settings.WebSearchModeCatalog
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.IOException

/**
 * One entry from the OpenRouter catalog. Variants such as `:free` are separate entries with their own [id].
 * [supportedParameters] lists the request parameters the model accepts, such as `tools`. [architecture] lists the
 * input types the model reads. [reasoning] is null for a model that does not reason, or is a dynamic router.
 */
@Serializable
data class OpenRouterModel(
    val id: String,
    val name: String = "",
    @SerialName("supported_parameters") val supportedParameters: List<String> = emptyList(),
    val architecture: ModelArchitecture = ModelArchitecture(),
    val reasoning: ModelReasoning? = null,
) {
    /** True when the model accepts the `tools` parameter, which lets it call the functions the app offers. */
    val supportsTools: Boolean get() = TOOLS_PARAMETER in supportedParameters

    /** True when the model reasons on every request, so reasoning cannot be turned off for it. */
    val reasoningMandatory: Boolean get() = reasoning?.mandatory == true

    /**
     * The reasoning efforts the model lists, highest first, for the reasoning effort menu. It is empty when the model
     * lists none. `none` is left out, because the reasoning setting turns reasoning off.
     */
    val reasoningEfforts: List<String>
        get() = reasoning?.supportedEfforts.orEmpty().filter { it != NoReasoningEffort }

    /**
     * The effort a request uses: [saved] when the model accepts it, else the model's default effort, else null, which
     * leaves the effort out of the request so OpenRouter applies its own default.
     */
    fun reasoningEffortFor(saved: String?): String? {
        val efforts = reasoningEfforts
        val default = reasoning?.defaultEffort
        return when {
            saved != null && saved in efforts -> saved
            default != null && default in efforts -> default
            else -> null
        }
    }

    /** True when the model accepts audio as input. */
    val supportsAudioInput: Boolean get() = AudioModality in architecture.inputModalities

    /** True when the model accepts images as input, so pictures can be sent with a message. */
    val supportsImageInput: Boolean get() = ImageModality in architecture.inputModalities

    /** True when the model accepts files, such as PDFs, as input. Only such a model can use the native PDF engine. */
    val supportsFileInput: Boolean get() = FileModality in architecture.inputModalities

    /** True when the model accepts video as input. */
    val supportsVideoInput: Boolean get() = VideoModality in architecture.inputModalities
}

/**
 * A provider that serves a model, as the model's endpoints list it. [name] is shown in the provider menu. [tag] is the
 * endpoint slug, such as `google-vertex/global`, that a request names to be sent to this provider only.
 */
data class ModelProvider(val name: String, val tag: String)

/** The input types a model reads, such as `text`, `image`, `audio`, or `file`. */
@Serializable
data class ModelArchitecture(
    @SerialName("input_modalities") val inputModalities: List<String> = emptyList(),
)

/**
 * The reasoning settings a model lists. [mandatory] is true when reasoning cannot be turned off, so a request that
 * turns it off is rejected. [defaultEnabled] is whether reasoning is on when a request does not set it, and is null
 * when the model does not list it. [supportedEfforts] lists the efforts the model accepts, highest first, and is null
 * when the model does not list any. [defaultEffort] is the effort used when none is sent. Other fields are not read.
 */
@Serializable
data class ModelReasoning(
    val mandatory: Boolean = false,
    @SerialName("default_enabled") val defaultEnabled: Boolean? = null,
    @SerialName("supported_efforts") val supportedEfforts: List<String>? = null,
    @SerialName("default_effort") val defaultEffort: String? = null,
)

private const val NoReasoningEffort = "none"

private const val TOOLS_PARAMETER = "tools"
private const val AudioModality = "audio"
private const val ImageModality = "image"
private const val FileModality = "file"
private const val VideoModality = "video"

/** The `native_tools` key that marks an endpoint which runs web search itself. */
private const val NativeWebSearchTool = "openrouter:web_search"

/** The `native_tools` key that marks an endpoint which runs web fetch itself. */
private const val NativeWebFetchTool = "openrouter:web_fetch"

@Serializable
private class ModelsPage(
    val data: List<OpenRouterModel> = emptyList(),
)

@Serializable
private class EndpointsPage(
    val data: EndpointsData,
)

@Serializable
private class EndpointsData(
    val endpoints: List<Endpoint> = emptyList(),
)

@Serializable
private class Endpoint(
    @SerialName("provider_name") val providerName: String? = null,
    val tag: String? = null,
    @SerialName("native_tools") val nativeTools: Map<String, JsonElement>? = null,
)

@Serializable
private class WebSearchModesPage(
    val data: WebSearchModesData,
)

@Serializable
private class WebSearchModesData(
    val engines: List<WebSearchEngineModes>,
)

@Serializable
private class WebSearchEngineModes(
    val id: String?,
    @SerialName("default_mode") val defaultMode: String?,
    val pricing: List<WebSearchModePricing>,
)

@Serializable
private class WebSearchModePricing(
    val mode: String?,
)

/**
 * The output types a catalog request asks for. [All] covers every model type, such as chat, image, and speech models.
 * [Transcription] lists only the models that turn speech into text.
 */
enum class OutputModality(val queryValue: String) {
    All("all"),
    Transcription("transcription"),
}

/**
 * Loads the OpenRouter model catalog. It asks the authenticated endpoint first, which lists the models the saved
 * key can use, and falls back to the public catalog when there is no key or the key is rejected.
 */
class ModelsRepository(
    private val settings: SettingsRepository,
    private val transport: ModelsTransport = HttpModelsTransport,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val webSearchModeCatalogMutex = Mutex()
    private var cachedWebSearchModeCatalog: WebSearchModeCatalog? = null

    suspend fun loadWebSearchModeCatalog(): WebSearchModeCatalog = webSearchModeCatalogMutex.withLock {
        cachedWebSearchModeCatalog?.let { return@withLock it }
        val apiKey = settings.loadOpenRouterKey()
        if (apiKey.isBlank()) return@withLock WebSearchModeCatalog.Fallback
        try {
            val body = transport.get(WebSearchModesUrl, bearerToken = apiKey)
            val page = json.decodeFromString<WebSearchModesPage>(body)
            WebSearchModeCatalog(
                page.data.engines.mapNotNull { engine ->
                    val id = engine.id ?: return@mapNotNull null
                    id to WebSearchModeCatalog.EngineModes(
                        modes = engine.pricing.mapNotNull { it.mode }.distinct().map(::WebSearchMode),
                        defaultMode = engine.defaultMode?.let(::WebSearchMode),
                    )
                }.toMap(),
            ).also { cachedWebSearchModeCatalog = it }
        } catch (error: IOException) {
            WebSearchModeCatalog.Fallback
        } catch (error: SerializationException) {
            WebSearchModeCatalog.Fallback
        }
    }

    /** Returns the catalog of [output] models. Throws [IOException] when neither endpoint can be read. */
    suspend fun loadModels(output: OutputModality = OutputModality.All): List<OpenRouterModel> {
        val apiKey = settings.loadOpenRouterKey()
        if (apiKey.isNotBlank()) {
            fetchOrNull(UserModelsPath, apiKey, output)?.let { return it }
        }
        return fetchAll(PublicModelsPath, bearerToken = null, output)
    }

    /**
     * True when at least one provider endpoint of [modelId] runs web search itself. Endpoints without that tool make
     * `native` fall back to Exa. Throws [IOException] when the list cannot be read, and [SerializationException] when
     * its response is not the expected shape.
     */
    suspend fun supportsNativeWebSearch(modelId: String): Boolean = supportsNativeTool(modelId, NativeWebSearchTool)

    /**
     * True when at least one provider endpoint of [modelId] runs web fetch itself. Endpoints without that tool make
     * `native` fall back to the `openrouter` engine. Throws [IOException] and [SerializationException] as
     * [supportsNativeWebSearch] does.
     */
    suspend fun supportsNativeWebFetch(modelId: String): Boolean = supportsNativeTool(modelId, NativeWebFetchTool)

    private suspend fun supportsNativeTool(modelId: String, nativeTool: String): Boolean =
        endpointsOf(modelId).any { endpoint -> nativeTool in (endpoint.nativeTools ?: emptyMap()) }

    /**
     * The providers that serve [modelId], one for each endpoint tag, in the order the endpoints are listed. When
     * several endpoints share the same provider name, the tag variant is appended to tell them apart, such as
     * "Mistral Contributor" and "Mistral Zdr" for `mistral/contributor` and `mistral/zdr`. Throws [IOException] when
     * the list cannot be read, and [SerializationException] when its response is not the expected shape.
     */
    suspend fun loadProviders(modelId: String): List<ModelProvider> {
        val providers = endpointsOf(modelId)
            .mapNotNull { endpoint ->
                val tag = endpoint.tag ?: return@mapNotNull null
                ModelProvider(name = endpoint.providerName ?: tag, tag = tag)
            }
            .distinctBy { it.tag }
        val duplicateNames = providers.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
        return providers.map { provider ->
            if (provider.name in duplicateNames) {
                val variant = provider.tag.substringAfter('/', "").replace('-', ' ').capitalizeWords()
                provider.copy(name = "${provider.name} $variant".trim())
            } else {
                provider
            }
        }
    }

    private fun String.capitalizeWords(): String =
        split(' ').joinToString(" ") { word ->
            word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }

    /**
     * The endpoints of [modelId]. The list is public, so no key is sent. Throws [IOException] when it cannot be read,
     * and [SerializationException] when its response is not the expected shape.
     */
    private suspend fun endpointsOf(modelId: String): List<Endpoint> {
        val body = transport.get("$BaseUrl/models/$modelId/endpoints", bearerToken = null)
        return json.decodeFromString<EndpointsPage>(body).data.endpoints
    }

    /** Like [fetchAll], but returns null when the endpoint fails, so the caller can fall back. */
    private suspend fun fetchOrNull(
        path: String,
        bearerToken: String,
        output: OutputModality,
    ): List<OpenRouterModel>? =
        try {
            fetchAll(path, bearerToken, output)
        } catch (error: IOException) {
            null
        } catch (error: SerializationException) {
            null
        }

    /**
     * Reads every page of [path] for [output] models, stopping at an empty page, a page with no new ids, or the
     * limit.
     */
    private suspend fun fetchAll(
        path: String,
        bearerToken: String?,
        output: OutputModality,
    ): List<OpenRouterModel> {
        val models = LinkedHashMap<String, OpenRouterModel>()
        var offset = 0
        repeat(MaxPages) {
            val url = "$BaseUrl$path?output_modalities=${output.queryValue}&limit=$PageSize&offset=$offset"
            val page = json.decodeFromString<ModelsPage>(transport.get(url, bearerToken)).data
            if (page.isEmpty()) return models.values.toList()
            val countBefore = models.size
            page.forEach { models.putIfAbsent(it.id, it) }
            if (models.size == countBefore) return models.values.toList()
            offset += page.size
        }
        return models.values.toList()
    }

    private companion object {
        const val BaseUrl = "https://openrouter.ai/api/v1"
        const val UserModelsPath = "/models/user"
        const val PublicModelsPath = "/models"
        const val WebSearchModesUrl = "https://openrouter.ai/api/v1/tools/openrouter:web_search"

        const val PageSize = 1000
        const val MaxPages = 10
    }
}
