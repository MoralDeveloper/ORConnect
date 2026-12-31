package com.example.aichat.data.models

import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.WebSearchMode
import com.example.aichat.data.settings.WebSearchModeCatalog
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
    val endpoints: List<String> = emptyList(),
    @SerialName("video_generation") val videoGeneration: VideoGenerationCapabilities? = null,
    @SerialName("image_generation") val imageGeneration: ImageGenerationCapabilities? = null,
    @SerialName("audio_generation") val audioGeneration: AudioGenerationCapabilities? = null,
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

    val hasAudioGenerationSignals: Boolean
        get() = supportsSpeechGeneration ||
            (TranscriptionModality in architecture.outputModalities && AudioTranscriptionEndpoint in endpoints)

    val supportsSpeechGeneration: Boolean
        get() = SpeechModality in architecture.outputModalities && AudioSpeechEndpoint in endpoints

    val supportsTextToSpeechGeneration: Boolean
        get() = supportsSpeechGeneration && TextModality in architecture.inputModalities

    val supportsAudioTranscription: Boolean
        get() = supportsAudioInput && TranscriptionModality in architecture.outputModalities &&
            AudioTranscriptionEndpoint in endpoints

    val supportsAudioOutput: Boolean get() = AudioModality in architecture.outputModalities

    val isUnsupportedAudioModel: Boolean
        get() = (supportsAudioOutput && !supportsSpeechGeneration && !supportsAudioTranscription) ||
            (SpeechModality in architecture.outputModalities && !supportsSpeechGeneration) ||
            (TranscriptionModality in architecture.outputModalities && !supportsAudioTranscription) ||
            endpoints.any { endpoint ->
                UnsupportedAudioEndpointParts.any { part -> endpoint.contains(part, ignoreCase = true) }
            }

    val audioParameters: Map<String, ParameterDescriptor>
        get() {
            val generation = audioGeneration ?: return emptyMap()
            val descriptor = if (supportsAudioTranscription) {
                generation.outputModalities.firstOrNull { it.type == TranscriptionModality }
                    ?: generation.outputModalities.firstOrNull { it.type == SpeechModality }
            } else {
                generation.outputModalities.firstOrNull { it.type == SpeechModality }
            } ?: return emptyMap()
            val excluded = when (descriptor.type) {
                SpeechModality -> ExcludedAudioParameters + TimestampGranularitiesParameter
                TranscriptionModality -> ExcludedAudioParameters + ExcludedTranscriptionParameters
                else -> ExcludedAudioParameters
            }
            return descriptor.supportedParameters.filterKeys { it !in excluded }
        }

    /** True when the model accepts images as input, so pictures can be sent with a message. */
    val supportsImageInput: Boolean get() = ImageModality in architecture.inputModalities

    /** True when the model accepts files, such as PDFs, as input. Only such a model can use the native PDF engine. */
    val supportsFileInput: Boolean get() = FileModality in architecture.inputModalities

    /** True when the model accepts video as input. */
    val supportsVideoInput: Boolean get() = VideoModality in architecture.inputModalities

    val hasVideoGenerationSignals: Boolean
        get() = VideoModality in architecture.outputModalities && VideoGenerationEndpoint in endpoints

    val supportsVideoGeneration: Boolean
        get() = hasVideoGenerationSignals && videoGeneration != null

    val supportsTextToVideoGeneration: Boolean
        get() = supportsVideoGeneration &&
            videoGeneration?.requiredInputModalities?.all { it == TextModality } == true

    val videoParameters: Map<String, ParameterDescriptor>
        get() = videoGeneration?.outputModalities
            ?.firstOrNull { it.type == VideoModality }
            ?.supportedParameters
            .orEmpty()

    val hasImageGenerationSignals: Boolean
        get() = ImageModality in architecture.outputModalities &&
            (ImageGenerationEndpoint in endpoints || imageGeneration != null)

    val supportsImageGeneration: Boolean
        get() = hasImageGenerationSignals && imageGeneration != null

    val supportsTextToImageGeneration: Boolean
        get() = supportsImageGeneration &&
            imageGeneration?.inputModalities?.any { it.type == TextModality } == true &&
            (imageGeneration.supportedParameters[InputReferencesParameter]?.min ?: 0.0) < 1.0

    internal val catalogImageParameters: Map<String, ParameterDescriptor>
        get() = imageGeneration?.outputModalities
            ?.firstOrNull { it.type == ImageModality }
            ?.supportedParameters
            .orEmpty()

    val imageParameters: Map<String, ParameterDescriptor>
        get() {
            val generation = imageGeneration ?: return emptyMap()
            val catalog = catalogImageParameters
            val endpointRanges = generation.endpointParameterRanges.mapValues { (name, range) ->
                catalog[name]?.copy(min = range.min, max = range.max) ?: range
            }
            return (catalog + endpointRanges + generation.endpointDescriptors).filterKeys {
                it !in ExcludedImageParameters &&
                    (it != ImageCountParameter || generation.singleImageOnly != true)
            }
        }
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
    @SerialName("output_modalities") val outputModalities: List<String> = emptyList(),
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

