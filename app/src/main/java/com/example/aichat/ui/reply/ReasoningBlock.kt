package com.example.aichat.ui.reply

import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The info string of a fence that holds the model's reasoning, which the reply shows in a reasoning card. */
internal const val ReasoningInfo = "reasoning"

/**
 * The opening of a reasoning block: a fence set apart by blank lines, and the start of the JSON string that holds the
 * reasoning. Its JSON is one line, `{"text": "..."}`, so no line of it can close the fence.
 */
internal const val ReasoningBlockOpen = "\n\n```$ReasoningInfo\n{\"text\":\""

/** The end of a reasoning block: the end of its JSON string and object, and the closing fence. */
internal const val ReasoningBlockClose = "\"}\n```\n\n"

/**
 * The text of [fragment] as it is written inside a JSON string, without the surrounding quotes. Each fragment is escaped
 * on its own, so the fragments of a streamed reasoning block can follow one another in the reply.
 */
internal fun jsonStringContent(fragment: String): String {
    val quoted = Json.encodeToString(String.serializer(), fragment)
    return quoted.substring(1, quoted.length - 1)
}

/**
 * The reasoning in the JSON of a reasoning block, or null when the JSON is not a text. A block that is still streaming
 * has no closing quote and brace yet, so they are added when the JSON does not parse as it stands.
 */
internal fun parseReasoningText(json: String): String? {
    val parsed = runCatching { Json.parseToJsonElement(json) }.getOrNull()
        ?: runCatching { Json.parseToJsonElement("$json\"}") }.getOrNull()
    val text = (parsed as? JsonObject)?.get("text") as? JsonPrimitive ?: return null
    return text.takeIf { it.isString }?.content
}
