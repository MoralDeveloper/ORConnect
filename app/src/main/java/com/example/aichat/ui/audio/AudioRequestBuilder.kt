package com.example.aichat.ui.audio

import com.example.aichat.data.audio.AudioInput
import com.example.aichat.data.audio.AudioSpeechRequest
import com.example.aichat.data.audio.AudioTranscriptionRequest
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.ui.generation.GenerationParameterErrorReason
import com.example.aichat.ui.generation.GenerationParameterValidationException
import com.example.aichat.ui.generation.parseGenerationParameter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

sealed interface AudioGenerationError {
    data class InvalidParameter(
        val parameter: String,
        val reason: GenerationParameterErrorReason,
        val min: Double? = null,
        val max: Double? = null,
    ) : AudioGenerationError

    data class EmptyArray(val parameter: String) : AudioGenerationError

    data class TooManyItems(val parameter: String, val maxItems: Int) : AudioGenerationError
}

internal class AudioRequestValidationException(
    val error: AudioGenerationError,
) : IllegalArgumentException()

internal fun buildAudioSpeechRequest(
    model: OpenRouterModel,
    input: String,
    rawValues: Map<String, String>,
    providerTag: String? = null,
    zeroDataRetention: Boolean = false,
): AudioSpeechRequest {
    val parameters = parseAudioParameters(model, rawValues)
    val formatDescriptor = model.audioParameters[ResponseFormatParameter]
    if (formatDescriptor != null && ResponseFormatParameter !in parameters) {
        preferredAudioFormat(formatDescriptor)?.let { format ->
            parameters[ResponseFormatParameter] = JsonPrimitive(format)
        }
    }
    return AudioSpeechRequest(
        model = model.id,
        input = input.trim(),
        parameters = parameters,
        provider = audioProviderPreferences(providerTag, zeroDataRetention),
    )
}

internal fun buildAudioTranscriptionRequest(
    model: OpenRouterModel,
    audio: AudioInput,
    prompt: String = "",
    rawValues: Map<String, String>,
    providerTag: String? = null,
    zeroDataRetention: Boolean = false,
): AudioTranscriptionRequest = AudioTranscriptionRequest(
    model = model.id,
    audio = audio,
    prompt = prompt.trim(),
    parameters = parseAudioParameters(model, rawValues),
    provider = audioProviderPreferences(providerTag, zeroDataRetention),
)

internal fun filterCompatibleAudioParameters(
    model: OpenRouterModel,
    values: Map<String, String>,
): Map<String, String> = model.audioParameters.mapNotNull { (name, descriptor) ->
    val raw = values[name]?.trim().orEmpty()
    if (raw.isNotEmpty() &&
        isAudioParameterApplicable(name, model, rawValues = values) &&
        isValidAudioParameterValue(name, descriptor, raw)
    ) {
        name to raw
    } else {
        null
    }
}.toMap()

internal fun isAudioParameterApplicable(
    name: String,
    model: OpenRouterModel,
    rawValues: Map<String, String>,
): Boolean {
    if (!model.supportsAudioTranscription ||
        name != TimestampGranularitiesParameter && name != DiarizeParameter
    ) {
        return true
    }
    return rawValues[ResponseFormatParameter]?.trim() == VerboseJsonFormat
}

internal fun isValidAudioParameterValue(
    name: String,
    descriptor: ParameterDescriptor,
    raw: String,
): Boolean = try {
    parseAudioParameter(name, descriptor, raw)
    true
} catch (_: AudioRequestValidationException) {
    false
}

internal fun parseAudioParameter(
    name: String,
    descriptor: ParameterDescriptor,
    raw: String,
): JsonElement {
    if (descriptor.type.equals("array", ignoreCase = true)) {
        val items = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (items.isEmpty()) {
            throw AudioRequestValidationException(AudioGenerationError.EmptyArray(name))
        }
        val maxItems = descriptor.maxItems
        if (maxItems != null && items.size > maxItems) {
            throw AudioRequestValidationException(AudioGenerationError.TooManyItems(name, maxItems))
        }
        val itemDescriptor = descriptor.items ?: ParameterDescriptor(type = "string")
        return JsonArray(items.map { item -> parseAudioParameter(name, itemDescriptor, item) })
    }
    if (descriptor.type.equals("unknown", ignoreCase = true) && descriptor.values.isEmpty()) {
        return JsonPrimitive(raw)
    }
    return try {
        parseGenerationParameter(name, descriptor, raw)
    } catch (failure: GenerationParameterValidationException) {
        throw AudioRequestValidationException(
            AudioGenerationError.InvalidParameter(
                failure.parameter,
                failure.reason,
                failure.min,
                failure.max,
            ),
        )
    }
}

private fun parseAudioParameters(
    model: OpenRouterModel,
    rawValues: Map<String, String>,
): LinkedHashMap<String, JsonElement> {
    val parameters = linkedMapOf<String, JsonElement>()
    model.audioParameters.forEach { (name, descriptor) ->
        val raw = rawValues[name]?.trim().orEmpty()
        if (raw.isNotEmpty() && isAudioParameterApplicable(name, model, rawValues)) {
            parameters[name] = parseAudioParameter(name, descriptor, raw)
        }
    }
    return parameters
}

private fun preferredAudioFormat(descriptor: ParameterDescriptor): String? {
    val advertised = descriptor.values.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet()
    return PreferredAudioFormats.firstOrNull { it in advertised }
}

private fun audioProviderPreferences(providerTag: String?, zeroDataRetention: Boolean): JsonObject? {
    if (providerTag == null && !zeroDataRetention) return null
    return buildJsonObject {
        if (zeroDataRetention) put("zdr", true)
        if (providerTag != null) put("only", JsonArray(listOf(JsonPrimitive(providerTag))))
    }
}

internal const val ResponseFormatParameter = "response_format"
internal const val TimestampGranularitiesParameter = "timestamp_granularities"
internal const val DiarizeParameter = "diarize"
private const val VerboseJsonFormat = "verbose_json"
private val PreferredAudioFormats = listOf("mp3", "wav", "opus", "flac", "pcm")