@Serializable
data class ImageGenerationCapabilities(
    @SerialName("input_modalities") val inputModalities: List<ModalityDescriptor> = emptyList(),
    @SerialName("output_modalities") val outputModalities: List<ModalityDescriptor> = emptyList(),
    @SerialName("supported_parameters") val supportedParameters: Map<String, ParameterDescriptor> = emptyMap(),
    @SerialName("allowed_passthrough_parameters") val allowedPassthroughParameters: List<String> = emptyList(),
    @SerialName("supports_streaming") val supportsStreaming: Boolean = false,
    @Transient val singleImageOnly: Boolean? = null,
    @Transient val endpointParameterRanges: Map<String, ParameterDescriptor> = emptyMap(),
    @Transient val endpointDescriptors: Map<String, ParameterDescriptor> = emptyMap(),
)

data class ImageEndpointParameters(
    val singleImageOnly: Boolean?,
    val parameterRanges: Map<String, ParameterDescriptor>,
    val descriptors: Map<String, ParameterDescriptor> = emptyMap(),
)

@Serializable
data class AudioGenerationCapabilities(
    @SerialName("input_modalities") val inputModalities: List<ModalityDescriptor> = emptyList(),
    @SerialName("output_modalities") val outputModalities: List<ModalityDescriptor> = emptyList(),
)

@Serializable
data class VideoGenerationCapabilities(
    @SerialName("required_input_modalities") val requiredInputModalities: List<String> = emptyList(),
    @SerialName("input_modalities") val inputModalities: List<ModalityDescriptor> = emptyList(),
    @SerialName("output_modalities") val outputModalities: List<ModalityDescriptor> = emptyList(),
    @SerialName("pricing_skus") val pricingSkus: Map<String, String>? = null,
    @SerialName("allowed_passthrough_parameters") val allowedPassthroughParameters: List<String> = emptyList(),
    @SerialName("supported_durations") val supportedDurations: List<Int>? = null,
    @SerialName("supported_resolutions") val supportedResolutions: List<String>? = null,
    @SerialName("supported_aspect_ratios") val supportedAspectRatios: List<String>? = null,
    @SerialName("supported_sizes") val supportedSizes: List<String>? = null,
    @SerialName("supported_frame_images") val supportedFrameImages: List<String>? = null,
    @SerialName("supported_qualities") val supportedQualities: List<String>? = null,
    @SerialName("supported_tasks") val supportedTasks: List<String>? = null,
    @SerialName("generate_audio") val generateAudio: Boolean? = null,
    val seed: Boolean? = null,
    val creativity: List<Int>? = null,
    @SerialName("upscale_factor") val upscaleFactor: UpscaleFactor? = null,
)

@Serializable
data class ModalityDescriptor(
    val type: String = "",
    @SerialName("supported_parameters") val supportedParameters: Map<String, ParameterDescriptor> = emptyMap(),
)

@Serializable
data class ParameterDescriptor(
    val type: String = "",
    val values: List<JsonElement> = emptyList(),
    val default: JsonElement? = null,
    val min: Double? = null,
    val max: Double? = null,
    val items: ParameterDescriptor? = null,
    @SerialName("max_items") val maxItems: Int? = null,
)

