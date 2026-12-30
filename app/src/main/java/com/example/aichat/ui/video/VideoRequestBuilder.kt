package com.example.aichat.ui.video

import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.video.VideoGenerationRequest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

internal class VideoRequestValidationException(
    val error: VideoGenerationError,
) : IllegalArgumentException()

internal fun buildVideoGenerationRequest(
    model: OpenRouterModel,
    prompt: String,
    rawValues: Map<String, String>,
): VideoGenerationRequest {
    val parameters = linkedMapOf<String, JsonElement>()
    model.videoParameters.forEach { (name, descriptor) ->
        val raw = rawValues[name]?.trim().orEmpty()
        if (raw.isNotEmpty()) parameters[name] = parseVideoParameter(name, descriptor, raw)
    }
    if (SizeParameter in parameters &&
        (ResolutionParameter in parameters || AspectRatioParameter in parameters)
    ) {
        throw VideoRequestValidationException(VideoGenerationError.SizeConflict)
    }
    return VideoGenerationRequest(model.id, prompt.trim(), parameters)
}

internal fun filterCompatibleVideoParameters(
    model: OpenRouterModel,
    values: Map<String, String>,
): Map<String, String> {
    val filtered = model.videoParameters.mapNotNull { (name, descriptor) ->
        val raw = values[name]?.trim().orEmpty()
        if (raw.isEmpty()) {
            null
        } else {
            try {
                parseVideoParameter(name, descriptor, raw)
                name to raw
            } catch (_: VideoRequestValidationException) {
                null
            }
        }
    }.toMap().toMutableMap()
    if (SizeParameter in filtered) {
        filtered.remove(ResolutionParameter)
        filtered.remove(AspectRatioParameter)
    }
    return filtered
}

private fun parseVideoParameter(
    name: String,
    descriptor: ParameterDescriptor,
    raw: String,
): JsonElement {
    if (name == TaskParameter) {
        val advertised = descriptor.values.any { videoParameterRawValue(it) == GenerateTask }
        if (raw != GenerateTask || !advertised) throw invalidChoice(name)
        return JsonPrimitive(raw)
    }
    if (descriptor.type.equals(BooleanParameterType, ignoreCase = true)) {
        return when (raw) {
            TrueParameterValue -> JsonPrimitive(true)
            FalseParameterValue -> JsonPrimitive(false)
            else -> throw invalidChoice(name)
        }
    }
    if (descriptor.values.isNotEmpty() ||
        descriptor.type.equals(EnumParameterType, ignoreCase = true)
    ) {
        return descriptor.values.firstOrNull { videoParameterRawValue(it) == raw }
            ?: throw invalidChoice(name)
    }
    return when (descriptor.type.lowercase()) {
        "integer" -> parseInteger(name, descriptor, raw)
        "number", "range", "float", "double" -> parseNumber(name, descriptor, raw)
        "string", "text" -> JsonPrimitive(raw)
        else -> throw VideoRequestValidationException(
            VideoGenerationError.InvalidParameter(
                name,
                VideoParameterErrorReason.UnsupportedType,
            ),
        )
    }
}

private fun parseInteger(
    name: String,
    descriptor: ParameterDescriptor,
    raw: String,
): JsonPrimitive {
    if (!IntegerSyntax.matches(raw)) {
        throw VideoRequestValidationException(
            VideoGenerationError.InvalidParameter(name, VideoParameterErrorReason.Integer),
        )
    }
    val value = raw.toLongOrNull() ?: throw VideoRequestValidationException(
        VideoGenerationError.InvalidParameter(name, VideoParameterErrorReason.Integer),
    )
    validateRange(name, descriptor, value.toDouble())
    return JsonPrimitive(value)
}

private fun parseNumber(
    name: String,
    descriptor: ParameterDescriptor,
    raw: String,
): JsonPrimitive {
    val value = if (NumberSyntax.matches(raw)) raw.toDoubleOrNull() else null
    if (value == null || !value.isFinite()) {
        throw VideoRequestValidationException(
            VideoGenerationError.InvalidParameter(name, VideoParameterErrorReason.Number),
        )
    }
    validateRange(name, descriptor, value)
    return JsonPrimitive(value)
}

private fun validateRange(name: String, descriptor: ParameterDescriptor, value: Double) {
    if ((descriptor.min != null && value < descriptor.min) ||
        (descriptor.max != null && value > descriptor.max)
    ) {
        throw VideoRequestValidationException(
            VideoGenerationError.InvalidParameter(
                name,
                VideoParameterErrorReason.Range,
                descriptor.min,
                descriptor.max,
            ),
        )
    }
}

private fun invalidChoice(name: String) = VideoRequestValidationException(
    VideoGenerationError.InvalidParameter(name, VideoParameterErrorReason.Choice),
)

private val IntegerSyntax = Regex("[+-]?[0-9]+")
private val NumberSyntax = Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?")
