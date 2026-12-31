package com.example.aichat.data.models

import android.content.Context
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.data.settings.WebSearchMode
import com.example.aichat.data.settings.WebSearchModeCatalog
import com.example.aichat.data.settings.testSecretCipher
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class ModelsRepositoryTest {

    private val settings = SettingsRepository(
        RuntimeEnvironment.getApplication()
            .getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE),
        testSecretCipher(),
    )

    @Test
    fun withoutAKeyTheRepositoryReadsOnlyThePublicCatalog() {
        val transport = FakeTransport { url, _ -> firstPage(url, "openai/gpt-4o") }
        val repository = ModelsRepository(settings, transport)

        val models = runBlocking { repository.loadModels() }

        assertEquals(listOf("openai/gpt-4o"), models.map { it.id })
        assertEquals(true, transport.requests.all { it.url.startsWith("$PUBLIC_URL?") })
        assertEquals(true, transport.requests.all { it.bearerToken == null })
    }

    @Test
    fun aWorkingKeyUsesTheAuthenticatedCatalog() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        val transport = FakeTransport { url, token ->
            if (url.startsWith(USER_URL) && token == "sk-or-v1-valid") firstPage(url, "mine/model") else ""
        }
        val repository = ModelsRepository(settings, transport)

        val models = runBlocking { repository.loadModels() }

        assertEquals(listOf("mine/model"), models.map { it.id })
        assertEquals(false, transport.requests.any { it.url.startsWith("$PUBLIC_URL?") })
    }

    @Test
    fun aRejectedKeyFallsBackToThePublicCatalog() {
        settings.saveOpenRouterKey("sk-or-v1-invalid")
        val transport = FakeTransport { url, _ ->
            if (url.startsWith(USER_URL)) throw HttpStatusException(401) else firstPage(url, "public/model")
        }
        val repository = ModelsRepository(settings, transport)

        val models = runBlocking { repository.loadModels() }

        assertEquals(listOf("public/model"), models.map { it.id })
        assertEquals(null, transport.requests.last().bearerToken)
    }

    @Test
    fun anUnreadableAuthenticatedResponseFallsBackToThePublicCatalog() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        val transport = FakeTransport { url, _ ->
            if (url.startsWith(USER_URL)) "<html>not json</html>" else firstPage(url, "public/model")
        }
        val repository = ModelsRepository(settings, transport)

        val models = runBlocking { repository.loadModels() }

        assertEquals(listOf("public/model"), models.map { it.id })
    }

    @Test
    fun everyPageIsReadUntilAnEmptyPage() {
        val transport = FakeTransport { url, _ ->
            when {
                url.contains("offset=0") -> catalogJson("a/one", "a/two")
                url.contains("offset=2") -> catalogJson("a/three")
                else -> catalogJson()
            }
        }
        val repository = ModelsRepository(settings, transport)

        val models = runBlocking { repository.loadModels() }

        assertEquals(listOf("a/one", "a/two", "a/three"), models.map { it.id })
        assertEquals(listOf(0, 2, 3), transport.requests.map { offsetOf(it.url) })
    }

    @Test
    fun aPageWithOnlyKnownIdsStopsPagingAndKeepsEachIdOnce() {
        val transport = FakeTransport { _, _ -> catalogJson("a/one", "a/two") } // same page for every offset
        val repository = ModelsRepository(settings, transport)

        val models = runBlocking { repository.loadModels() }

        assertEquals(listOf("a/one", "a/two"), models.map { it.id })
        assertEquals(2, transport.requests.size)
    }

    @Test
    fun theRequestAsksForAllOutputModalitiesInOnePage() {
        val transport = FakeTransport { _, _ -> catalogJson() }

        runBlocking { ModelsRepository(settings, transport).loadModels() }

        assertEquals(
            "$PUBLIC_URL?output_modalities=all&limit=1000&offset=0",
            transport.requests.single().url,
        )
    }

    @Test
    fun theTranscriptionCatalogAsksForTranscriptionModelsOnly() {
        val transport = FakeTransport { _, _ -> catalogJson() }

        runBlocking { ModelsRepository(settings, transport).loadModels(OutputModality.Transcription) }

        assertEquals(
            "$PUBLIC_URL?output_modalities=transcription&limit=1000&offset=0",
            transport.requests.single().url,
        )
    }

    @Test
    fun aModelSupportsToolsWhenTheCatalogListsTheToolsParameter() {
        val transport = FakeTransport { url, _ ->
            if (url.contains("offset=0")) {
                """{"data":[
                    {"id":"a/tools","name":"Tools","supported_parameters":["temperature","tools"]},
                    {"id":"a/plain","name":"Plain","supported_parameters":["temperature"]},
                    {"id":"a/unlisted","name":"Unlisted"}
                ]}"""
            } else {
                catalogJson()
            }
        }

        val models = runBlocking { ModelsRepository(settings, transport).loadModels() }

        assertEquals(listOf(true, false, false), models.map { it.supportsTools })
        assertEquals(listOf("temperature", "tools"), models.first().supportedParameters)
    }

    @Test
    fun aModelAcceptsAudioInputWhenTheCatalogListsAudioAsAnInputType() {
        val transport = FakeTransport { url, _ ->
            if (url.contains("offset=0")) {
                """{"data":[
                    {"id":"a/audio","name":"Audio","architecture":{
                        "modality":"text+audio->text","input_modalities":["text","audio"],"tokenizer":"Other"}},
                    {"id":"a/text","name":"Text","architecture":{"input_modalities":["text","image"]}},
                    {"id":"a/unlisted","name":"Unlisted"}
                ]}"""
            } else {
                catalogJson()
            }
        }

        val models = runBlocking { ModelsRepository(settings, transport).loadModels() }

        assertEquals(listOf(true, false, false), models.map { it.supportsAudioInput })
    }

    @Test
    fun aModelAcceptsFilesWhenTheCatalogListsFileAsAnInputType() {
        val transport = FakeTransport { url, _ ->
            if (url.contains("offset=0")) {
                """{"data":[
                    {"id":"a/pdf","name":"Pdf","architecture":{"input_modalities":["text","image","file"]}},
                    {"id":"a/text","name":"Text","architecture":{"input_modalities":["text","image"]}},
                    {"id":"a/unlisted","name":"Unlisted"}
                ]}"""
            } else {
                catalogJson()
            }
        }

        val models = runBlocking { ModelsRepository(settings, transport).loadModels() }

        assertEquals(listOf(true, false, false), models.map { it.supportsFileInput })
    }

    @Test
    fun aModelAcceptsVideoWhenTheCatalogListsVideoAsAnInputType() {
        val transport = FakeTransport { url, _ ->
            if (url.contains("offset=0")) {
                """{"data":[
                    {"id":"a/video","name":"Video","architecture":{"input_modalities":["text","image","video"]}},
                    {"id":"a/text","name":"Text","architecture":{"input_modalities":["text","image"]}},
                    {"id":"a/unlisted","name":"Unlisted"}
                ]}"""
            } else {
                catalogJson()
            }
        }

        val models = runBlocking { ModelsRepository(settings, transport).loadModels() }

        assertEquals(listOf(true, false, false), models.map { it.supportsVideoInput })
    }

    @Test
    fun videoGenerationRequiresBothCatalogSignals() {
        val videoArchitecture = ModelArchitecture(outputModalities = listOf("video"))
        val models = listOf(
            OpenRouterModel(
                "a/both",
                architecture = videoArchitecture,
                endpoints = listOf("/api/v1/videos"),
            ),
            OpenRouterModel("a/no-endpoint", architecture = videoArchitecture),
            OpenRouterModel(
                "a/no-output",
                architecture = ModelArchitecture(outputModalities = listOf("text")),
                endpoints = listOf("/api/v1/videos"),
            ),
        )

        assertEquals(listOf(true, false, false), models.map { it.hasVideoGenerationSignals })
        assertEquals(listOf(false, false, false), models.map { it.supportsVideoGeneration })
        assertEquals(
            true,
            models.first().copy(videoGeneration = VideoGenerationCapabilities()).supportsVideoGeneration,
        )
    }

    @Test
    fun videoUnderstandingWithTextOutputIsNotVideoGeneration() {
        val model = OpenRouterModel(
            "a/understanding",
            architecture = ModelArchitecture(
                inputModalities = listOf("text", "video"),
                outputModalities = listOf("text"),
            ),
            endpoints = listOf("/api/v1/videos"),
        )

        assertEquals(true, model.supportsVideoInput)
        assertEquals(false, model.supportsVideoGeneration)
    }

    @Test
    fun videoParametersComeFromTheDedicatedVideoOutputModality() {
        val duration = ParameterDescriptor(
            type = "enum",
            values = listOf(JsonPrimitive(4), JsonPrimitive(8)),
            default = JsonPrimitive(4),
        )
        val model = OpenRouterModel(
            "a/video",
            videoGeneration = VideoGenerationCapabilities(
                outputModalities = listOf(
                    ModalityDescriptor(
                        type = "text",
                        supportedParameters = mapOf("ignored" to ParameterDescriptor(type = "string")),
                    ),
                    ModalityDescriptor(type = "video", supportedParameters = mapOf("duration" to duration)),
                ),
            ),
        )

        assertEquals(mapOf("duration" to duration), model.videoParameters)
        assertEquals(emptyMap<String, ParameterDescriptor>(), OpenRouterModel("a/plain").videoParameters)
    }

    @Test
    fun theVideoCatalogAsksForVideoOutputsAndReadsTheDedicatedCatalogOnce() {
        val transport = FakeTransport { url, _ ->
            if (url == VIDEO_MODELS_URL) """{"data":[]}""" else catalogJson()
        }

        val models = runBlocking { ModelsRepository(settings, transport).loadModels(OutputModality.Video) }

        assertEquals(emptyList<OpenRouterModel>(), models)
        assertEquals(
            listOf(
                "$PUBLIC_URL?output_modalities=video&limit=1000&offset=0",
                VIDEO_MODELS_URL,
            ),
            transport.requests.map { it.url },
        )
        assertEquals(listOf(null, null), transport.requests.map { it.bearerToken })
    }

    @Test
    fun videoCatalogMergesOnlyGeneralModelsWithBothSignalsAndDedicatedVideoCapabilities() {
        val transport = FakeTransport { url, _ ->
            when {
                url == VIDEO_MODELS_URL -> """{"data":[
                    {"id":"a/video","name":"Dedicated name","supported_durations":[4,8],
                        "pricing_skus":{"duration_seconds":"0.20"},"output_modalities":[
                            {"type":"text"},
                            {"type":"video","supported_parameters":{"duration":{
                                "type":"enum","values":[4,8],"default":4
                            }}}
                        ]},
                    {"id":"a/understanding","output_modalities":[{"type":"video"}]},
                    {"id":"a/no-endpoint","output_modalities":[{"type":"video"}]}
                ]}"""
                url.contains("offset=0") -> """{"data":[
                    {"id":"a/video","name":"General video","supported_parameters":["duration","seed"],
                        "architecture":{"input_modalities":["text","video"],"output_modalities":["video"]},
                        "endpoints":["/api/v1/videos"]},
                    {"id":"a/understanding","architecture":{
                        "input_modalities":["video"],"output_modalities":["text"]},
                        "endpoints":["/api/v1/videos"]},
                    {"id":"a/missing","architecture":{"output_modalities":["video"]},
                        "endpoints":["/api/v1/videos"]},
                    {"id":"a/no-endpoint","architecture":{"output_modalities":["video"]},
                        "endpoints":["/api/v1/chat"]}
                ]}"""
                else -> catalogJson()
            }
        }

        val models = runBlocking { ModelsRepository(settings, transport).loadModels(OutputModality.Video) }

        assertEquals(listOf("a/video"), models.map { it.id })
        val model = models.single()
        assertEquals("General video", model.name)
        assertEquals(listOf("duration", "seed"), model.supportedParameters)
        assertEquals(
            ModelArchitecture(
                inputModalities = listOf("text", "video"),
                outputModalities = listOf("video"),
            ),
            model.architecture,
        )
        assertEquals(listOf("/api/v1/videos"), model.endpoints)
        assertEquals(listOf(4, 8), model.videoGeneration?.supportedDurations)
        assertEquals(
            mapOf("duration_seconds" to "0.20"),
            model.videoGeneration?.pricingSkus,
        )
        assertEquals(JsonPrimitive(4), model.videoParameters["duration"]?.default)
        assertEquals(
            listOf(0, 4),
            transport.requests.filter { it.url.startsWith("$PUBLIC_URL?") }.map { offsetOf(it.url) },
        )
        assertEquals(1, transport.requests.count { it.url == VIDEO_MODELS_URL })
    }

    @Test
    fun theMainCatalogMergesDedicatedVideoCapabilitiesWithoutReplacingChatModels() {
        val transport = FakeTransport { url, _ ->
            when {
                url == VIDEO_MODELS_URL -> """{"data":[
                    {"id":"a/video","output_modalities":[{"type":"video","supported_parameters":{
                        "duration":{"type":"enum","values":[4,8],"default":4}
                    }}]},
                    {"id":"a/required","required_input_modalities":["text","image"],
                        "output_modalities":[{"type":"video","supported_parameters":{}}]}
                ]}"""
                url.contains("output_modalities=all") && url.contains("offset=0") -> """{"data":[
                    {"id":"a/chat","name":"Chat"},
                    {"id":"a/video","name":"Video","architecture":{"output_modalities":["video"]},
                        "endpoints":["/api/v1/videos"]}
                ]}"""
                url.contains("output_modalities=video") && url.contains("offset=0") -> """{"data":[
                    {"id":"a/video","name":"Video","architecture":{"output_modalities":["video"]},
                        "endpoints":["/api/v1/videos"]},
                    {"id":"a/required","name":"Required","architecture":{"output_modalities":["video"]},
                        "endpoints":["/api/v1/videos"]}
                ]}"""
                else -> catalogJson()
            }
        }

        val models = runBlocking {
            ModelsRepository(settings, transport).loadModelsWithVideoCapabilities()
        }

        assertEquals(listOf("a/chat", "a/video"), models.map { it.id })
        assertEquals(false, models.first().supportsVideoGeneration)
        assertEquals(true, models.last().supportsVideoGeneration)
        assertEquals(true, models.last().supportsTextToVideoGeneration)
        assertEquals(JsonPrimitive(4), models.last().videoParameters["duration"]?.default)
    }

    @Test
    fun aVideoCapabilityFailureDoesNotHideOrdinaryChatModels() {
        val transport = FakeTransport { url, _ ->
            when {
                url.contains("output_modalities=all") -> firstPage(url, "a/chat")
                url.contains("output_modalities=video") -> throw IOException("offline")
                else -> catalogJson()
            }
        }

        val models = runBlocking {
            ModelsRepository(settings, transport).loadModelsWithVideoCapabilities()
        }

        assertEquals(listOf("a/chat"), models.map { it.id })
    }

    @Test
    fun videoCatalogAcceptsAFlatOnlyDedicatedEntry() {
        val transport = FakeTransport { url, _ ->
            when {
                url == VIDEO_MODELS_URL -> """{"data":[{
                    "id":"a/video","supported_durations":[4,8],"supported_resolutions":["720p"]
                }]}"""
                url.contains("offset=0") -> """{"data":[{
                    "id":"a/video","architecture":{"output_modalities":["video"]},
                    "endpoints":["/api/v1/videos"]}
                ]}"""
                else -> catalogJson()
            }
        }

        val model = runBlocking {
            ModelsRepository(settings, transport).loadModels(OutputModality.Video).single()
        }

        assertEquals(true, model.supportsVideoGeneration)
        assertEquals(listOf(4, 8), model.videoGeneration?.supportedDurations)
        assertEquals(listOf("720p"), model.videoGeneration?.supportedResolutions)
        assertEquals(emptyMap<String, ParameterDescriptor>(), model.videoParameters)
    }

    @Test
    fun aRejectedKeyFallsBackToThePublicVideoCatalogBeforeMergingDedicatedCapabilities() {
        settings.saveOpenRouterKey("sk-or-v1-invalid")
        val transport = FakeTransport { url, _ ->
            when {
                url.startsWith(USER_URL) -> throw HttpStatusException(401)
                url == VIDEO_MODELS_URL -> """{"data":[
                    {"id":"a/video","output_modalities":[{"type":"video"}]}
                ]}"""
                url.contains("offset=0") -> """{"data":[
                    {"id":"a/video","architecture":{"output_modalities":["video"]},
                        "endpoints":["/api/v1/videos"]}
                ]}"""
                else -> catalogJson()
            }
        }

        val models = runBlocking { ModelsRepository(settings, transport).loadModels(OutputModality.Video) }

        assertEquals(listOf("a/video"), models.map { it.id })
        assertEquals("$USER_URL?output_modalities=video&limit=1000&offset=0", transport.requests.first().url)
        assertEquals("$PUBLIC_URL?output_modalities=video&limit=1000&offset=0", transport.requests[1].url)
        assertEquals(1, transport.requests.count { it.url == VIDEO_MODELS_URL })
    }

    @Test
    fun dedicatedVideoCapabilitiesPreserveDescriptorsDefaultsRangesAndPricing() {
        val transport = FakeTransport { url, _ ->
            when {
                url == VIDEO_MODELS_URL -> """{"data":[{
                    "id":"a/video",
                    "required_input_modalities":["text","image"],
                    "input_modalities":[
                        {"type":"text"},
                        {"type":"image","supported_inputs":{"role":{
                            "type":"enum","values":["first_frame","last_frame"]
                        }}}
                    ],
                    "output_modalities":[
                        {"type":"text","supported_parameters":{}},
                        {"type":"video","supported_parameters":{
                            "resolution":{"type":"enum","values":["720p","1080p"],"default":"720p",
                                "future_field":true},
                            "duration":{"type":"enum","values":[4,6,8]},
                            "upscale_factor":{"type":"range","min":1.5,"max":4},
                            "generate_audio":{"type":"boolean","default":true}
                        },"future_field":true}
                    ],
                    "pricing_skus":{"duration_seconds_720p":"0.14","duration_seconds_1080p":"0.28"},
                    "allowed_passthrough_parameters":["negativePrompt","enhancePrompt"],
                    "supported_durations":[4,6,8],
                    "supported_resolutions":["720p","1080p"],
                    "supported_aspect_ratios":["16:9","9:16"],
                    "supported_sizes":["1280x720","1920x1080"],
                    "supported_frame_images":["first_frame","last_frame"],
                    "supported_qualities":["low","high"],
                    "supported_tasks":["generate","edit"],
                    "generate_audio":true,
                    "seed":false,
                    "creativity":[1,2,3],
                    "upscale_factor":{"min":1.0,"max":4.0},
                    "future_field":{"ignored":true}
                }],"future_field":true}"""
                url.contains("offset=0") -> """{"data":[
                    {"id":"a/video","architecture":{"output_modalities":["video"]},
                        "endpoints":["/api/v1/videos"]}
                ]}"""
                else -> catalogJson()
            }
        }

        val model = runBlocking {
            ModelsRepository(settings, transport).loadModels(OutputModality.Video)
        }.single()
        val capabilities = requireNotNull(model.videoGeneration)

        assertEquals(listOf("text", "image"), capabilities.requiredInputModalities)
        assertEquals(false, model.supportsTextToVideoGeneration)
        assertEquals(listOf("text", "image"), capabilities.inputModalities.map { it.type })
        assertEquals(listOf("text", "video"), capabilities.outputModalities.map { it.type })
        assertEquals(
            mapOf("duration_seconds_720p" to "0.14", "duration_seconds_1080p" to "0.28"),
            capabilities.pricingSkus,
        )
        assertEquals(listOf("negativePrompt", "enhancePrompt"), capabilities.allowedPassthroughParameters)
        assertEquals(listOf(4, 6, 8), capabilities.supportedDurations)
        assertEquals(listOf("720p", "1080p"), capabilities.supportedResolutions)
        assertEquals(listOf("16:9", "9:16"), capabilities.supportedAspectRatios)
        assertEquals(listOf("1280x720", "1920x1080"), capabilities.supportedSizes)
        assertEquals(listOf("first_frame", "last_frame"), capabilities.supportedFrameImages)
        assertEquals(listOf("low", "high"), capabilities.supportedQualities)
        assertEquals(listOf("generate", "edit"), capabilities.supportedTasks)
        assertEquals(true, capabilities.generateAudio)
        assertEquals(false, capabilities.seed)
        assertEquals(listOf(1, 2, 3), capabilities.creativity)
        assertEquals(UpscaleFactor(min = 1.0, max = 4.0), capabilities.upscaleFactor)

        val resolution = requireNotNull(model.videoParameters["resolution"])
        assertEquals("enum", resolution.type)
        assertEquals(listOf(JsonPrimitive("720p"), JsonPrimitive("1080p")), resolution.values)
        assertEquals(JsonPrimitive("720p"), resolution.default)
        assertEquals(null, resolution.min)
        assertEquals(null, resolution.max)
        assertEquals(
            listOf(JsonPrimitive(4), JsonPrimitive(6), JsonPrimitive(8)),
            model.videoParameters["duration"]?.values,
        )
        val range = requireNotNull(model.videoParameters["upscale_factor"])
        assertEquals("range", range.type)
        assertEquals(1.5, range.min)
        assertEquals(4.0, range.max)
        assertEquals(JsonPrimitive(true), model.videoParameters["generate_audio"]?.default)
    }

    @Test
    fun imageGenerationRequiresImageOutputAndGeneralOrDedicatedSignals() {
        val capabilities = ImageGenerationCapabilities(
            inputModalities = listOf(ModalityDescriptor(type = "text")),
            outputModalities = listOf(ModalityDescriptor(type = "image")),
        )
        val imageArchitecture = ModelArchitecture(outputModalities = listOf("image"))
        val models = listOf(
            OpenRouterModel(
                "a/general",
                architecture = imageArchitecture,
                endpoints = listOf("/api/v1/images"),
            ),
            OpenRouterModel(
                "a/dedicated",
                architecture = imageArchitecture,
                imageGeneration = capabilities,
            ),
            OpenRouterModel(
                "a/no-output",
                architecture = ModelArchitecture(outputModalities = listOf("text")),
                endpoints = listOf("/api/v1/images"),
                imageGeneration = capabilities,
            ),
            OpenRouterModel(
                "a/responses",
                architecture = imageArchitecture,
                endpoints = listOf("/api/v1/responses"),
            ),
        )

        assertEquals(listOf(true, true, false, false), models.map { it.hasImageGenerationSignals })
        assertEquals(listOf(false, true, false, false), models.map { it.supportsImageGeneration })
    }

    @Test
    fun textToImageRequiresTextInputAndNoRequiredReferenceImages() {
        fun model(inputType: String = "text", references: ParameterDescriptor? = null) = OpenRouterModel(
            "a/image",
            architecture = ModelArchitecture(outputModalities = listOf("image")),
            imageGeneration = ImageGenerationCapabilities(
                inputModalities = listOf(ModalityDescriptor(type = inputType)),
                outputModalities = listOf(ModalityDescriptor(type = "image")),
                supportedParameters = references?.let { mapOf("input_references" to it) }.orEmpty(),
            ),
        )

        assertEquals(true, model().supportsTextToImageGeneration)
        assertEquals(true, model(references = ParameterDescriptor()).supportsTextToImageGeneration)
        assertEquals(true, model(references = ParameterDescriptor(min = 0.0)).supportsTextToImageGeneration)
        assertEquals(true, model(references = ParameterDescriptor(min = -1.0)).supportsTextToImageGeneration)
        assertEquals(true, model(references = ParameterDescriptor(min = 0.5)).supportsTextToImageGeneration)
        assertEquals(false, model(references = ParameterDescriptor(min = 1.0)).supportsTextToImageGeneration)
        assertEquals(false, model(inputType = "image").supportsTextToImageGeneration)
    }

    @Test
    fun imageParametersComeFromImageOutputAndExcludeClientManagedKeys() {
        val resolution = ParameterDescriptor(type = "enum", values = listOf(JsonPrimitive("1K")))
        val model = OpenRouterModel(
            "a/image",
            imageGeneration = ImageGenerationCapabilities(
                supportedParameters = mapOf("top_level" to ParameterDescriptor(type = "string")),
                outputModalities = listOf(
                    ModalityDescriptor(
                        type = "text",
                        supportedParameters = mapOf("ignored" to ParameterDescriptor(type = "string")),
                    ),
                    ModalityDescriptor(
                        type = "image",
                        supportedParameters = mapOf(
                            "resolution" to resolution,
                            "response_format" to ParameterDescriptor(),
                            "stream" to ParameterDescriptor(),
                            "input_references" to ParameterDescriptor(),
                            "image_edit_details" to ParameterDescriptor(),
                            "markup" to ParameterDescriptor(),
                            "provider" to ParameterDescriptor(),
                        ),
                    ),
                ),
            ),
        )

        assertEquals(mapOf("resolution" to resolution), model.imageParameters)
        assertEquals(emptyMap<String, ParameterDescriptor>(), OpenRouterModel("a/plain").imageParameters)
    }

    @Test
    fun imageCountIsHiddenOnlyWhenEndpointsReportSingleImageSupport() {
        val count = ParameterDescriptor(type = "integer", min = 1.0, max = 10.0)
        val capabilities = ImageGenerationCapabilities(
            outputModalities = listOf(
                ModalityDescriptor(
                    type = "image",
                    supportedParameters = mapOf(
                        "n" to count,
                        "seed" to ParameterDescriptor(type = "integer"),
                    ),
                ),
            ),
        )
        val model = OpenRouterModel("a/image", imageGeneration = capabilities)
        val single = model.copy(imageGeneration = capabilities.copy(singleImageOnly = true))
        val multiple = model.copy(imageGeneration = capabilities.copy(singleImageOnly = false))

        assertEquals(listOf("n", "seed"), model.imageParameters.keys.toList())
        assertEquals(listOf("seed"), single.imageParameters.keys.toList())
        assertEquals(listOf("n", "seed"), multiple.imageParameters.keys.toList())
        assertEquals(count, multiple.imageParameters["n"])
    }

    @Test
    fun imageParametersOverlayEndpointRangesAndPreserveCatalogDescriptors() {
        val count = ParameterDescriptor(
            type = "integer",
            values = listOf(JsonPrimitive(1), JsonPrimitive(2)),
            default = JsonPrimitive(1),
            min = 1.0,
            max = 2.0,
        )
        val compression = ParameterDescriptor(type = "integer", min = 10.0, max = 90.0)
        val model = OpenRouterModel(
            "a/image",
            imageGeneration = ImageGenerationCapabilities(
                outputModalities = listOf(
                    ModalityDescriptor(
                        type = "image",
                        supportedParameters = mapOf("n" to count),
                    ),
                ),
                endpointParameterRanges = mapOf(
                    "n" to ParameterDescriptor(type = "range", min = 1.0, max = 4.0),
                    "output_compression" to compression,
                ),
            ),
        )

        assertEquals(
            mapOf(
                "n" to count.copy(min = 1.0, max = 4.0),
                "output_compression" to compression,
            ),
            model.imageParameters,
        )
    }

    @Test
    fun imageCountEndpointReportsSingleOnlyWhenEveryProviderAllowsJustOne() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        val url = "$IMAGE_MODELS_URL/a/image/endpoints"
        val transport = FakeTransport { requestedUrl, _ ->
            if (requestedUrl == url) {
                """{"id":"a/image","endpoints":[
                    {"provider_slug":"one","supported_parameters":{"n":{"type":"range","min":1,"max":1}}},
                    {"provider_slug":"two","supported_parameters":{"n":{"type":"range","min":1,"max":1}}}
                ]}"""
            } else {
                error("Unexpected request: $requestedUrl")
            }
        }

        val parameters = runBlocking { ModelsRepository(settings, transport).loadImageEndpointParameters("a/image") }

        assertEquals(true, parameters.singleImageOnly)
        assertEquals(listOf(url), transport.requests.map { it.url })
        assertEquals(listOf(null), transport.requests.map { it.bearerToken })
    }

    @Test
    fun imageCountEndpointReportsFalseWhenAnyProviderAllowsMultiple() {
        val transport = FakeTransport { _, _ ->
            """{"endpoints":[
                {"supported_parameters":{"n":{"type":"range","min":1,"max":1}}},
                {"supported_parameters":{"n":{"type":"range","min":1,"max":4}}}
            ]}"""
        }

        val parameters = runBlocking { ModelsRepository(settings, transport).loadImageEndpointParameters("a/image") }

        assertEquals(false, parameters.singleImageOnly)
    }

    @Test
    fun imageCountEndpointWithIncompleteMetadataReturnsNull() {
        val transport = FakeTransport { _, _ ->
            """{"endpoints":[
                {"supported_parameters":{"n":{"type":"range","min":1,"max":1}}},
                {"supported_parameters":{}}
            ]}"""
        }

        val parameters = runBlocking { ModelsRepository(settings, transport).loadImageEndpointParameters("a/image") }

        assertNull(parameters.singleImageOnly)
    }

    @Test
    fun imageCountEndpointWithoutEndpointsReturnsNull() {
        val transport = FakeTransport { _, _ -> """{"endpoints":[]}""" }

        val parameters = runBlocking { ModelsRepository(settings, transport).loadImageEndpointParameters("a/image") }

        assertNull(parameters.singleImageOnly)
    }

    @Test
    fun uniformEndpointRangesAreLoadedAsIntegerDescriptors() {
        val endpoint = """{"n":{"type":"range","min":1,"max":4},
            "output_compression":{"type":"range","min":10,"max":90}}"""

        val parameters = loadImageEndpointParameters(endpoint, endpoint)

        assertEquals(false, parameters.singleImageOnly)
        assertEquals(
            mapOf(
                "n" to ParameterDescriptor(type = "integer", min = 1.0, max = 4.0),
                "output_compression" to ParameterDescriptor(type = "integer", min = 10.0, max = 90.0),
            ),
            parameters.parameterRanges,
        )
    }

    @Test
    fun mixedEndpointRangesFallBackIndependentlyForEachKey() {
        val compression = ParameterDescriptor(type = "integer", min = 10.0, max = 90.0)
        val mixedCounts = loadImageEndpointParameters(
            """{"n":{"type":"range","min":1,"max":4},
                "output_compression":{"type":"range","min":10,"max":90}}""",
            """{"n":{"type":"range","min":1,"max":2},
                "output_compression":{"type":"range","min":10,"max":90}}""",
        )
        val mixedCompression = loadImageEndpointParameters(
            """{"n":{"type":"range","min":1,"max":4},
                "output_compression":{"type":"range","min":10,"max":90}}""",
            """{"n":{"type":"range","min":1,"max":4},
                "output_compression":{"type":"range","min":20,"max":90}}""",
        )

        assertEquals(mapOf("output_compression" to compression), mixedCounts.parameterRanges)
        assertEquals(
            mapOf("n" to ParameterDescriptor(type = "integer", min = 1.0, max = 4.0)),
            mixedCompression.parameterRanges,
        )
    }

    @Test
    fun incompleteEndpointMetadataDoesNotBlockTheOtherKey() {
        val compressionJson = """{"type":"range","min":10,"max":90}"""
        val compression = ParameterDescriptor(type = "integer", min = 10.0, max = 90.0)
        val missingCount = loadImageEndpointParameters(
            """{"output_compression":$compressionJson}""",
            """{"n":{"type":"range","min":1,"max":1},"output_compression":$compressionJson}""",
        )
        val missingCompression = loadImageEndpointParameters(
            """{"n":{"type":"range","min":1,"max":1}}""",
            """{"n":{"type":"range","min":1,"max":1},"output_compression":$compressionJson}""",
        )

        assertNull(missingCount.singleImageOnly)
        assertEquals(mapOf("output_compression" to compression), missingCount.parameterRanges)
        assertEquals(true, missingCompression.singleImageOnly)
        assertEquals(
            mapOf("n" to ParameterDescriptor(type = "integer", min = 1.0, max = 1.0)),
            missingCompression.parameterRanges,
        )
    }

    @Test
    fun invalidEndpointBoundsOnlyInvalidateTheirOwnKey() {
        val invalidCounts = listOf(
            """{"type":"range","min":"1","max":4}""",
            """{"type":"range","min":1}""",
            """{"type":"range","min":1.5,"max":4}""",
            """{"type":"range","min":1,"max":4.5}""",
            """{"type":"range","min":5,"max":4}""",
            """{"type":"range","min":1e999,"max":4}""",
        )
        val compressionJson = """{"type":"range","min":10,"max":90}"""
        val compression = ParameterDescriptor(type = "integer", min = 10.0, max = 90.0)

        invalidCounts.forEach { invalidCount ->
            val parameters = loadImageEndpointParameters(
                """{"n":$invalidCount,"output_compression":$compressionJson}""",
                """{"n":{"type":"range","min":1,"max":4},"output_compression":$compressionJson}""",
            )

            assertEquals(
                "Invalid n bounds: $invalidCount",
                mapOf("output_compression" to compression),
                parameters.parameterRanges,
            )
        }
    }

    @Test
    fun uniformGifEndpointDescriptorsKeepOutputFormatAndIntegerFrameRanges() {
        val endpoint = """{"output_format":{"type":"enum","values":["png","gif"],"default":"png"},
            "frame_count":{"type":"range","min":1,"max":8},
            "frame_duration_ms":{"type":"range","min":40,"max":200}}"""

        val parameters = loadImageEndpointParameters(endpoint, endpoint)

        assertEquals(
            mapOf(
                "output_format" to ParameterDescriptor(
                    type = "enum",
                    values = listOf(JsonPrimitive("png"), JsonPrimitive("gif")),
                    default = JsonPrimitive("png"),
                ),
                "frame_count" to ParameterDescriptor(type = "integer", min = 1.0, max = 8.0),
                "frame_duration_ms" to ParameterDescriptor(type = "integer", min = 40.0, max = 200.0),
            ),
            parameters.descriptors,
        )
    }

    @Test
    fun frameDescriptorsRequireGifOnEveryEndpoint() {
        fun endpoint(values: String) = """{"output_format":{"type":"enum","values":$values},
            "frame_count":{"type":"range","min":1,"max":8},
            "frame_duration_ms":{"type":"range","min":40,"max":200}}"""
        val png = endpoint("""["png"]""")
        val gif = endpoint("""["png","gif"]""")

        val noGif = loadImageEndpointParameters(png, png)
        val missingGif = loadImageEndpointParameters(gif, png)

        assertEquals(listOf("output_format"), noGif.descriptors.keys.toList())
        assertEquals(emptyMap<String, ParameterDescriptor>(), missingGif.descriptors)
    }

    @Test
    fun mixedMissingAndMalformedFrameMetadataOnlyInvalidateTheAffectedKey() {
        val outputFormat = """{"type":"enum","values":["gif"]}"""
        val count = """{"type":"range","min":1,"max":8}"""
        val duration = """{"type":"range","min":40,"max":200}"""
        fun endpoint(frameCount: String?, frameDuration: String?): String {
            val frames = listOfNotNull(
                frameCount?.let { "\"frame_count\":$it" },
                frameDuration?.let { "\"frame_duration_ms\":$it" },
            ).joinToString(",")
            return """{"output_format":$outputFormat,$frames}"""
        }
        val valid = endpoint(count, duration)
        val outputFormatDescriptor = ParameterDescriptor(
            type = "enum",
            values = listOf(JsonPrimitive("gif")),
        )
        val countDescriptor = ParameterDescriptor(type = "integer", min = 1.0, max = 8.0)
        val durationDescriptor = ParameterDescriptor(type = "integer", min = 40.0, max = 200.0)
        val mixedCount = loadImageEndpointParameters(
            valid,
            endpoint("""{"type":"range","min":1,"max":4}""", duration),
        )
        val missingDuration = loadImageEndpointParameters(valid, endpoint(count, null))
        val malformedCount = loadImageEndpointParameters(
            valid,
            endpoint("""{"type":"range","min":"1","max":8}""", duration),
        )
        val malformedDuration = loadImageEndpointParameters(
            valid,
            endpoint(count, """{"type":"range","min":40,"max":"200"}"""),
        )
        val withCount = mapOf(
            "output_format" to outputFormatDescriptor,
            "frame_count" to countDescriptor,
        )
        val withDuration = mapOf(
            "output_format" to outputFormatDescriptor,
            "frame_duration_ms" to durationDescriptor,
        )

        assertEquals(withDuration, mixedCount.descriptors)
        assertEquals(withCount, missingDuration.descriptors)
        assertEquals(withDuration, malformedCount.descriptors)
        assertEquals(withCount, malformedDuration.descriptors)
    }

    @Test
    fun imageParametersOverlayAndAddEndpointDescriptors() {
        val resolution = ParameterDescriptor(type = "enum", values = listOf(JsonPrimitive("1K")))
        val catalogOutputFormat = ParameterDescriptor(
            type = "enum",
            values = listOf(JsonPrimitive("png")),
            default = JsonPrimitive("png"),
        )
        val endpointOutputFormat = catalogOutputFormat.copy(
            values = listOf(JsonPrimitive("png"), JsonPrimitive("gif")),
            default = JsonPrimitive("gif"),
        )
        val catalogFrameCount = ParameterDescriptor(type = "integer", min = 1.0, max = 2.0)
        val endpointFrameCount = ParameterDescriptor(type = "integer", min = 1.0, max = 8.0)
        val frameDuration = ParameterDescriptor(type = "integer", min = 40.0, max = 200.0)
        val count = ParameterDescriptor(type = "integer", min = 1.0, max = 2.0)
        val model = OpenRouterModel(
            "a/image",
            imageGeneration = ImageGenerationCapabilities(
                outputModalities = listOf(
                    ModalityDescriptor(
                        type = "image",
                        supportedParameters = mapOf(
                            "resolution" to resolution,
                            "output_format" to catalogOutputFormat,
                            "frame_count" to catalogFrameCount,
                            "n" to count,
                        ),
                    ),
                ),
                endpointParameterRanges = mapOf(
                    "n" to ParameterDescriptor(type = "range", min = 1.0, max = 4.0),
                    "frame_count" to ParameterDescriptor(type = "range", min = 1.0, max = 4.0),
                ),
                endpointDescriptors = mapOf(
                    "output_format" to endpointOutputFormat,
                    "frame_count" to endpointFrameCount,
                    "frame_duration_ms" to frameDuration,
                ),
            ),
        )

        assertEquals(
            mapOf(
                "resolution" to resolution,
                "output_format" to endpointOutputFormat,
                "frame_count" to endpointFrameCount,
                "frame_duration_ms" to frameDuration,
                "n" to count.copy(min = 1.0, max = 4.0),
            ),
            model.imageParameters,
        )
    }

    @Test
    fun imageCatalogReadsDedicatedDescriptorsAndPreservesGeneralMetadata() {
        val transport = FakeTransport { url, _ ->
            when {
                url == IMAGE_MODELS_URL -> """{"data":[{
                    "id":"a/image","name":"Dedicated name",
                    "architecture":{"input_modalities":["text"],"output_modalities":["image"]},
                    "input_modalities":[{"type":"text"},{"type":"image","supported_inputs":{
                        "references":{"type":"integer","min":0,"max":4}
                    }}],
                    "output_modalities":[{"type":"image","supported_parameters":{
                        "resolution":{"type":"enum","values":["1K","2K"],"default":"1K","future_field":true},
                        "stream":{"type":"boolean","default":false}
                    },"future_field":true}],
                    "supported_parameters":{
                        "input_references":{"type":"range","min":0,"max":4},
                        "resolution":{"type":"enum","values":["1K","2K"]}
                    },
                    "allowed_passthrough_parameters":["negative_prompt"],
                    "supports_streaming":true,
                    "endpoints":"/api/v1/images/models/a/image/endpoints",
                    "future_field":{"ignored":true}
                }],"future_field":true}"""
                url.contains("output_modalities=image") && url.contains("offset=0") -> """{"data":[{
                    "id":"a/image","name":"General image","supported_parameters":["tools"],
                    "architecture":{"input_modalities":["text"],"output_modalities":["image"]},
                    "endpoints":["/api/v1/images"],"reasoning":{"mandatory":true}
                }]}"""
                else -> catalogJson()
            }
        }

        val model = runBlocking {
            ModelsRepository(settings, transport).loadModels(OutputModality.Image)
        }.single()
        val capabilities = requireNotNull(model.imageGeneration)

        assertEquals("General image", model.name)
        assertEquals(listOf("tools"), model.supportedParameters)
        assertEquals(ModelArchitecture(listOf("text"), listOf("image")), model.architecture)
        assertEquals(listOf("/api/v1/images"), model.endpoints)
        assertEquals(true, model.reasoningMandatory)
        assertEquals(true, model.supportsImageGeneration)
        assertEquals(true, model.supportsTextToImageGeneration)
        assertEquals(listOf("text", "image"), capabilities.inputModalities.map { it.type })
        assertEquals(listOf("image"), capabilities.outputModalities.map { it.type })
        assertEquals(listOf("negative_prompt"), capabilities.allowedPassthroughParameters)
        assertEquals(true, capabilities.supportsStreaming)
        assertEquals(0.0, capabilities.supportedParameters["input_references"]?.min)
        assertEquals(4.0, capabilities.supportedParameters["input_references"]?.max)
        assertEquals(listOf("resolution"), model.imageParameters.keys.toList())
        assertEquals(JsonPrimitive("1K"), model.imageParameters["resolution"]?.default)
        assertEquals(
            listOf(
                "$PUBLIC_URL?output_modalities=image&limit=1000&offset=0",
                "$PUBLIC_URL?output_modalities=image&limit=1000&offset=1",
                IMAGE_MODELS_URL,
            ),
            transport.requests.map { it.url },
        )
        assertEquals(listOf(null, null, null), transport.requests.map { it.bearerToken })
    }

    @Test
    fun imageCatalogSupportsDedicatedOnlyEntriesWithStringEndpoints() {
        val transport = FakeTransport { url, _ ->
            if (url == IMAGE_MODELS_URL) {
                """{"data":[{
                    "id":"a/dedicated","name":"Dedicated only",
                    "input_modalities":[{"type":"text"}],
                    "output_modalities":[{"type":"image","supported_parameters":{
                        "resolution":{"type":"enum","values":["1K"],"default":"1K"}
                    }}],
                    "supported_parameters":{"input_references":{"type":"range","min":0}},
                    "endpoints":"/api/v1/images/models/a/dedicated/endpoints"
                }]}"""
            } else {
                catalogJson()
            }
        }

        val model = runBlocking {
            ModelsRepository(settings, transport).loadModels(OutputModality.Image)
        }.single()

        assertEquals("Dedicated only", model.name)
        assertEquals(ModelArchitecture(listOf("text"), listOf("image")), model.architecture)
        assertEquals(emptyList<String>(), model.endpoints)
        assertEquals(true, model.supportsImageGeneration)
        assertEquals(true, model.supportsTextToImageGeneration)
        assertEquals(JsonPrimitive("1K"), model.imageParameters["resolution"]?.default)
    }

    @Test
    fun authenticatedImageCatalogDoesNotReaddExcludedDedicatedModels() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        val transport = FakeTransport { url, token ->
            when {
                url == IMAGE_MODELS_URL -> """{"data":[
                    {"id":"a/allowed","name":"Allowed","input_modalities":[{"type":"text"}],
                        "output_modalities":[{"type":"image"}]},
                    {"id":"a/excluded","name":"Excluded","input_modalities":[{"type":"text"}],
                        "output_modalities":[{"type":"image"}]}
                ]}"""
                url.startsWith(USER_URL) && url.contains("output_modalities=image") &&
                    url.contains("offset=0") && token == "sk-or-v1-valid" -> """{"data":[{
                    "id":"a/allowed","architecture":{"input_modalities":["text"],"output_modalities":["image"]},
                    "endpoints":["/api/v1/images"]
                }]}"""
                url.startsWith(USER_URL) -> catalogJson()
                else -> error("Unexpected public catalog request: $url")
            }
        }

        val models = runBlocking {
            ModelsRepository(settings, transport).loadModels(OutputModality.Image)
        }

        assertEquals(listOf("a/allowed"), models.map { it.id })
        assertEquals(true, models.single().supportsTextToImageGeneration)
    }

    @Test
    fun authenticatedGenerationMergeDoesNotReaddDedicatedModelsExcludedFromAllModels() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        val transport = FakeTransport { url, _ ->
            when {
                url == IMAGE_MODELS_URL -> """{"data":[{
                    "id":"a/excluded","name":"Excluded","input_modalities":[{"type":"text"}],
                    "output_modalities":[{"type":"image"}]
                }]}"""
                url == VIDEO_MODELS_URL -> """{"data":[]}"""
                url == SPEECH_MODELS_URL -> """{"data":[{
                    "id":"a/excluded","name":"Excluded speech","input_modalities":[{"type":"text"}],
                    "output_modalities":[{"type":"speech"}]
                }]}"""
                url == TRANSCRIPTION_MODELS_URL -> """{"data":[]}"""
                url.startsWith(USER_URL) && url.contains("output_modalities=image") ->
                    throw IOException("image catalog unavailable")
                url.startsWith(USER_URL) && url.contains("output_modalities=all") ->
                    firstPage(url, "a/chat")
                url.startsWith(USER_URL) -> catalogJson()
                url.startsWith(PUBLIC_URL) -> catalogJson()
                else -> error("Unexpected request: $url")
            }
        }

        val models = runBlocking {
            ModelsRepository(settings, transport).loadModelsWithGenerationCapabilities()
        }

        assertEquals(listOf("a/chat"), models.map { it.id })
    }

    @Test
    fun generationCapabilitiesMergeDedicatedOnlyAndSimultaneousModelsWithoutReplacingChat() {
        val transport = FakeTransport { url, _ ->
            when {
                url == IMAGE_MODELS_URL -> """{"data":[
                    {"id":"a/shared","name":"Dedicated image",
                        "input_modalities":[{"type":"text"}],
                        "output_modalities":[{"type":"image","supported_parameters":{
                            "resolution":{"type":"enum","values":["1K"],"default":"1K"}
                        }}],
                        "supported_parameters":{"input_references":{"min":0}},
                        "endpoints":"/api/v1/images/models/a/shared/endpoints"},
                    {"id":"a/image-only","name":"Image only",
                        "input_modalities":[{"type":"text"}],
                        "output_modalities":[{"type":"image"}],
                        "endpoints":"/api/v1/images/models/a/image-only/endpoints"}
                ]}"""
                url == VIDEO_MODELS_URL -> """{"data":[
                    {"id":"a/shared","required_input_modalities":["text"],
                        "output_modalities":[{"type":"video","supported_parameters":{
                            "duration":{"type":"enum","values":[4,8],"default":4}
                        }}]},
                    {"id":"a/video","required_input_modalities":["text"],
                        "output_modalities":[{"type":"video"}]}
                ]}"""
                url.contains("output_modalities=all") && url.contains("offset=0") -> """{"data":[
                    {"id":"a/chat","name":"Chat","supported_parameters":["tools"],
                        "architecture":{"input_modalities":["text"],"output_modalities":["text"]},
                        "endpoints":["/api/v1/chat"]},
                    {"id":"a/shared","name":"Shared general","supported_parameters":["tools"],
                        "architecture":{"input_modalities":["text"],"output_modalities":["text"]},
                        "endpoints":["/api/v1/chat"],"reasoning":{"mandatory":true}}
                ]}"""
                url.contains("output_modalities=image") && url.contains("offset=0") -> """{"data":[{
                    "id":"a/shared","name":"Image general","supported_parameters":["resolution"],
                    "architecture":{"input_modalities":["text","image"],"output_modalities":["image"]},
                    "endpoints":["/api/v1/images"]}
                ]}"""
                url.contains("output_modalities=video") && url.contains("offset=0") -> """{"data":[
                    {"id":"a/shared","name":"Video general","supported_parameters":["duration"],
                        "architecture":{"input_modalities":["text"],"output_modalities":["video"]},
                        "endpoints":["/api/v1/videos"]},
                    {"id":"a/video","name":"Video","architecture":{"output_modalities":["video"]},
                        "endpoints":["/api/v1/videos"]}
                ]}"""
                else -> catalogJson()
            }
        }

        val models = runBlocking {
            ModelsRepository(settings, transport).loadModelsWithGenerationCapabilities()
        }

        assertEquals(listOf("a/chat", "a/shared", "a/image-only", "a/video"), models.map { it.id })
        val chat = models[0]
        assertEquals(true, chat.supportsTools)
        assertEquals(ModelArchitecture(listOf("text"), listOf("text")), chat.architecture)
        assertEquals(listOf("/api/v1/chat"), chat.endpoints)
        assertNull(chat.imageGeneration)
        assertNull(chat.videoGeneration)

        val shared = models[1]
        assertEquals("Shared general", shared.name)
        assertEquals(true, shared.supportsTools)
        assertEquals(true, shared.reasoningMandatory)
        assertEquals(ModelArchitecture(listOf("text", "image"), listOf("text", "image", "video")), shared.architecture)
        assertEquals(listOf("/api/v1/chat", "/api/v1/images", "/api/v1/videos"), shared.endpoints)
        assertEquals(true, shared.supportsTextToImageGeneration)
        assertEquals(true, shared.supportsTextToVideoGeneration)
        assertEquals(JsonPrimitive("1K"), shared.imageParameters["resolution"]?.default)
        assertEquals(JsonPrimitive(4), shared.videoParameters["duration"]?.default)
        assertEquals(true, models[2].supportsTextToImageGeneration)
        assertEquals(false, models[2].supportsVideoGeneration)
        assertEquals(true, models[3].supportsTextToVideoGeneration)
        assertEquals(false, models[3].supportsImageGeneration)
    }

    @Test
    fun dedicatedGenerationFailuresPreserveOrdinaryModelsWithoutReroutingResponsesImages() {
        val transport = FakeTransport { url, _ ->
            when {
                url == IMAGE_MODELS_URL -> throw IOException("offline")
                url == VIDEO_MODELS_URL -> "not json"
                url.contains("output_modalities=all") && url.contains("offset=0") -> """{"data":[
                    {"id":"a/chat","supported_parameters":["tools"]},
                    {"id":"a/responses","architecture":{"output_modalities":["image"]},
                        "endpoints":["/api/v1/responses"]}
                ]}"""
                url.contains("output_modalities=image") && url.contains("offset=0") -> """{"data":[{
                    "id":"a/image","architecture":{"output_modalities":["image"]},
                    "endpoints":["/api/v1/images"]}
                ]}"""
                url.contains("output_modalities=video") && url.contains("offset=0") -> """{"data":[{
                    "id":"a/video","architecture":{"output_modalities":["video"]},
                    "endpoints":["/api/v1/videos"]}
                ]}"""
                else -> catalogJson()
            }
        }

        val models = runBlocking {
            ModelsRepository(settings, transport).loadModelsWithGenerationCapabilities()
        }

        assertEquals(listOf("a/chat", "a/responses"), models.map { it.id })
        assertEquals(true, models[0].supportsTools)
        assertEquals(false, models[1].supportsImageGeneration)
        assertNull(models[1].imageGeneration)
        assertEquals(1, transport.requests.count { it.url == IMAGE_MODELS_URL })
        assertEquals(1, transport.requests.count { it.url == VIDEO_MODELS_URL })
    }

    @Test
    fun audioCatalogIoFailurePreservesGeneralAndTranscriptionModels() {
        val transport = FakeTransport { url, _ ->
            when {
                url == SPEECH_MODELS_URL -> throw IOException("offline")
                url == TRANSCRIPTION_MODELS_URL -> """{"data":[{
                    "id":"a/transcription","input_modalities":[{"type":"audio"}],
                    "output_modalities":[{"type":"transcription"}]
                }]}"""
                url == IMAGE_MODELS_URL || url == VIDEO_MODELS_URL -> """{"data":[]}"""
                url.contains("output_modalities=all") && url.contains("offset=0") -> """{"data":[
                    {"id":"a/chat"},
                    {"id":"a/general-speech","architecture":{"input_modalities":["text"],
                        "output_modalities":["speech"]},"endpoints":["/api/v1/audio/speech"]}
                ]}"""
                else -> catalogJson()
            }
        }

        val models = runBlocking {
            ModelsRepository(settings, transport).loadModelsWithGenerationCapabilities()
        }

        assertEquals(listOf("a/chat", "a/general-speech", "a/transcription"), models.map { it.id })
        assertEquals(true, models[1].supportsSpeechGeneration)
        assertNull(models[1].audioGeneration)
    }

    @Test
    fun audioCatalogSerializationFailurePreservesGeneralAndSpeechModels() {
        val transport = FakeTransport { url, _ ->
            when {
                url == SPEECH_MODELS_URL -> """{"data":[{
                    "id":"a/speech","input_modalities":[{"type":"text"}],
                    "output_modalities":[{"type":"speech"}]
                }]}"""
                url == TRANSCRIPTION_MODELS_URL -> "not json"
                url == IMAGE_MODELS_URL || url == VIDEO_MODELS_URL -> """{"data":[]}"""
                url.contains("output_modalities=all") && url.contains("offset=0") -> """{"data":[
                    {"id":"a/chat"},
                    {"id":"a/general-transcription","architecture":{"input_modalities":["audio"],
                        "output_modalities":["transcription"]},"endpoints":["/api/v1/audio/transcriptions"]}
                ]}"""
                else -> catalogJson()
            }
        }

        val models = runBlocking {
            ModelsRepository(settings, transport).loadModelsWithGenerationCapabilities()
        }

        assertEquals(listOf("a/chat", "a/general-transcription", "a/speech"), models.map { it.id })
        assertEquals(true, models[1].supportsAudioTranscription)
        assertNull(models[1].audioGeneration)
    }

    @Test
    fun generationMergeReadsDedicatedAudioCatalogsAndPreservesGeneralMetadata() {
        val transport = FakeTransport { url, _ ->
            when {
                url == SPEECH_MODELS_URL -> """{"data":[
                    {"id":"a/shared","name":"Dedicated shared",
                        "architecture":{"input_modalities":["audio"],"output_modalities":["audio"]},
                        "input_modalities":[{"type":"text"}],"output_modalities":[{"type":"speech",
                            "supported_parameters":{
                                "voice":{"type":"enum","values":["alloy"],"default":"alloy"},
                                "speed":{"type":"number","min":0.25,"max":4},
                                "stream_format":{"type":"enum","values":["audio"]}
                            }}]},
                    {"id":"a/speech","name":"Speech only",
                        "architecture":{"input_modalities":["audio"],"output_modalities":["audio"]},
                        "input_modalities":[{"type":"text"}],"output_modalities":[{"type":"speech",
                            "supported_parameters":{"instructions":{"type":"string"}}}]}
                ]}"""
                url == TRANSCRIPTION_MODELS_URL -> """{"data":[{
                    "id":"a/transcription","name":"Transcription","input_modalities":[{"type":"audio"}],
                    "output_modalities":[{"type":"transcription","supported_parameters":{
                        "response_format":{"type":"enum","values":["json","verbose_json"]},
                        "timestamp_granularities":{"type":"array","items":{
                            "type":"enum","values":["word","segment"]},"max_items":2},
                        "diarize":{"type":"boolean"},
                        "keyterms":{"type":"array","max_items":100},
                        "file":{"type":"string"}
                    }}]
                }]}"""
                url == IMAGE_MODELS_URL || url == VIDEO_MODELS_URL -> """{"data":[]}"""
                url.contains("output_modalities=all") && url.contains("offset=0") -> """{"data":[
                    {"id":"a/chat","name":"Chat","architecture":{"input_modalities":["text"],
                        "output_modalities":["text"]},"endpoints":["/api/v1/chat"]},
                    {"id":"a/shared","name":"General shared","supported_parameters":["tools"],
                        "architecture":{"input_modalities":["text"],"output_modalities":["text"]},
                        "endpoints":["/api/v1/chat"]}
                ]}"""
                else -> catalogJson()
            }
        }

        val models = runBlocking {
            ModelsRepository(settings, transport).loadModelsWithGenerationCapabilities()
        }

        assertEquals(listOf("a/chat", "a/shared", "a/speech", "a/transcription"), models.map { it.id })
        val shared = models[1]
        assertEquals("General shared", shared.name)
        assertEquals(listOf("tools"), shared.supportedParameters)
        assertEquals(listOf("/api/v1/chat", "/api/v1/audio/speech"), shared.endpoints)
        assertEquals(true, shared.supportsTextToSpeechGeneration)
        assertEquals(setOf("voice", "speed"), shared.audioParameters.keys)
        assertNotNull(shared.audioGeneration)
        val speech = models[2]
        assertEquals(ModelArchitecture(listOf("text"), listOf("speech")), speech.architecture)
        assertEquals(listOf("/api/v1/audio/speech"), speech.endpoints)
        assertEquals(listOf("text"), speech.audioGeneration?.inputModalities?.map { it.type })
        assertEquals(listOf("speech"), speech.audioGeneration?.outputModalities?.map { it.type })
        val transcription = models[3]
        assertEquals(ModelArchitecture(listOf("audio"), listOf("transcription")), transcription.architecture)
        assertEquals(listOf("/api/v1/audio/transcriptions"), transcription.endpoints)
        assertEquals(
            setOf("keyterms"),
            transcription.audioParameters.keys,
        )
        assertNull(transcription.audioParameters["response_format"])
        assertNull(transcription.audioParameters["timestamp_granularities"])
        assertNull(transcription.audioParameters["diarize"])
        assertEquals(100, transcription.audioParameters["keyterms"]?.maxItems)
        assertEquals(1, transport.requests.count { it.url == SPEECH_MODELS_URL })
        assertEquals(1, transport.requests.count { it.url == TRANSCRIPTION_MODELS_URL })
        assertEquals(
            listOf(null, null),
            transport.requests.filter { it.url == SPEECH_MODELS_URL || it.url == TRANSCRIPTION_MODELS_URL }
                .map { it.bearerToken },
        )
    }

    @Test
    fun speechAndTranscriptionCatalogsFilterByLocalCapabilities() {
        val transport = FakeTransport { url, _ ->
            if (url.contains("offset=0")) {
                """{"data":[
                    {"id":"a/speech","architecture":{"input_modalities":["text"],"output_modalities":["speech"]},
                        "endpoints":["/api/v1/audio/speech"]},
                    {"id":"a/transcription","architecture":{"input_modalities":["audio"],
                        "output_modalities":["transcription"]},"endpoints":["/api/v1/audio/transcriptions"]},
                    {"id":"a/speech-wrong-endpoint","architecture":{"output_modalities":["speech"]},
                        "endpoints":["/api/v1/chat"]},
                    {"id":"a/transcription-no-input","architecture":{"input_modalities":["text"],
                        "output_modalities":["transcription"]},"endpoints":["/api/v1/audio/transcriptions"]},
                    {"id":"a/audio-output","architecture":{"output_modalities":["audio"]},
                        "endpoints":["/api/v1/audio/speech"]},
                    {"id":"a/text-audio-input","architecture":{"input_modalities":["text","audio"],
                        "output_modalities":["text"]},"endpoints":["/api/v1/chat"]}
                ]}"""
            } else {
                catalogJson()
            }
        }
        val repository = ModelsRepository(settings, transport)

        val speech = runBlocking { repository.loadModels(OutputModality.Speech) }
        val transcription = runBlocking { repository.loadModels(OutputModality.Transcription) }

        assertEquals(listOf("a/speech"), speech.map { it.id })
        assertEquals(listOf("a/transcription"), transcription.map { it.id })
        assertEquals(
            "$PUBLIC_URL?output_modalities=speech&limit=1000&offset=0",
            transport.requests.first().url,
        )
    }

    @Test
    fun allCatalogExcludesGeneralAudioRealtimeAndMusicButKeepsAudioInputTextModels() {
        val transport = FakeTransport { url, _ ->
            if (url.contains("offset=0")) {
                """{"data":[
                    {"id":"a/text-audio-input","architecture":{"input_modalities":["text","audio"],
                        "output_modalities":["text"]},"endpoints":["/api/v1/chat"]},
                    {"id":"a/general-audio","architecture":{"input_modalities":["text"],
                        "output_modalities":["audio"]},"endpoints":["/api/v1/chat"]},
                    {"id":"a/speech","architecture":{"input_modalities":["text"],"output_modalities":["speech"]},
                        "endpoints":["/api/v1/audio/speech"]},
                    {"id":"a/transcription","architecture":{"input_modalities":["audio"],
                        "output_modalities":["transcription"]},"endpoints":["/api/v1/audio/transcriptions"]},
                    {"id":"a/realtime","architecture":{"output_modalities":["text"]},
                        "endpoints":["/api/v1/audio/realtime"]},
                    {"id":"a/music","architecture":{"output_modalities":["text"]},
                        "endpoints":["/api/v1/music"]},
                    {"id":"a/speech-wrong-endpoint","architecture":{"input_modalities":["text"],
                        "output_modalities":["speech"]},"endpoints":["/api/v1/batches"]},
                    {"id":"a/transcription-wrong-endpoint","architecture":{"input_modalities":["audio"],
                        "output_modalities":["transcription"]},"endpoints":["/api/v1/batches"]}
                ]}"""
            } else {
                catalogJson()
            }
        }

        val models = runBlocking { ModelsRepository(settings, transport).loadModels() }

        assertEquals(listOf("a/text-audio-input", "a/speech", "a/transcription"), models.map { it.id })
    }

    @Test
    fun audioGenerationDecodesFromItsSerializedModelFieldAndDefaultsToNull() {
        val model = Json.Default.decodeFromString<OpenRouterModel>(
            """{"id":"a/speech","audio_generation":{
                "input_modalities":[{"type":"text"}],"output_modalities":[{"type":"speech"}]
            }}""",
        )

        assertEquals(listOf("text"), model.audioGeneration?.inputModalities?.map { it.type })
        assertEquals(listOf("speech"), model.audioGeneration?.outputModalities?.map { it.type })
        assertNull(Json.Default.decodeFromString<OpenRouterModel>("""{"id":"a/plain"}""").audioGeneration)
    }

    @Test
    fun audioArrayDescriptorsDecodeNestedItemsAndMaximumSize() {
        val descriptor = Json.Default.decodeFromString<ParameterDescriptor>(
            """{"type":"array","items":{"type":"enum","values":["word","segment"]},"max_items":2}""",
        )

        assertEquals(
            ParameterDescriptor(
                type = "array",
                items = ParameterDescriptor(
                    type = "enum",
                    values = listOf(JsonPrimitive("word"), JsonPrimitive("segment")),
                ),
                maxItems = 2,
            ),
            descriptor,
        )
    }

    @Test
    fun dedicatedAudioRoutingUsesModalitiesAndEndpointsWithoutRequiringCapabilities() {
        val speech = OpenRouterModel(
            "a/speech",
            architecture = ModelArchitecture(
                inputModalities = listOf("text"),
                outputModalities = listOf("speech"),
            ),
            endpoints = listOf("/api/v1/audio/speech"),
        )
        val transcription = OpenRouterModel(
            "a/transcription",
            architecture = ModelArchitecture(
                inputModalities = listOf("audio"),
                outputModalities = listOf("transcription"),
            ),
            endpoints = listOf("/api/v1/audio/transcriptions"),
        )

        assertEquals(true, speech.hasAudioGenerationSignals)
        assertEquals(true, speech.supportsSpeechGeneration)
        assertEquals(true, speech.supportsTextToSpeechGeneration)
        assertEquals(false, speech.supportsAudioTranscription)
        assertEquals(emptyMap<String, ParameterDescriptor>(), speech.audioParameters)
        assertEquals(true, transcription.hasAudioGenerationSignals)
        assertEquals(true, transcription.supportsAudioTranscription)
        assertEquals(false, transcription.supportsSpeechGeneration)
        assertEquals(false, speech.copy(endpoints = listOf("/api/v1/chat")).supportsSpeechGeneration)
        assertEquals(
            false,
            transcription.copy(architecture = ModelArchitecture(listOf("text"), listOf("transcription")))
                .supportsAudioTranscription,
        )
    }

    @Test
    fun audioParametersPreferTranscriptionAndFilterManagedKeys() {
        val managed = listOf(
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
        ).associateWith { ParameterDescriptor() }
        val speechParameters = managed + mapOf(
            "voice" to ParameterDescriptor(type = "enum"),
            "instructions" to ParameterDescriptor(type = "string"),
            "response_format" to ParameterDescriptor(type = "enum"),
            "speed" to ParameterDescriptor(type = "number"),
            "timestamp_granularities" to ParameterDescriptor(type = "array"),
        )
        val transcriptionParameters = managed + mapOf(
            "response_format" to ParameterDescriptor(type = "enum"),
            "timestamp_granularities" to ParameterDescriptor(type = "array"),
            "diarize" to ParameterDescriptor(type = "boolean"),
            "keyterms" to ParameterDescriptor(type = "array"),
        )
        val speech = OpenRouterModel(
            "a/speech",
            architecture = ModelArchitecture(listOf("text"), listOf("speech")),
            endpoints = listOf("/api/v1/audio/speech"),
            audioGeneration = AudioGenerationCapabilities(
                outputModalities = listOf(
                    ModalityDescriptor(type = "speech", supportedParameters = speechParameters),
                ),
            ),
        )
        val both = speech.copy(
            architecture = ModelArchitecture(
                inputModalities = listOf("text", "audio"),
                outputModalities = listOf("speech", "transcription"),
            ),
            endpoints = listOf("/api/v1/audio/speech", "/api/v1/audio/transcriptions"),
            audioGeneration = AudioGenerationCapabilities(
                outputModalities = listOf(
                    ModalityDescriptor(type = "speech", supportedParameters = speechParameters),
                    ModalityDescriptor(type = "transcription", supportedParameters = transcriptionParameters),
                ),
            ),
        )

        assertEquals(setOf("voice", "instructions", "response_format", "speed"), speech.audioParameters.keys)
        assertEquals(
            setOf("keyterms"),
            both.audioParameters.keys,
        )
    }

    @Test
    fun aModelReasonsOnEveryRequestWhenTheCatalogSaysReasoningIsMandatory() {
        val transport = FakeTransport { url, _ ->
            if (url.contains("offset=0")) {
                """{"data":[
                    {"id":"a/always","name":"Always","reasoning":{"mandatory":true,"default_enabled":true,
                        "supported_efforts":["high"],"default_effort":"high"}},
                    {"id":"a/optional","name":"Optional","reasoning":{"mandatory":false,"default_enabled":false}},
                    {"id":"a/none","name":"None","reasoning":null},
                    {"id":"a/unlisted","name":"Unlisted"}
                ]}"""
            } else {
                catalogJson()
            }
        }

        val models = runBlocking { ModelsRepository(settings, transport).loadModels() }

        assertEquals(listOf(true, false, false, false), models.map { it.reasoningMandatory })
        assertEquals(ModelReasoning(mandatory = false, defaultEnabled = false), models[1].reasoning)
        assertEquals(null, models[2].reasoning)
    }

    @Test
    fun theCatalogListsTheEffortsAndDefaultEffortOfAModel() {
        val transport = FakeTransport { url, _ ->
            if (url.contains("offset=0")) {
                """{"data":[{"id":"a/effort","name":"Effort","reasoning":{"mandatory":false,"default_enabled":true,
                    "supported_efforts":["xhigh","high","none"],"default_effort":"high"}}]}"""
            } else {
                catalogJson()
            }
        }

        val model = runBlocking { ModelsRepository(settings, transport).loadModels() }.first { it.id == "a/effort" }

        assertEquals(
            ModelReasoning(
                mandatory = false,
                defaultEnabled = true,
                supportedEfforts = listOf("xhigh", "high", "none"),
                defaultEffort = "high",
            ),
            model.reasoning,
        )
        assertEquals(listOf("xhigh", "high"), model.reasoningEfforts)
    }

    @Test
    fun aModelWithoutAnEffortListOffersNoEffortAndSendsNone() {
        val model = OpenRouterModel("a/open", "Open", reasoning = ModelReasoning())

        assertEquals(emptyList<String>(), model.reasoningEfforts)
        assertNull(model.reasoningEffortFor("high"))
    }

    @Test
    fun aModelWithoutReasoningOffersNoEffortAndSendsNone() {
        val model = OpenRouterModel("a/plain", "Plain")

        assertEquals(emptyList<String>(), model.reasoningEfforts)
        assertNull(model.reasoningEffortFor("high"))
    }

    @Test
    fun theEffortOfARequestIsTheSavedOneWhenTheModelAcceptsIt() {
        val model = OpenRouterModel(
            "a/effort",
            "Effort",
            reasoning = ModelReasoning(supportedEfforts = listOf("high", "medium", "low"), defaultEffort = "medium"),
        )

        assertEquals("low", model.reasoningEffortFor("low"))
        assertEquals("medium", model.reasoningEffortFor("xhigh"))
        assertEquals("medium", model.reasoningEffortFor(null))
    }

    @Test
    fun aDefaultEffortTheModelDoesNotOfferIsNotSent() {
        val model = OpenRouterModel(
            "a/effort",
            "Effort",
            reasoning = ModelReasoning(supportedEfforts = listOf("high"), defaultEffort = "none"),
        )

        assertNull(model.reasoningEffortFor(null))
    }

    @Test
    fun whenBothEndpointsFailTheLoadThrows() {
        settings.saveOpenRouterKey("sk-or-v1-invalid")
        val transport = FakeTransport { url, _ ->
            if (url.startsWith(USER_URL)) throw HttpStatusException(401) else throw IOException("offline")
        }
        val repository = ModelsRepository(settings, transport)

        assertThrows(IOException::class.java) { runBlocking { repository.loadModels() } }
    }

    @Test
    fun theEndpointsOfTheModelAreReadWithoutAKey() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        val transport = FakeTransport { _, _ -> endpointsJson("""{"name":"A"}""") }

        runBlocking { ModelsRepository(settings, transport).supportsNativeWebSearch("openai/gpt-5.2") }

        assertEquals("$BASE_URL/models/openai/gpt-5.2/endpoints", transport.requests.single().url)
        assertEquals(null, transport.requests.single().bearerToken)
    }

    @Test
    fun aModelRunsSearchNativelyWhenAnyEndpointListsTheWebSearchTool() {
        val transport = FakeTransport { _, _ ->
            endpointsJson(
                """{"name":"Azure","native_tools":{"openrouter:apply_patch":{"type":"apply_patch"}}}""",
                """{"name":"OpenAI","native_tools":{"openrouter:web_search":{"type":"web_search"}}}""",
            )
        }

        assertEquals(true, runBlocking { ModelsRepository(settings, transport).supportsNativeWebSearch("a/b") })
    }

    @Test
    fun aModelDoesNotRunSearchNativelyWhenNoEndpointListsTheWebSearchTool() {
        val transport = FakeTransport { _, _ ->
            endpointsJson(
                """{"name":"A","native_tools":{"openrouter:apply_patch":{"type":"apply_patch"}}}""",
                """{"name":"B","native_tools":null}""",
                """{"name":"C"}""",
            )
        }

        assertEquals(false, runBlocking { ModelsRepository(settings, transport).supportsNativeWebSearch("a/b") })
    }

    @Test
    fun aModelRunsFetchNativelyWhenAnyEndpointListsTheWebFetchTool() {
        val transport = FakeTransport { _, _ ->
            endpointsJson(
                """{"name":"Azure","native_tools":{"openrouter:web_search":{"type":"web_search"}}}""",
                """{"name":"Anthropic","native_tools":{"openrouter:web_fetch":{"type":"web_fetch"}}}""",
            )
        }

        assertEquals(true, runBlocking { ModelsRepository(settings, transport).supportsNativeWebFetch("a/b") })
    }

    @Test
    fun aModelDoesNotRunFetchNativelyWhenNoEndpointListsTheWebFetchTool() {
        val transport = FakeTransport { _, _ ->
            endpointsJson(
                """{"name":"A","native_tools":{"openrouter:web_search":{"type":"web_search"}}}""",
                """{"name":"B","native_tools":null}""",
            )
        }

        assertEquals(false, runBlocking { ModelsRepository(settings, transport).supportsNativeWebFetch("a/b") })
    }

    @Test
    fun aModelWithNoEndpointsDoesNotRunSearchNatively() {
        val transport = FakeTransport { _, _ -> endpointsJson() }

        assertEquals(false, runBlocking { ModelsRepository(settings, transport).supportsNativeWebSearch("a/b") })
    }

    @Test
    fun aFailedEndpointsReadThrows() {
        val transport = FakeTransport { _, _ -> throw HttpStatusException(404) }

        assertThrows(IOException::class.java) {
            runBlocking { ModelsRepository(settings, transport).supportsNativeWebSearch("a/b") }
        }
    }

    @Test
    fun theProvidersOfAModelAreTheEndpointsWithTheirNamesAndTags() {
        val transport = FakeTransport { _, _ ->
            endpointsJson(
                """{"provider_name":"Google","tag":"google-vertex/global"}""",
                """{"provider_name":"Anthropic","tag":"anthropic"}""",
            )
        }

        val providers = runBlocking { ModelsRepository(settings, transport).loadProviders("a/b") }

        assertEquals(
            listOf(ModelProvider("Google", "google-vertex/global"), ModelProvider("Anthropic", "anthropic")),
            providers,
        )
        assertEquals("$BASE_URL/models/a/b/endpoints", transport.requests.single().url)
        assertEquals(null, transport.requests.single().bearerToken)
    }

    @Test
    fun aProviderWithTwoEndpointsIsListedOnce() {
        val transport = FakeTransport { _, _ ->
            endpointsJson(
                """{"provider_name":"Anthropic","tag":"anthropic"}""",
                """{"provider_name":"Anthropic","tag":"anthropic"}""",
                """{"provider_name":"Azure","tag":"azure/global"}""",
            )
        }

        val providers = runBlocking { ModelsRepository(settings, transport).loadProviders("a/b") }

        assertEquals(listOf(ModelProvider("Anthropic", "anthropic"), ModelProvider("Azure", "azure/global")), providers)
    }

    @Test
    fun anEndpointWithoutATagIsSkippedAndAnEndpointWithoutANameIsNamedByItsTag() {
        val transport = FakeTransport { _, _ ->
            endpointsJson("""{"provider_name":"Broken"}""", """{"tag":"anthropic"}""")
        }

        val providers = runBlocking { ModelsRepository(settings, transport).loadProviders("a/b") }

        assertEquals(listOf(ModelProvider("anthropic", "anthropic")), providers)
    }

    @Test
    fun providersWithTheSameNameAreDisambiguatedByTheirTagVariant() {
        val transport = FakeTransport { _, _ ->
            endpointsJson(
                """{"provider_name":"Mistral","tag":"mistral/contributor"}""",
                """{"provider_name":"Mistral","tag":"mistral/zdr"}""",
                """{"provider_name":"Google","tag":"google-vertex/global"}""",
            )
        }

        val providers = runBlocking { ModelsRepository(settings, transport).loadProviders("a/b") }

        assertEquals(
            listOf(
                ModelProvider("Mistral Contributor", "mistral/contributor"),
                ModelProvider("Mistral Zdr", "mistral/zdr"),
                ModelProvider("Google", "google-vertex/global"),
            ),
            providers,
        )
    }

    @Test
    fun aFailedProvidersReadThrows() {
        val transport = FakeTransport { _, _ -> throw HttpStatusException(500) }

        assertThrows(IOException::class.java) {
            runBlocking { ModelsRepository(settings, transport).loadProviders("a/b") }
        }
    }

    @Test
    fun webSearchModeCatalogUsesTheSavedKeyAndParsesTheResponse() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        val transport = FakeTransport { _, _ ->
            """{"data":{"engines":[{"id":"exa","default_mode":"auto","pricing":[
                {"mode":"instant","price":1,"future_field":true},{"mode":"auto"}],"future_field":true}],
                "future_field":true},"future_field":true}"""
        }

        val catalog = runBlocking { ModelsRepository(settings, transport).loadWebSearchModeCatalog() }

        assertEquals(WEB_SEARCH_MODES_URL, transport.requests.single().url)
        assertEquals("sk-or-v1-valid", transport.requests.single().bearerToken)
        assertEquals(
            listOf(WebSearchMode.Instant, WebSearchMode.Auto),
            catalog.modesFor(WebSearchEngine.Exa),
        )
        assertEquals(WebSearchMode.Auto, catalog.defaultModeFor(WebSearchEngine.Exa))
        assertEquals(emptyList<WebSearchMode>(), catalog.modesFor(WebSearchEngine.Parallel))
    }

    @Test
    fun webSearchModeCatalogKeepsDistinctArbitraryModesAndResolvesTheDefault() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        val transport = FakeTransport { _, _ ->
            """{"data":{"engines":[{"id":"exa","default_mode":"second","pricing":[
                {"mode":"future"},{"mode":null},{"mode":"future"},{"mode":"second"},{"mode":"future"}
            ]}]}}"""
        }

        val catalog = runBlocking { ModelsRepository(settings, transport).loadWebSearchModeCatalog() }

        assertEquals(
            listOf(WebSearchMode("future"), WebSearchMode("second")),
            catalog.modesFor(WebSearchEngine.Exa),
        )
        assertEquals(WebSearchMode("second"), catalog.defaultModeFor(WebSearchEngine.Exa))
        assertEquals(
            WebSearchMode("future"),
            catalog.resolveMode(WebSearchEngine.Exa, WebSearchMode("future")),
        )
        assertEquals(
            WebSearchMode("second"),
            catalog.resolveMode(WebSearchEngine.Exa, WebSearchMode("missing")),
        )
        assertEquals(WebSearchMode("second"), catalog.resolveMode(WebSearchEngine.Exa, null))
    }

    @Test
    fun webSearchModeCatalogUsesTheFirstModeWhenNoDefaultIsAvailable() {
        val first = WebSearchMode("first")
        val second = WebSearchMode("second")

        listOf(null, WebSearchMode("missing")).forEach { default ->
            val catalog = WebSearchModeCatalog(
                mapOf(
                    WebSearchEngine.Exa.apiValue to WebSearchModeCatalog.EngineModes(
                        modes = listOf(first, second),
                        defaultMode = default,
                    ),
                ),
            )
            assertEquals(first, catalog.resolveMode(WebSearchEngine.Exa, null))
            assertEquals(first, catalog.resolveMode(WebSearchEngine.Exa, WebSearchMode("unsaved")))
        }
    }

    @Test
    fun aBlankKeySkipsTheWebSearchModeCatalogRequestUntilAKeyIsSaved() {
        settings.saveOpenRouterKey(" ")
        val transport = FakeTransport { _, _ -> WEB_SEARCH_MODES_JSON }
        val repository = ModelsRepository(settings, transport)

        assertEquals(WebSearchModeCatalog.Fallback, runBlocking { repository.loadWebSearchModeCatalog() })
        assertEquals(0, transport.requests.size)

        settings.saveOpenRouterKey("sk-or-v1-valid")

        val catalog = runBlocking { repository.loadWebSearchModeCatalog() }
        assertEquals(listOf(WebSearchMode.Auto), catalog.modesFor(WebSearchEngine.Exa))
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun malformedWebSearchModeCatalogsFallBackWithoutBeingCached() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        val responses = listOf(
            "not json",
            """{}""",
            """{"data":{}}""",
            """{"data":{"engines":[{"id":"exa","default_mode":"auto"}]}}""",
            """{"data":{"engines":[{"default_mode":"auto","pricing":[]}]}}""",
            """{"data":{"engines":[{"id":"exa","pricing":[]}]}}""",
            """{"data":{"engines":[{"id":"exa","default_mode":"auto","pricing":[{}]}]}}""",
        )
        var responseIndex = 0
        val transport = FakeTransport { _, _ -> responses[responseIndex++] }
        val repository = ModelsRepository(settings, transport)

        responses.indices.forEach {
            assertEquals(WebSearchModeCatalog.Fallback, runBlocking { repository.loadWebSearchModeCatalog() })
        }

        assertEquals(responses.size, transport.requests.size)
    }

    @Test
    fun anHttpErrorWebSearchModeCatalogLoadFallsBack() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        val transport = FakeTransport { _, _ -> throw HttpStatusException(503) }

        val catalog = runBlocking { ModelsRepository(settings, transport).loadWebSearchModeCatalog() }

        assertEquals(WebSearchModeCatalog.Fallback, catalog)
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun aSuccessfulWebSearchModeCatalogIsCached() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        val transport = FakeTransport { _, _ -> WEB_SEARCH_MODES_JSON }
        val repository = ModelsRepository(settings, transport)

        val first = runBlocking { repository.loadWebSearchModeCatalog() }
        val second = runBlocking { repository.loadWebSearchModeCatalog() }

        assertEquals(first, second)
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun aFailedWebSearchModeCatalogLoadIsRetried() {
        settings.saveOpenRouterKey("sk-or-v1-valid")
        var shouldFail = true
        val transport = FakeTransport { _, _ ->
            if (shouldFail) throw IOException("offline") else WEB_SEARCH_MODES_JSON
        }
        val repository = ModelsRepository(settings, transport)

        assertEquals(WebSearchModeCatalog.Fallback, runBlocking { repository.loadWebSearchModeCatalog() })
        shouldFail = false
        val catalog = runBlocking { repository.loadWebSearchModeCatalog() }

        assertEquals(listOf(WebSearchMode.Auto), catalog.modesFor(WebSearchEngine.Exa))
        assertEquals(2, transport.requests.size)
    }

    @Test
    fun concurrentWebSearchModeCatalogLoadsShareOneRequest() {
        runBlocking {
            settings.saveOpenRouterKey("sk-or-v1-valid")
            val transport = FakeTransport { _, _ ->
                yield()
                WEB_SEARCH_MODES_JSON
            }
            val repository = ModelsRepository(settings, transport)

            val first = async { repository.loadWebSearchModeCatalog() }
            val second = async { repository.loadWebSearchModeCatalog() }

            assertEquals(first.await(), second.await())
            assertEquals(1, transport.requests.size)
        }
    }

    private fun loadImageEndpointParameters(vararg supportedParameters: String): ImageEndpointParameters {
        val response = supportedParameters.joinToString(
            prefix = "{\"endpoints\":[",
            postfix = "]}",
            separator = ",",
        ) { """{"supported_parameters":$it}""" }
        val transport = FakeTransport { _, _ -> response }
        return runBlocking {
            ModelsRepository(settings, transport).loadImageEndpointParameters("a/image")
        }
    }

    private fun endpointsJson(vararg endpoints: String): String =
        endpoints.joinToString(prefix = "{\"data\":{\"id\":\"a/b\",\"endpoints\":[", postfix = "]}}", separator = ",")

    private fun offsetOf(url: String): Int = url.substringAfter("offset=").toInt()

    private class FakeTransport(
        private val respond: suspend (url: String, bearerToken: String?) -> String,
    ) : ModelsTransport {
        val requests = mutableListOf<Request>()

        override suspend fun get(url: String, bearerToken: String?): String {
            requests += Request(url, bearerToken)
            return respond(url, bearerToken)
        }

        data class Request(val url: String, val bearerToken: String?)
    }

    private companion object {
        const val PUBLIC_URL = "https://openrouter.ai/api/v1/models"
        const val USER_URL = "https://openrouter.ai/api/v1/models/user"
        const val BASE_URL = "https://openrouter.ai/api/v1"
        const val IMAGE_MODELS_URL = "https://openrouter.ai/api/v1/images/models"
        const val VIDEO_MODELS_URL = "https://openrouter.ai/api/v1/videos/models"
        const val SPEECH_MODELS_URL = "https://openrouter.ai/api/v1/audio/speech/models"
        const val TRANSCRIPTION_MODELS_URL = "https://openrouter.ai/api/v1/audio/transcriptions/models"
        const val WEB_SEARCH_MODES_URL = "https://openrouter.ai/api/v1/tools/openrouter:web_search"
        const val WEB_SEARCH_MODES_JSON =
            """{"data":{"engines":[{"id":"exa","default_mode":"auto","pricing":[{"mode":"auto"}]}]}}"""

        /** Returns [ids] for the first page and an empty page after it, as a server does past the end. */
        fun firstPage(url: String, vararg ids: String): String =
            if (url.contains("offset=0")) catalogJson(*ids) else catalogJson()

        fun catalogJson(vararg ids: String): String =
            ids.joinToString(prefix = "{\"data\":[", postfix = "]}", separator = ",") {
                "{\"id\":\"$it\",\"name\":\"Model $it\",\"pricing\":{\"prompt\":\"-1\"}}"
            }
    }
}