@Serializable
data class UpscaleFactor(
    val min: Double? = null,
    val max: Double? = null,
)

private const val NoReasoningEffort = "none"

private const val TOOLS_PARAMETER = "tools"
private const val AudioModality = "audio"
private const val SpeechModality = "speech"
private const val TranscriptionModality = "transcription"
private const val ImageModality = "image"
private const val FileModality = "file"
private const val TextModality = "text"
private const val VideoModality = "video"
private const val VideoGenerationEndpoint = "/api/v1/videos"
private const val ImageGenerationEndpoint = "/api/v1/images"
private const val AudioSpeechEndpoint = "/api/v1/audio/speech"
private const val AudioTranscriptionEndpoint = "/api/v1/audio/transcriptions"
private const val TimestampGranularitiesParameter = "timestamp_granularities"
private const val InputReferencesParameter = "input_references"
private const val ImageCountParameter = "n"
internal const val ImageOutputFormatParameter = "output_format"
internal const val ImageOutputCompressionParameter = "output_compression"
internal const val ImageFrameCountParameter = "frame_count"
internal const val ImageFrameDurationMsParameter = "frame_duration_ms"
internal const val GifImageOutputFormat = "gif"
internal val EndpointImageParameterNames = listOf(
    ImageCountParameter,
    ImageOutputFormatParameter,
    ImageOutputCompressionParameter,
    ImageFrameCountParameter,
    ImageFrameDurationMsParameter,
)
private val RangedEndpointImageParameterNames = listOf(ImageCountParameter, ImageOutputCompressionParameter)
private val GifFrameEndpointImageParameterNames = listOf(
    ImageFrameCountParameter,
    ImageFrameDurationMsParameter,
)
private val ExcludedImageParameters = setOf(
    "response_format",
    "stream",
    "input_references",
    "image_edit_details",
    "markup",
    "provider",
)
private val ExcludedAudioParameters = setOf(
    "model",
    "input",
    "file",
    "input_audio",
    "prompt",
    "provider",
    "user",
    "session_id",
    "trace",
    "stream_format",
    "output_delivery",
    "input_references",
    "separate_tracks",
)
private val ExcludedTranscriptionParameters = setOf("response_format", "timestamp_granularities", "diarize")
private val UnsupportedAudioEndpointParts = listOf("realtime", "music")

/** The `native_tools` key that marks an endpoint which runs web search itself. */
private const val NativeWebSearchTool = "openrouter:web_search"

/** The `native_tools` key that marks an endpoint which runs web fetch itself. */
private const val NativeWebFetchTool = "openrouter:web_fetch"

@Serializable
private class ModelsPage(
    val data: List<OpenRouterModel> = emptyList(),
)

@Serializable
private class VideoModelsPage(
    val data: List<JsonElement> = emptyList(),
)

@Serializable
private class ImageModelsPage(
    val data: List<JsonElement> = emptyList(),
)

@Serializable
private class AudioModelsPage(
    val data: List<JsonElement> = emptyList(),
)

@Serializable
private class AudioGenerationModelMetadata(
    val id: String,
    val name: String = "",
)

@Serializable
private class ImageGenerationModelMetadata(
    val id: String,
    val name: String = "",
    val architecture: ModelArchitecture = ModelArchitecture(),
)

@Serializable
private class ImageGenerationEndpointsPage(
    val endpoints: List<ImageGenerationEndpointMetadata> = emptyList(),
)

@Serializable
private class ImageGenerationEndpointMetadata(
    @SerialName("supported_parameters") val supportedParameters: Map<String, JsonElement> = emptyMap(),
)

private data class CatalogFetch(
    val models: List<OpenRouterModel>,
    val authenticated: Boolean,
)

private data class DedicatedImageModel(
    val id: String,
    val name: String,
    val architecture: ModelArchitecture,
    val capabilities: ImageGenerationCapabilities,
)

