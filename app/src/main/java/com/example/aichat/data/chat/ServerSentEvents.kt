package com.example.aichat.data.chat

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What one `data:` payload of an OpenRouter chat stream means. */
internal sealed interface StreamEvent {
    /** A text fragment to append to the reply. */
    data class Text(val text: String) : StreamEvent

    /** A chunk without text, such as the final chunk that only carries usage. */
    data object Empty : StreamEvent

    /** The stream is complete. */
    data object Done : StreamEvent

    /** The stream reported an error, so it ends without [Done]. [message] describes the error. */
    data class Failed(val message: String) : StreamEvent
}

private const val DonePayload = "[DONE]"
private const val DataField = "data:"

internal const val MalformedStreamMessage = "Malformed response"
internal const val UnknownErrorMessage = "Unknown error"

/**
 * Returns the payload of a `data:` line, with one optional space after the colon removed. Returns null for every
 * other line: comments (lines starting with `:`), blank separator lines, and fields this client does not use.
 */
internal fun dataPayloadOf(line: String): String? {
    if (!line.startsWith(DataField)) return null
    return line.substring(DataField.length).removePrefix(" ")
}

/**
 * Interprets one `data:` payload. Payloads that are not a JSON object are reported as [StreamEvent.Failed] rather
 * than thrown, so the caller handles every bad chunk the same way.
 */
internal fun parseStreamEvent(payload: String): StreamEvent {
    if (payload == DonePayload) return StreamEvent.Done
    val chunk = parseJsonObject(payload) ?: return StreamEvent.Failed(MalformedStreamMessage)
    chunk["error"]?.takeUnless { it is JsonNull }?.let { return StreamEvent.Failed(errorMessageOf(it) ?: UnknownErrorMessage) }

    // Only the first choice is used. Its text can be null or missing, for example on the final usage chunk.
    val choice = (chunk["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
    val delta = choice?.get("delta") as? JsonObject
    val text = (delta?.get("content") as? JsonPrimitive)?.takeIf { it.isString }?.content
    return if (text == null) StreamEvent.Empty else StreamEvent.Text(text)
}

/** The message from an OpenRouter error body, such as `{"error": {"message": "..."}}`, or null if there is none. */
internal fun errorMessageInJson(body: String): String? {
    val error = parseJsonObject(body)?.get("error") ?: return null
    return errorMessageOf(error)
}

/** Reads the message from an error value, which is either an object with a `message` or a plain string. */
private fun errorMessageOf(error: JsonElement): String? = when (error) {
    is JsonObject -> (error["message"] as? JsonPrimitive)?.contentOrNull
    is JsonPrimitive -> error.contentOrNull
    else -> null
}

private fun parseJsonObject(text: String): JsonObject? =
    try {
        Json.parseToJsonElement(text) as? JsonObject
    } catch (error: SerializationException) {
        null
    }
