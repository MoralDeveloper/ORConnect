package com.example.aichat.data.chat

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** What one `data:` payload of an OpenRouter chat stream means. */
internal sealed interface StreamEvent {
    /** A text fragment to append to the reply. */
    data class Text(val text: String) : StreamEvent

    /** A chunk without text, such as the final chunk that only carries usage. */
    data object Empty : StreamEvent

    /**
     * Fragments of tool calls, which the model streams over several chunks. [text] is the text sent in the same chunk,
     * if any, which comes before the calls in the reply.
     */
    data class ToolCalls(val calls: List<ToolCallDelta>, val text: String?) : StreamEvent

    /**
     * Web sources the model cites, sent as annotations with their URLs. [text] is the text sent in the same chunk, if
     * any, and is null when it is empty.
     */
    data class Sources(val urls: List<String>, val text: String?) : StreamEvent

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
 * One fragment of a tool call. A call is streamed over several chunks, and [index] says which call the fragment extends.
 * [id] and [name] come with the first fragment of a call, and [arguments] is a piece of its JSON arguments.
 */
internal data class ToolCallDelta(val index: Int, val id: String?, val name: String?, val arguments: String?)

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
    val toolCalls = toolCallDeltasOf(delta?.get("tool_calls"))
    if (toolCalls.isNotEmpty()) return StreamEvent.ToolCalls(toolCalls, text)
    val sources = sourceUrlsOf(delta?.get("annotations"))
    if (sources.isNotEmpty()) return StreamEvent.Sources(sources, text?.takeIf { it.isNotEmpty() })
    return if (text == null) StreamEvent.Empty else StreamEvent.Text(text)
}

/** Reads the URLs of the `url_citation` annotations in a delta. Other kinds of annotation are ignored. */
private fun sourceUrlsOf(element: JsonElement?): List<String> =
    (element as? JsonArray).orEmpty().mapNotNull { item ->
        val citation = (item as? JsonObject)?.get("url_citation") as? JsonObject
        stringOf(citation?.get("url"))
    }

/** Reads the fragments in a `tool_calls` array. A fragment without an `index` takes its position in the array. */
private fun toolCallDeltasOf(element: JsonElement?): List<ToolCallDelta> =
    (element as? JsonArray).orEmpty().mapIndexedNotNull { position, item ->
        val call = item as? JsonObject ?: return@mapIndexedNotNull null
        val function = call["function"] as? JsonObject
        ToolCallDelta(
            index = (call["index"] as? JsonPrimitive)?.intOrNull ?: position,
            id = stringOf(call["id"]),
            name = stringOf(function?.get("name")),
            arguments = stringOf(function?.get("arguments")),
        )
    }

private fun stringOf(element: JsonElement?): String? = (element as? JsonPrimitive)?.takeIf { it.isString }?.content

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
