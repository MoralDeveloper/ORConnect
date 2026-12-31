package com.example.aichat.ui.image

import com.example.aichat.data.image.ImageGenerationRequest
import com.example.aichat.data.models.GifImageOutputFormat
import com.example.aichat.data.models.ImageFrameCountParameter
import com.example.aichat.data.models.ImageFrameDurationMsParameter
import com.example.aichat.data.models.ImageOutputCompressionParameter
import com.example.aichat.data.models.ImageOutputFormatParameter
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.ui.generation.GenerationParameterErrorReason
import com.example.aichat.ui.generation.GenerationParameterValidationException
import com.example.aichat.ui.generation.parseGenerationParameter
import com.example.aichat.ui.video.AspectRatioParameter
import com.example.aichat.ui.video.ResolutionParameter
import com.example.aichat.ui.video.SizeParameter
import kotlinx.serialization.json.JsonElement

sealed interface ImageGenerationError {
    data object SizeConflict : ImageGenerationError
    data class InvalidParameter(
        val parameter: String,
        val reason: GenerationParameterErrorReason,
        val min: Double? = null,
        val max: Double? = null,
    ) : ImageGenerationError
}

internal class ImageRequestValidationException(
    val error: ImageGenerationError,
) : IllegalArgumentException()

internal fun buildImageGenerationRequest(
    model: OpenRouterModel,
    prompt: String,
    rawValues: Map<String, String>,
): ImageGenerationRequest {
    val parameters = linkedMapOf<String, JsonElement>()
    model.imageParameters.forEach { (name, descriptor) ->
        val raw = rawValues[name]?.trim().orEmpty()
        if (raw.isNotEmpty() && isImageParameterApplicable(name, model.imageParameters, rawValues)) {
            parameters[name] = parseImageParameter(name, descriptor, raw)
        }
    }
    if (SizeParameter in parameters) {
        val size = rawValues[SizeParameter]?.trim().orEmpty()
        if (PixelSizeSyntax.matches(size) &&
            (ResolutionParameter in parameters || AspectRatioParameter in parameters)
        ) {
            throw ImageRequestValidationException(ImageGenerationError.SizeConflict)
        }
        parameters.remove(ResolutionParameter)
    }
    return ImageGenerationRequest(model.id, prompt.trim(), parameters)
}

internal fun filterCompatibleImageParameters(
    model: OpenRouterModel,
    values: Map<String, String>,
): Map<String, String> {
    val filtered = model.imageParameters.mapNotNull { (name, descriptor) ->
        val raw = values[name]?.trim().orEmpty()
        if (raw.isNotEmpty() && isValidImageParameterValue(name, descriptor, raw)) {
            name to raw
        } else {
            null
        }
    }.toMap().toMutableMap()
    if (SizeParameter in filtered) {
        filtered.remove(ResolutionParameter)
        if (PixelSizeSyntax.matches(filtered[SizeParameter].orEmpty())) {
            filtered.remove(AspectRatioParameter)
        }
    }
    return filtered
}

internal fun isImageParameterApplicable(
    name: String,
    parameters: Map<String, ParameterDescriptor>,
    values: Map<String, String>,
): Boolean {
    if (name != ImageOutputCompressionParameter &&
        name != ImageFrameCountParameter &&
        name != ImageFrameDurationMsParameter
    ) {
        return true
    }
    val formatDescriptor = parameters[ImageOutputFormatParameter]
    val outputFormat = values[ImageOutputFormatParameter]?.trim().orEmpty()
    val hasValidOutputFormat = formatDescriptor != null &&
        outputFormat.isNotEmpty() &&
        isValidImageParameterValue(ImageOutputFormatParameter, formatDescriptor, outputFormat)
    return when (name) {
        ImageOutputCompressionParameter -> formatDescriptor == null ||
            hasValidOutputFormat && (outputFormat == "jpeg" || outputFormat == "webp")
        ImageFrameCountParameter, ImageFrameDurationMsParameter ->
            hasValidOutputFormat && outputFormat == GifImageOutputFormat
        else -> true
    }
}

internal fun isValidImageParameterValue(
    name: String,
    descriptor: ParameterDescriptor,
    raw: String,
): Boolean = try {
    parseImageParameter(name, descriptor, raw)
    true
} catch (_: ImageRequestValidationException) {
    false
}

private fun parseImageParameter(
    name: String,
    descriptor: ParameterDescriptor,
    raw: String,
): JsonElement = try {
    val parseDescriptor = when {
        descriptor.type.equals("range", ignoreCase = true) -> descriptor.copy(type = "integer")
        descriptor.type.equals("unknown", ignoreCase = true) && name in StringImageParameters ->
            descriptor.copy(type = "string")
        else -> descriptor
    }
    parseGenerationParameter(name, parseDescriptor, raw)
} catch (failure: GenerationParameterValidationException) {
    throw ImageRequestValidationException(
        ImageGenerationError.InvalidParameter(
            failure.parameter,
            failure.reason,
            failure.min,
            failure.max,
        ),
    )
}

private val PixelSizeSyntax = Regex("[0-9]+x[0-9]+")
private val StringImageParameters = setOf(
    SizeParameter,
    ResolutionParameter,
    AspectRatioParameter,
    "quality",
    "output_format",
    "background",
    "negative_prompt",
)
