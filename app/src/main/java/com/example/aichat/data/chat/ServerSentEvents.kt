package com.example.aichat.data.chat

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What one `data:` payload of an OpenRouter response stream means. */
internal sealed interface StreamEvent {
    /** A text fragment to append to the reply. */
    data class Text(val text: String) : StreamEvent

    /** A fragment of the model's reasoning. The reply shows it in a reasoning card, not as text. */
    data class ReasoningText(val text: String) : StreamEvent

    /** The end of the model's reasoning. Reasoning text that follows it belongs to a new reasoning card. */
    data object ReasoningEnd : StreamEvent

    /** An event without reply text, such as the creation of the response. */
    data object Empty : StreamEvent

    /** Function calls the model has finished. Each one arrives whole, once its arguments are complete. */
    data class ToolCalls(val calls: List<ToolCall>) : StreamEvent

    /**
     * Shell commands OpenRouter ran for the model, in the order they were run. [item] is the finished `openrouter:shell`
     * output item, which holds each command's output and the container it ran in.
     */
    data class Shell(val commands: List<String>, val item: JsonObject) : StreamEvent

    /** An image the model generated, as a data URL such as `data:image/jpeg;base64,...`. */
    data class Image(val dataUrl: String) : StreamEvent

    /**
     * A finished web search OpenRouter ran for the model. [query] is the text the model searched for, [sources] the URLs
     * of the pages the search returned, in the order they were returned, and [item] the finished `openrouter:web_search`
     * item, which is kept so that the model sees the search again on later requests.
     */
    data class Search(val query: String, val sources: List<String>, val item: JsonObject) : StreamEvent

    /**
     * A page OpenRouter fetched for the model, given by its URL, and the finished `openrouter:web_fetch` item, which is
     * kept so that the model sees the fetch again on later requests.
     */
    data class Fetch(val url: String, val item: JsonObject) : StreamEvent

    /**
     * A finished server tool item the app keeps for replay: a web search or a date and time lookup. [item] is sent back
     * to the model as OpenRouter returned it.
     */
    data class ServerItem(val item: JsonObject) : StreamEvent