@Serializable
private class VideoGenerationModelId(
    val id: String,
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
    Speech("speech"),
    Image("image"),
    Video("video"),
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
    suspend fun loadModels(output: OutputModality = OutputModality.All): List<OpenRouterModel> =
        loadModels(fetchCatalog(output), output)

    private suspend fun loadModels(catalog: CatalogFetch, output: OutputModality): List<OpenRouterModel> {
        val models = filterCatalogModels(catalog.models, output)
        if (output == OutputModality.Image) {
            val generalById = models.associateBy { it.id }
            return fetchImageGenerationModels().mapNotNull { dedicated ->
                if (catalog.authenticated && dedicated.id !in generalById) return@mapNotNull null
                val dedicatedModel = OpenRouterModel(
                    id = dedicated.id,
                    name = dedicated.name,
                    architecture = dedicated.architecture,
                    imageGeneration = dedicated.capabilities,
                )
                val model = generalById[dedicated.id]?.copy(imageGeneration = dedicated.capabilities)
                    ?: dedicatedModel
                model.takeIf { it.supportsImageGeneration }
            }
        }
        if (output != OutputModality.Video) return models

        val dedicatedModels = fetchVideoGenerationCapabilities()
        return models.mapNotNull { model ->
            if (!model.hasVideoGenerationSignals) return@mapNotNull null
            val capabilities = dedicatedModels[model.id] ?: return@mapNotNull null
            model.copy(videoGeneration = capabilities)
        }
    }

    private fun filterCatalogModels(
        models: List<OpenRouterModel>,
        output: OutputModality,
    ): List<OpenRouterModel> = models.filterNot { model ->
        model.isUnsupportedAudioModel
    }.filter { model ->
        when (output) {
            OutputModality.All -> true
            OutputModality.Speech -> model.supportsSpeechGeneration
            OutputModality.Transcription -> model.supportsAudioTranscription
            OutputModality.Image, OutputModality.Video -> true
        }
    }

    suspend fun loadModelsWithVideoCapabilities(): List<OpenRouterModel> {
        val models = loadModels(OutputModality.All)
        val videoModels = try {
            loadModels(OutputModality.Video).filter { it.supportsTextToVideoGeneration }
        } catch (_: IOException) {
            emptyList()
        } catch (_: SerializationException) {
            emptyList()
        }
        if (videoModels.isEmpty()) return models
        val videoById = videoModels.associateBy { it.id }
        val merged = models.map { model ->
            val video = videoById[model.id] ?: return@map model
            model.copy(
                architecture = video.architecture,
                endpoints = video.endpoints,
                videoGeneration = video.videoGeneration,
            )
        }
        val mergedIds = merged.mapTo(HashSet()) { it.id }
        return merged + videoModels.filterNot { it.id in mergedIds }
    }

    suspend fun loadModelsWithGenerationCapabilities(): List<OpenRouterModel> {
        val allCatalog = fetchCatalog(OutputModality.All)
        val models = allCatalog.models
        val imageModels = try {
            loadModels(fetchCatalog(OutputModality.Image), OutputModality.Image)
                .filter { it.supportsTextToImageGeneration }
        } catch (_: IOException) {
            emptyList()
        } catch (_: SerializationException) {
            emptyList()
        }
        val videoModels = try {
            loadModels(fetchCatalog(OutputModality.Video), OutputModality.Video)
                .filter { it.supportsTextToVideoGeneration }
        } catch (_: IOException) {
            emptyList()
        } catch (_: SerializationException) {
            emptyList()
        }
        val speechModels = try {
            fetchAudioGenerationModels(SpeechModelsUrl, AudioSpeechEndpoint)
                .filter { it.supportsTextToSpeechGeneration }
        } catch (_: IOException) {
            emptyList()
        } catch (_: SerializationException) {
            emptyList()
        }
        val transcriptionModels = try {
            fetchAudioGenerationModels(TranscriptionModelsUrl, AudioTranscriptionEndpoint)
                .filter { it.supportsAudioTranscription }
        } catch (_: IOException) {
            emptyList()
        } catch (_: SerializationException) {
            emptyList()
        }
        val merged = LinkedHashMap<String, OpenRouterModel>()
        models.forEach { merged[it.id] = it }
        val catalogIds = allCatalog.models.mapTo(HashSet()) { it.id }
        (imageModels + videoModels + speechModels + transcriptionModels).forEach { dedicated ->
            if (allCatalog.authenticated && dedicated.id !in catalogIds) return@forEach
            val existing = merged[dedicated.id]
            merged[dedicated.id] = existing?.mergedWithGenerationMetadata(dedicated) ?: dedicated
        }
        return filterCatalogModels(merged.values.toList(), OutputModality.All)
    }

    /**
     * True when at least one provider endpoint of [modelId] runs web search itself. Endpoints without that tool make
     * `native` fall back to Exa. Throws [IOException] and [SerializationException] when the list cannot be read.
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

    suspend fun loadImageEndpointParameters(modelId: String): ImageEndpointParameters {
        val body = transport.get("$ImageModelsUrl/$modelId/endpoints", bearerToken = null)
        val endpoints = json.decodeFromString<ImageGenerationEndpointsPage>(body).endpoints
        val parameters = endpoints.map { endpoint ->
            endpoint.supportedParameters.mapValues { (_, element) ->
                decodeEndpointParameter(element)
            }
        }
        val counts = parameters.mapNotNull { it[ImageCountParameter] }
        val singleImageOnly = if (
            endpoints.isEmpty() ||
            counts.size != endpoints.size ||
            counts.any { it.min == null || it.max == null }
        ) {
            null
        } else {
            counts.all { it.min == 1.0 && it.max == 1.0 }
        }
        val parameterRanges = RangedEndpointImageParameterNames.mapNotNull { name ->
            uniformIntegerRange(parameters.map { it[name] })?.let { range -> name to range }
        }.toMap()
        val gifFrameRanges = if (parameters.isNotEmpty() && parameters.all { it.supportsGifOutputFormat() }) {
            GifFrameEndpointImageParameterNames.mapNotNull { name ->
                uniformIntegerRange(parameters.map { it[name] })?.let { range -> name to range }
            }.toMap()
        } else {
            emptyMap()
        }
        val outputFormat = uniformEndpointDescriptor(
            parameters.map { it[ImageOutputFormatParameter] },
        )?.let { descriptor -> mapOf(ImageOutputFormatParameter to descriptor) }.orEmpty()
        return ImageEndpointParameters(singleImageOnly, parameterRanges, outputFormat + gifFrameRanges)
    }

    private fun uniformEndpointDescriptor(descriptors: List<ParameterDescriptor?>): ParameterDescriptor? {
        val values = descriptors.filterNotNull()
        if (values.isEmpty() || values.size != descriptors.size) return null
        val first = values.first()
        return first.takeIf { candidate -> values.all { it == candidate } }
    }

    private fun Map<String, ParameterDescriptor?>.supportsGifOutputFormat(): Boolean =
        this[ImageOutputFormatParameter]?.values.orEmpty().any {
            it is JsonPrimitive && it.content == GifImageOutputFormat
        }

    private fun decodeEndpointParameter(element: JsonElement): ParameterDescriptor? {
        val obj = element as? JsonObject ?: return null
        if (obj["min"]?.isJsonNumber() == false || obj["max"]?.isJsonNumber() == false) return null
        return runCatching {
            json.decodeFromJsonElement(ParameterDescriptor.serializer(), element)
        }.getOrNull()
    }

    private fun JsonElement.isJsonNumber(): Boolean =
        this is JsonPrimitive && !isString && content.toDoubleOrNull() != null

    private fun uniformIntegerRange(descriptors: List<ParameterDescriptor?>): ParameterDescriptor? {
        val values = descriptors.filterNotNull()
        if (values.isEmpty() || values.size != descriptors.size) return null
        val first = values.first()
        val min = first.min ?: return null
        val max = first.max ?: return null
        if (
            !min.isFinite() ||
            !max.isFinite() ||
            min > max ||
            min % 1.0 != 0.0 ||
            max % 1.0 != 0.0 ||
            values.any {
                val type = it.type
                !type.equals("range", ignoreCase = true) && !type.equals("integer", ignoreCase = true)
            } ||
            values.any { it.min != min || it.max != max }
        ) {
            return null
        }
        return ParameterDescriptor(type = "integer", min = min, max = max)
    }

    private suspend fun fetchImageGenerationModels(): List<DedicatedImageModel> {
        val body = transport.get(ImageModelsUrl, bearerToken = null)
        val page = json.decodeFromString<ImageModelsPage>(body)
        return page.data.map { element ->
            val metadata = json.decodeFromJsonElement(ImageGenerationModelMetadata.serializer(), element)
            val capabilities = json.decodeFromJsonElement(ImageGenerationCapabilities.serializer(), element)
            val inputModalities = metadata.architecture.inputModalities +
                capabilities.inputModalities.map { it.type }
            val outputModalities = metadata.architecture.outputModalities +
                capabilities.outputModalities.map { it.type }
            val architecture = ModelArchitecture(
                inputModalities = inputModalities.distinct(),
                outputModalities = outputModalities.distinct(),
            )
            DedicatedImageModel(metadata.id, metadata.name, architecture, capabilities)
        }
    }

    private suspend fun fetchAudioGenerationModels(
        url: String,
        endpoint: String,
    ): List<OpenRouterModel> {
        val body = transport.get(url, bearerToken = null)
        val page = json.decodeFromString<AudioModelsPage>(body)
        return page.data.map { element ->
            val metadata = json.decodeFromJsonElement(AudioGenerationModelMetadata.serializer(), element)
            val capabilities = json.decodeFromJsonElement(AudioGenerationCapabilities.serializer(), element)
            OpenRouterModel(
                id = metadata.id,
                name = metadata.name,
                architecture = ModelArchitecture(
                    inputModalities = capabilities.inputModalities.map { it.type }.distinct(),
                    outputModalities = capabilities.outputModalities.map { it.type }.distinct(),
                ),
                endpoints = listOf(endpoint),
                audioGeneration = capabilities,
            )
        }
    }

    private fun OpenRouterModel.mergedWithGenerationMetadata(other: OpenRouterModel): OpenRouterModel = copy(
        name = name.ifBlank { other.name },
        supportedParameters = supportedParameters.ifEmpty { other.supportedParameters },
        architecture = ModelArchitecture(
            inputModalities = (architecture.inputModalities + other.architecture.inputModalities).distinct(),
            outputModalities = (architecture.outputModalities + other.architecture.outputModalities).distinct(),
        ),
        reasoning = reasoning ?: other.reasoning,
        endpoints = (endpoints + other.endpoints).distinct(),
        videoGeneration = other.videoGeneration ?: videoGeneration,
        imageGeneration = other.imageGeneration ?: imageGeneration,
        audioGeneration = other.audioGeneration ?: audioGeneration,
    )

    private suspend fun fetchVideoGenerationCapabilities(): Map<String, VideoGenerationCapabilities> {
        val body = transport.get(VideoModelsUrl, bearerToken = null)
        val page = json.decodeFromString<VideoModelsPage>(body)
        return page.data.associate { element ->
            val id = json.decodeFromJsonElement(VideoGenerationModelId.serializer(), element).id
            id to json.decodeFromJsonElement(VideoGenerationCapabilities.serializer(), element)
        }
    }

    private suspend fun fetchCatalog(output: OutputModality): CatalogFetch {
        val apiKey = settings.loadOpenRouterKey()
        if (apiKey.isNotBlank()) {
            val authenticated = fetchOrNull(UserModelsPath, apiKey, output)
            if (authenticated != null) return CatalogFetch(authenticated, authenticated = true)
        }
        return CatalogFetch(fetchAll(PublicModelsPath, bearerToken = null, output), authenticated = false)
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
        const val ImageModelsUrl = "https://openrouter.ai/api/v1/images/models"
        const val VideoModelsUrl = "https://openrouter.ai/api/v1/videos/models"
        const val SpeechModelsUrl = "https://openrouter.ai/api/v1/audio/speech/models"
        const val TranscriptionModelsUrl = "https://openrouter.ai/api/v1/audio/transcriptions/models"

        const val PageSize = 1000
        const val MaxPages = 10
    }
}
