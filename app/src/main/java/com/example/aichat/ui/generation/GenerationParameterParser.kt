package com.example.aichat.ui.generation

import com.example.aichat.data.models.ParameterDescriptor
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class GenerationParameterErrorReason {
    Choice,
    Integer,
    Number,
    Range,
    UnsupportedType,
}

class GenerationParameterValidationException(
    val parameter: String,
    val reason: GenerationParameterErrorReason,
    val min: Double? = null,
    val max: Double? = null,
) : IllegalArgumentException()

internal fun parseGenerationParameter(
    name: String,
    descriptor: ParameterDescriptor,
    raw: String,
): JsonElement {
    if (descriptor.type.equals("boolean", ignoreCase = true)) {
        return when (raw) {
            "true" -> JsonPrimitive(true)
            "false" -> JsonPrimitive(false)
            else -> throw invalidChoice(name)
        }
    }
    val type = descriptor.type.lowercase()
    when (type) {
        "integer" -> return parseInteger(name, descriptor, raw).also {
            validateChoice(name, descriptor, raw)
        }
        "number", "range", "float", "double" -> return parseNumber(name, descriptor, raw).also {
            validateChoice(name, descriptor, raw)
        }
    }
    if (descriptor.values.isNotEmpty() || type == "enum") {
        return descriptor.values.firstOrNull { (it as? JsonPrimitive)?.contentOrNull == raw }
            ?: throw invalidChoice(name)
    }
    return when (type) {
        "string", "text" -> JsonPrimitive(raw)
        else -> throw GenerationParameterValidationException(
            name,
            GenerationParameterErrorReason.UnsupportedType,
        )
    }
}

private fun validateChoice(name: String, descriptor: ParameterDescriptor, raw: String) {
    if (
        descriptor.values.isNotEmpty() &&
        descriptor.values.none { (it as? JsonPrimitive)?.contentOrNull == raw }
    ) {
        throw invalidChoice(name)
    }
}

private fun parseInteger(
    name: String,
    descriptor: ParameterDescriptor,
    raw: String,
): JsonPrimitive {
    if (!IntegerSyntax.matches(raw)) {
        throw GenerationParameterValidationException(name, GenerationParameterErrorReason.Integer)
    }
    val value = raw.toLongOrNull()
        ?: throw GenerationParameterValidationException(name, GenerationParameterErrorReason.Integer)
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
        throw GenerationParameterValidationException(name, GenerationParameterErrorReason.Number)
    }
    validateRange(name, descriptor, value)
    return JsonPrimitive(value)
}

private fun validateRange(name: String, descriptor: ParameterDescriptor, value: Double) {
    if ((descriptor.min != null && value < descriptor.min) ||
        (descriptor.max != null && value > descriptor.max)
    ) {
        throw GenerationParameterValidationException(
            name,
            GenerationParameterErrorReason.Range,
            descriptor.min,
            descriptor.max,
        )
    }
}

private fun invalidChoice(name: String) = GenerationParameterValidationException(
    name,
    GenerationParameterErrorReason.Choice,
)

private val IntegerSyntax = Regex("[+-]?[0-9]+")
private val NumberSyntax = Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?")
