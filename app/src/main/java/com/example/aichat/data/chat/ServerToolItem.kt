package com.example.aichat.data.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The info string of a fence that keeps a finished server tool item, as OpenRouter returned it. The reply does not show
 * the block. The item is sent back to the model on later requests, so the model keeps the record of the search or the
 * date and time lookup, as it does for shell runs.
 */
internal const val ServerItemInfo = "server-item"

/**
 * The types of the server tool items whose record is kept: a web search and a date and time lookup. A web search is kept
 * with its status (see `StreamEvent.Search`), a web fetch with its status (see `StreamEvent.Fetch`), and a shell run with
 * its block (see `ShellCall`). A search with no query is kept for replay only.
 */
internal val ServerItemTypes = setOf("openrouter:web_search", "openrouter:datetime")

/**
 * The id prefix of the reasoning items OpenRouter sends with a server tool call. Their encrypted content links the call
 * to its item and to the round it ran in, so the model can tell the call was its own. Without them the item is unlinked.
 */
private const val ServerToolReasoningPrefix = "rs_server_tool"

/** Whether [item] is a finished server tool item whose record is kept for replay, as the stream sends it. */
internal fun isKeptServerItem(item: JsonObject): Boolean {
    val type = (item["type"] as? JsonPrimitive)?.content ?: return false
    if (type in ServerItemTypes) return true
    val id = (item["id"] as? JsonPrimitive)?.content.orEmpty()
    return type == "reasoning" && id.startsWith(ServerToolReasoningPrefix)
}

/** The block that keeps [item]. The JSON is written on one line, so no line of it can close the fence. */
internal fun serverItemBlock(item: JsonObject): String = "\n\n```$ServerItemInfo\n$item\n```\n\n"

/** Reads the item of a server item block, or returns null when the block is malformed or is not an object. */
internal fun parseServerItem(json: String): JsonObject? =
    runCatching { Json.parseToJsonElement(json) }.getOrNull() as? JsonObject
