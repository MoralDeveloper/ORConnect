package com.example.aichat.data.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * The info string of a fence that keeps a finished server tool item, as OpenRouter returned it. The reply does not show
 * the block. The item is sent back to the model on later requests, so the model keeps the record of the search or the
 * date and time lookup, as it does for shell runs.
 */
internal const val ServerItemInfo = "server-item"

/**
 * The types of the server tool items whose record is kept: a web search and a date and time lookup. A web fetch is kept
 * with its status (see `StreamEvent.Fetch`), and a shell run with its block (see `ShellCall`).
 */
internal val ServerItemTypes = setOf("openrouter:web_search", "openrouter:datetime")

/** The block that keeps [item]. The JSON is written on one line, so no line of it can close the fence. */
internal fun serverItemBlock(item: JsonObject): String = "\n\n```$ServerItemInfo\n$item\n```\n\n"

/** Reads the item of a server item block, or returns null when the block is malformed or is not an object. */
internal fun parseServerItem(json: String): JsonObject? =
    runCatching { Json.parseToJsonElement(json) }.getOrNull() as? JsonObject
