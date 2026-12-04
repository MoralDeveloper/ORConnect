package com.example.aichat.ui.reply

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The info string of a fence that starts a web search block. */
internal const val WebSearchInfo = "web-search"

/**
 * The status of one web search, written by the app as a fenced block whose info string is `web-search`, as JSON such as
 * `{"query": "latest Android news", "results": 5}`. [query] is the text the search was for, and [results] is the number
 * of distinct sources the model cited.
 */
@Serializable
internal data class WebSearchStatus(val query: String, val results: Int)

/** Reads the JSON of a web search block, or returns null when it is not a valid status, so the block is shown as code. */
internal fun parseWebSearchStatus(json: String): WebSearchStatus? {
    val status = runCatching { Json.decodeFromString<WebSearchStatus>(json) }.getOrNull() ?: return null
    return status.takeIf { it.query.isNotBlank() && it.results > 0 }
}

internal fun WebSearchStatus.toJson(): String = Json.encodeToString(this)
