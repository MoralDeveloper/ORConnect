package com.example.aichat.ui.video

import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.video.VideoGenerationRequest
import com.example.aichat.ui.generation.GenerationParameterErrorReason
import com.example.aichat.ui.generation.GenerationParameterValidationException
import com.example.aichat.ui.generation.parseGenerationParameter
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
    try {
        return parseGenerationParameter(name, descriptor, raw)
    } catch (failure: GenerationParameterValidationException) {
        throw VideoRequestValidationException(
            VideoGenerationError.InvalidParameter(
                failure.parameter,
                when (failure.reason) {
                    GenerationParameterErrorReason.Choice -> VideoParameterErrorReason.Choice
                    GenerationParameterErrorReason.Integer -> VideoParameterErrorReason.Integer
                    GenerationParameterErrorReason.Number -> VideoParameterErrorReason.Number
                    GenerationParameterErrorReason.Range -> VideoParameterErrorReason.Range
                    GenerationParameterErrorReason.UnsupportedType -> VideoParameterErrorReason.UnsupportedType
                },
                failure.min,
                failure.max,
            ),
        )
    }
}

private fun invalidChoice(name: String) = VideoRequestValidationException(
    VideoGenerationError.InvalidParameter(name, VideoParameterErrorReason.Choice),
)