    /** OpenRouter started its date and time tool for the model. It shows a status line, not the time itself. */
    data object DateTime : StreamEvent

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
 * Interprets one `data:` payload of a Responses API stream. Payloads that are not a JSON object are reported as
 * [StreamEvent.Failed] rather than thrown, so the caller handles every bad event the same way.
 */
internal fun parseStreamEvent(payload: String): StreamEvent {
    if (payload == DonePayload) return StreamEvent.Done
    val event = parseJsonObject(payload) ?: return StreamEvent.Failed(MalformedStreamMessage)
    event["error"]?.takeUnless { it is JsonNull }?.let { return StreamEvent.Failed(errorMessageOf(it) ?: UnknownErrorMessage) }

    return when (stringOf(event["type"])) {
        "response.output_text.delta" -> stringOf(event["delta"])?.let { StreamEvent.Text(it) } ?: StreamEvent.Empty
        "response.reasoning_text.delta" ->
            stringOf(event["delta"])?.takeIf { it.isNotEmpty() }?.let { StreamEvent.ReasoningText(it) } ?: StreamEvent.Empty
        "response.reasoning_text.done" -> StreamEvent.ReasoningEnd
        "response.output_item.added" -> dateTimeStartedOf(event["item"]) ?: StreamEvent.Empty
        "response.output_item.done" ->
            functionCallOf(event["item"]) ?: shellCallOf(event["item"]) ?: imageOf(event["item"])
                ?: webFetchOf(event["item"]) ?: webSearchOf(event["item"]) ?: serverItemOf(event["item"])
                ?: StreamEvent.Empty
        // The end of the response. OpenRouter also ends the stream with [DONE], which is handled above.
        "response.completed", "response.incomplete", "response.done" -> StreamEvent.Done
        "response.failed" -> {
            val error = (event["response"] as? JsonObject)?.get("error")
            StreamEvent.Failed(error?.let { errorMessageOf(it) } ?: UnknownErrorMessage)
        }
        "error" -> StreamEvent.Failed(stringOf(event["message"]) ?: UnknownErrorMessage)
        else -> StreamEvent.Empty
    }
}

/** Reads a finished `function_call` item. Other kinds of output item give null. */
private fun functionCallOf(element: JsonElement?): StreamEvent.ToolCalls? {
    val item = element as? JsonObject ?: return null
    if (stringOf(item["type"]) != "function_call") return null
    val call = ToolCall(
        id = stringOf(item["call_id"]).orEmpty(),
        type = "function",
        function = ToolFunction(
            name = stringOf(item["name"]).orEmpty(),
            arguments = stringOf(item["arguments"]).orEmpty(),
        ),
        itemId = stringOf(item["id"]),
    )
    return StreamEvent.ToolCalls(listOf(call))
}

/**
 * Reads a finished `openrouter:shell` item, which holds the commands OpenRouter ran in `action.commands`. An item with no
 * commands, or another kind of item, gives null.
 */
private fun shellCallOf(element: JsonElement?): StreamEvent.Shell? {
    val item = element as? JsonObject ?: return null
    if (stringOf(item["type"]) != "openrouter:shell") return null
    val action = item["action"] as? JsonObject ?: return null
    val commands = (action["commands"] as? JsonArray)?.mapNotNull { stringOf(it) }.orEmpty()
    return commands.takeIf { it.isNotEmpty() }?.let { StreamEvent.Shell(it, item) }
}

/**
 * Reads a finished `image_generation_call` item, whose `result` is the image. OpenRouter gives it as a data URL; a bare
 * base64 result is PNG data, and is given the same prefix. An item with no result, or another kind of item, gives null.
 */
private fun imageOf(element: JsonElement?): StreamEvent.Image? {
    val item = element as? JsonObject ?: return null
    if (stringOf(item["type"]) != "image_generation_call") return null
    val result = stringOf(item["result"])?.takeIf { it.isNotBlank() } ?: return null
    val dataUrl = if (result.startsWith("data:")) result else "data:image/png;base64,$result"
    return StreamEvent.Image(dataUrl)
}

/**
 * Reads a finished `openrouter:web_fetch` item, whose top-level `url` is the page it fetched. An item with no URL, or
 * another kind of item, gives null.
 */
private fun webFetchOf(element: JsonElement?): StreamEvent.Fetch? {
    val item = element as? JsonObject ?: return null
    if (stringOf(item["type"]) != "openrouter:web_fetch") return null
    return stringOf(item["url"])?.takeIf { it.isNotBlank() }?.let { StreamEvent.Fetch(it, item) }
}

/**
 * Reads a finished `openrouter:web_search` item. Its `action` holds the query the model searched for and the `sources`
 * the search returned, each with the `url` of its page; a source with no URL is left out, and a missing `sources` counts
 * as none. An item that did not complete, with no query, or another kind of item gives null, so it is only kept for
 * replay.
 */
private fun webSearchOf(element: JsonElement?): StreamEvent.Search? {
    val item = element as? JsonObject ?: return null
    if (stringOf(item["type"]) != "openrouter:web_search") return null
    val status = stringOf(item["status"])
    if (status != null && status != "completed") return null
    val action = item["action"] as? JsonObject ?: return null
    val query = stringOf(action["query"])?.takeIf { it.isNotBlank() } ?: return null
    val sources = (action["sources"] as? JsonArray).orEmpty().mapNotNull { source ->
        stringOf((source as? JsonObject)?.get("url"))?.takeIf { it.isNotBlank() }
    }
    return StreamEvent.Search(query, sources, item)
}

/**
 * Reads a finished web search or date and time item, or a server tool reasoning item, which are kept for replay. Other
 * kinds of item give null.
 */
private fun serverItemOf(element: JsonElement?): StreamEvent.ServerItem? {
    val item = element as? JsonObject ?: return null
    return StreamEvent.ServerItem(item).takeIf { isKeptServerItem(item) }
}

private fun stringOf(element: JsonElement?): String? = (element as? JsonPrimitive)?.takeIf { it.isString }?.content

/** Reads a started `openrouter:datetime` item, which OpenRouter sends when it starts the date and time tool. */
private fun dateTimeStartedOf(element: JsonElement?): StreamEvent.DateTime? {
    val item = element as? JsonObject ?: return null
    return StreamEvent.DateTime.takeIf { stringOf(item["type"]) == "openrouter:datetime" }
}

/**
 * Interprets the body of a Responses API response that was not streamed, as the events a stream of the same reply would
 * send: each output item in order, and [StreamEvent.Done] last. A body that reports an error, or is not a response,
 * gives [StreamEvent.Failed].
 */
internal fun responseEvents(body: String): List<StreamEvent> {
    val response = parseJsonObject(body) ?: return listOf(StreamEvent.Failed(MalformedStreamMessage))
    response["error"]?.takeUnless { it is JsonNull }?.let { error ->
        return listOf(StreamEvent.Failed(errorMessageOf(error) ?: UnknownErrorMessage))
    }
    if (stringOf(response["status"]) == "failed") return listOf(StreamEvent.Failed(UnknownErrorMessage))
    val output = response["output"] as? JsonArray ?: return listOf(StreamEvent.Failed(MalformedStreamMessage))
    return output.flatMap { outputItemEvents(it) } + StreamEvent.Done
}

/** The events of one output item of a whole response. A message gives its text. Other items give what a stream gives for them. */
private fun outputItemEvents(element: JsonElement): List<StreamEvent> {
    val item = element as? JsonObject ?: return emptyList()
    if (stringOf(item["type"]) == "reasoning") {
        // A reasoning item gives its text, which a stream sends as deltas, and then its end. Its server item is kept too.
        val text = (item["content"] as? JsonArray).orEmpty().mapNotNull { part ->
            val content = part as? JsonObject ?: return@mapNotNull null
            if (stringOf(content["type"]) == "reasoning_text") stringOf(content["text"]) else null
        }.joinToString("")
        return listOfNotNull(
            text.takeIf { it.isNotEmpty() }?.let { StreamEvent.ReasoningText(it) },
            StreamEvent.ReasoningEnd,
            serverItemOf(item),
        )
    }
    if (stringOf(item["type"]) != "message") {
        webSearchOf(item)?.let { return listOf(it) }
        // A date and time item gives both its status and its item, since a whole response has no separate start.
        return listOfNotNull<StreamEvent>(
            functionCallOf(item) ?: shellCallOf(item) ?: imageOf(item) ?: webFetchOf(item) ?: dateTimeStartedOf(item),
            serverItemOf(item),
        )
    }
    return (item["content"] as? JsonArray).orEmpty().flatMap { part ->
        val content = part as? JsonObject
        if (content == null || stringOf(content["type"]) != "output_text") return@flatMap emptyList()
        val text = stringOf(content["text"]).orEmpty()
        listOfNotNull(text.takeIf { it.isNotEmpty() }?.let { StreamEvent.Text(it) })
    }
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
