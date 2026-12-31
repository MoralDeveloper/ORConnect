package com.example.aichat.ui.image

import com.example.aichat.data.models.ImageGenerationCapabilities
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.ModalityDescriptor
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.ui.generation.GenerationParameterErrorReason
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageRequestBuilderTest {
    @Test
    fun requestTrimsThePromptAndSendsTypedAdvertisedParameters() {
        val request = buildImageGenerationRequest(
            imageModel(),
            "  A red panda  ",
            mapOf(
                "resolution" to " 2K ",
                "aspect_ratio" to "16:9",
                "seed" to "42",
                "n" to "2",
                "score" to "0.75",
                "flags" to "true",
                "unknown" to "ignored",
                "response_format" to "url",
            ),
        )

        assertEquals("vendor/image", request.model)
        assertEquals("A red panda", request.prompt)
        assertEquals(JsonPrimitive("2K"), request.parameters["resolution"])
        assertEquals(JsonPrimitive("16:9"), request.parameters["aspect_ratio"])
        assertEquals(JsonPrimitive(42L), request.parameters["seed"])
        assertEquals(JsonPrimitive(2L), request.parameters["n"])
        assertEquals(JsonPrimitive(0.75), request.parameters["score"])
        assertEquals(JsonPrimitive(true), request.parameters["flags"])
        assertTrue("unknown" !in request.parameters)
        assertTrue("response_format" !in request.parameters)
    }

    @Test
    fun blankValuesAreOmitted() {
        val request = buildImageGenerationRequest(
            imageModel(),
            "Prompt",
            mapOf("resolution" to " ", "seed" to ""),
        )

        assertTrue(request.parameters.isEmpty())
    }

    @Test
    fun singleImageEndpointsDropTheSavedCount() {
        val model = imageModel(singleImageOnly = true)

        val request = buildImageGenerationRequest(model, "Prompt", mapOf("n" to "2", "seed" to "42"))
        val restored = filterCompatibleImageParameters(model, mapOf("n" to "2", "seed" to "42"))

        assertEquals(mapOf("seed" to JsonPrimitive(42L)), request.parameters)
        assertEquals(mapOf("seed" to "42"), restored)
    }

    @Test
    fun imageRangesAreSerializedAsIntegers() {
        val model = imageModel(
            mapOf("n" to ParameterDescriptor(type = "range", min = 1.0, max = 10.0)),
        )

        val request = buildImageGenerationRequest(model, "Prompt", mapOf("n" to "2"))
        val failure = assertThrows(ImageRequestValidationException::class.java) {
            buildImageGenerationRequest(model, "Prompt", mapOf("n" to "1.5"))
        }

        assertEquals(JsonPrimitive(2L), request.parameters["n"])
        val error = failure.error as ImageGenerationError.InvalidParameter
        assertEquals(GenerationParameterErrorReason.Integer, error.reason)
    }

    @Test
    fun endpointOutputCompressionBoundsAreInclusiveAndIntegral() {
        val model = imageModel(
            endpointParameterRanges = mapOf(
                "output_compression" to ParameterDescriptor(type = "integer", min = 10.0, max = 90.0),
            ),
        )

        val minimum = buildImageGenerationRequest(
            model,
            "Prompt",
            mapOf("output_format" to "jpeg", "output_compression" to "10"),
        )
        val maximum = buildImageGenerationRequest(
            model,
            "Prompt",
            mapOf("output_format" to "jpeg", "output_compression" to "90"),
        )
        val failure = assertThrows(ImageRequestValidationException::class.java) {
            buildImageGenerationRequest(
                model,
                "Prompt",
                mapOf("output_format" to "jpeg", "output_compression" to "10.5"),
            )
        }

        assertEquals(JsonPrimitive(10L), minimum.parameters["output_compression"])
        assertEquals(JsonPrimitive(90L), maximum.parameters["output_compression"])
        val error = failure.error as ImageGenerationError.InvalidParameter
        assertEquals("output_compression", error.parameter)
        assertEquals(GenerationParameterErrorReason.Integer, error.reason)
    }

    @Test
    fun endpointOutputCompressionOverlayReportsItsBounds() {
        val model = imageModel(
            parameters = defaultParameters() + mapOf(
                "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
            ),
            endpointParameterRanges = mapOf(
                "output_compression" to ParameterDescriptor(type = "integer", min = 10.0, max = 90.0),
            ),
        )

        val failure = assertThrows(ImageRequestValidationException::class.java) {
            buildImageGenerationRequest(
                model,
                "Prompt",
                mapOf("output_format" to "jpeg", "output_compression" to "91"),
            )
        }

        val error = failure.error as ImageGenerationError.InvalidParameter
        assertEquals("output_compression", error.parameter)
        assertEquals(GenerationParameterErrorReason.Range, error.reason)
        assertEquals(10.0, error.min)
        assertEquals(90.0, error.max)
    }

    @Test
    fun formatSpecificParametersAreOnlySentForCompatibleFormats() {
        val model = imageModel(
            mapOf(
                "output_format" to ParameterDescriptor(
                    type = "enum",
                    values = listOf(
                        JsonPrimitive("png"),
                        JsonPrimitive("jpeg"),
                        JsonPrimitive("webp"),
                        JsonPrimitive("gif"),
                    ),
                ),
                "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
                "frame_count" to ParameterDescriptor(type = "integer", min = 2.0, max = 64.0),
                "frame_duration_ms" to ParameterDescriptor(type = "integer", min = 20.0, max = 2_000.0),
                "seed" to ParameterDescriptor(type = "integer"),
            ),
        )
        val values = mapOf(
            "output_compression" to "50",
            "frame_count" to "8",
            "frame_duration_ms" to "100",
            "seed" to "42",
        )
        val expectations = mapOf(
            "jpeg" to setOf("output_format", "output_compression", "seed"),
            "webp" to setOf("output_format", "output_compression", "seed"),
            "gif" to setOf("output_format", "frame_count", "frame_duration_ms", "seed"),
            "png" to setOf("output_format", "seed"),
            "" to setOf("seed"),
        )

        expectations.forEach { (format, expectedKeys) ->
            val request = buildImageGenerationRequest(
                model,
                "Prompt",
                values + ("output_format" to format),
            )

            assertEquals("Format: $format", expectedKeys, request.parameters.keys)
        }
        val hiddenInvalidValues = buildImageGenerationRequest(
            model,
            "Prompt",
            mapOf(
                "output_format" to "png",
                "output_compression" to "invalid",
                "frame_count" to "invalid",
                "frame_duration_ms" to "invalid",
            ),
        )
        assertEquals(setOf("output_format"), hiddenInvalidValues.parameters.keys)
    }

    @Test
    fun missingOutputFormatDescriptorKeepsLegacyCompressionButBlocksFrameParameters() {
        val parameters = mapOf(
            "output_compression" to ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
            "frame_count" to ParameterDescriptor(type = "integer", min = 2.0, max = 64.0),
            "frame_duration_ms" to ParameterDescriptor(type = "integer", min = 20.0, max = 2_000.0),
            "seed" to ParameterDescriptor(type = "integer"),
        )
        val request = buildImageGenerationRequest(
            imageModel(parameters),
            "Prompt",
            mapOf(
                "output_format" to "gif",
                "output_compression" to "50",
                "frame_count" to "8",
                "frame_duration_ms" to "100",
                "seed" to "42",
            ),
        )

        assertEquals(
            mapOf("output_compression" to JsonPrimitive(50L), "seed" to JsonPrimitive(42L)),
            request.parameters,
        )
        assertTrue(isImageParameterApplicable("output_compression", parameters, emptyMap()))
        assertTrue(
            !isImageParameterApplicable(
                "frame_count",
                parameters,
                mapOf("output_format" to "gif"),
            ),
        )
    }

    @Test
    fun invalidAdvertisedOutputFormatDoesNotActivateConditionalRows() {
        val parameters = mapOf(
            "output_format" to ParameterDescriptor(
                type = "enum",
                values = listOf(JsonPrimitive("png"), JsonPrimitive("jpeg")),
            ),
            "output_compression" to ParameterDescriptor(type = "integer"),
            "frame_count" to ParameterDescriptor(type = "integer"),
        )
        val values = mapOf("output_format" to "gif")

        assertTrue(!isImageParameterApplicable("output_compression", parameters, values))
        assertTrue(!isImageParameterApplicable("frame_count", parameters, values))
    }

    @Test
    fun narrowedIntegerChoicesEnforceSyntaxBoundsAndMembership() {
        val model = imageModel(
            parameters = mapOf(
                "n" to ParameterDescriptor(
                    type = "integer",
                    values = listOf(JsonPrimitive(1), JsonPrimitive(4)),
                    min = 1.0,
                    max = 4.0,
                ),
            ),
            endpointParameterRanges = mapOf(
                "n" to ParameterDescriptor(type = "integer", min = 1.0, max = 2.0),
            ),
        )

        val request = buildImageGenerationRequest(model, "Prompt", mapOf("n" to "1"))
        val outsideBounds = assertThrows(ImageRequestValidationException::class.java) {
            buildImageGenerationRequest(model, "Prompt", mapOf("n" to "4"))
        }
        val nonInteger = assertThrows(ImageRequestValidationException::class.java) {
            buildImageGenerationRequest(model, "Prompt", mapOf("n" to "1.5"))
        }
        val notAdvertised = assertThrows(ImageRequestValidationException::class.java) {
            buildImageGenerationRequest(model, "Prompt", mapOf("n" to "2"))
        }

        assertEquals(JsonPrimitive(1L), request.parameters["n"])
        assertEquals(
            GenerationParameterErrorReason.Range,
            (outsideBounds.error as ImageGenerationError.InvalidParameter).reason,
        )
        assertEquals(
            GenerationParameterErrorReason.Integer,
            (nonInteger.error as ImageGenerationError.InvalidParameter).reason,
        )
        assertEquals(
            GenerationParameterErrorReason.Choice,
            (notAdvertised.error as ImageGenerationError.InvalidParameter).reason,
        )
    }

    @Test
    fun unknownDescriptorsForKnownStringParametersRemainEditable() {
        val model = imageModel(
            mapOf("size" to ParameterDescriptor(type = "unknown")),
        )

        val request = buildImageGenerationRequest(model, "Prompt", mapOf("size" to "2K"))
        val restored = filterCompatibleImageParameters(model, mapOf("size" to "2K"))

        assertEquals(JsonPrimitive("2K"), request.parameters["size"])
        assertEquals(mapOf("size" to "2K"), restored)
    }

    @Test
    fun invalidChoiceReportsTheParameter() {
        val failure = assertThrows(ImageRequestValidationException::class.java) {
            buildImageGenerationRequest(imageModel(), "Prompt", mapOf("resolution" to "8K"))
        }

        val error = failure.error as ImageGenerationError.InvalidParameter
        assertEquals("resolution", error.parameter)
        assertEquals(GenerationParameterErrorReason.Choice, error.reason)
    }

    @Test
    fun invalidIntegerReportsTheParameter() {
        val failure = assertThrows(ImageRequestValidationException::class.java) {
            buildImageGenerationRequest(imageModel(), "Prompt", mapOf("seed" to "1.5"))
        }

        val error = failure.error as ImageGenerationError.InvalidParameter
        assertEquals("seed", error.parameter)
        assertEquals(GenerationParameterErrorReason.Integer, error.reason)
    }

    @Test
    fun outOfRangeNumberReportsItsBounds() {
        val failure = assertThrows(ImageRequestValidationException::class.java) {
            buildImageGenerationRequest(imageModel(), "Prompt", mapOf("score" to "2"))
        }

        val error = failure.error as ImageGenerationError.InvalidParameter
        assertEquals(GenerationParameterErrorReason.Range, error.reason)
        assertEquals(0.0, error.min)
        assertEquals(1.0, error.max)
    }

    @Test
    fun unsupportedDescriptorTypeIsRejected() {
        val model = imageModel(
            mapOf("metadata" to ParameterDescriptor(type = "object")),
        )

        val failure = assertThrows(ImageRequestValidationException::class.java) {
            buildImageGenerationRequest(model, "Prompt", mapOf("metadata" to "value"))
        }

        val error = failure.error as ImageGenerationError.InvalidParameter
        assertEquals(GenerationParameterErrorReason.UnsupportedType, error.reason)
    }

    @Test
    fun explicitPixelSizeConflictsWithSeparateSizingParameters() {
        val failure = assertThrows(ImageRequestValidationException::class.java) {
            buildImageGenerationRequest(
                imageModel(),
                "Prompt",
                mapOf("size" to "1024x1024", "aspect_ratio" to "16:9"),
            )
        }

        assertEquals(ImageGenerationError.SizeConflict, failure.error)
    }

    @Test
    fun tierSizeKeepsAspectRatioAndOverridesResolution() {
        val request = buildImageGenerationRequest(
            imageModel(),
            "Prompt",
            mapOf("size" to "2K", "resolution" to "1K", "aspect_ratio" to "16:9"),
        )

        assertEquals(JsonPrimitive("2K"), request.parameters["size"])
        assertEquals(JsonPrimitive("16:9"), request.parameters["aspect_ratio"])
        assertTrue("resolution" !in request.parameters)
    }

    @Test
    fun compatibleSettingsDropInvalidUnknownAndConflictingValues() {
        val values = filterCompatibleImageParameters(
            imageModel(),
            mapOf(
                "resolution" to "2K",
                "aspect_ratio" to "16:9",
                "size" to "4K",
                "seed" to "wrong",
                "n" to "2",
                "unknown" to "value",
                "score" to " ",
            ),
        )

        assertEquals(
            mapOf("size" to "4K", "aspect_ratio" to "16:9", "n" to "2"),
            values,
        )
    }

    private fun imageModel(
        parameters: Map<String, ParameterDescriptor> = defaultParameters(),
        singleImageOnly: Boolean? = null,
        endpointParameterRanges: Map<String, ParameterDescriptor> = emptyMap(),
    ) = OpenRouterModel(
        id = "vendor/image",
        architecture = ModelArchitecture(
            inputModalities = listOf("text"),
            outputModalities = listOf("image"),
        ),
        endpoints = listOf("/api/v1/images"),
        imageGeneration = ImageGenerationCapabilities(
            inputModalities = listOf(ModalityDescriptor(type = "text")),
            outputModalities = listOf(
                ModalityDescriptor(type = "image", supportedParameters = parameters),
            ),
            singleImageOnly = singleImageOnly,
            endpointParameterRanges = endpointParameterRanges,
        ),
    )

    private fun defaultParameters() = linkedMapOf(
        "output_format" to ParameterDescriptor(
            type = "enum",
            values = listOf(
                JsonPrimitive("png"),
                JsonPrimitive("jpeg"),
                JsonPrimitive("webp"),
                JsonPrimitive("gif"),
            ),
        ),
        "resolution" to ParameterDescriptor(
            type = "enum",
            values = listOf(JsonPrimitive("1K"), JsonPrimitive("2K"), JsonPrimitive("4K")),
        ),
        "aspect_ratio" to ParameterDescriptor(
            type = "enum",
            values = listOf(JsonPrimitive("1:1"), JsonPrimitive("16:9")),
        ),
        "size" to ParameterDescriptor(type = "string"),
        "seed" to ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
        "n" to ParameterDescriptor(type = "integer", min = 1.0, max = 10.0),
        "score" to ParameterDescriptor(type = "number", min = 0.0, max = 1.0),
        "flags" to ParameterDescriptor(type = "boolean"),
    )
}
