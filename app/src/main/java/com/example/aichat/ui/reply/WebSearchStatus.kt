package com.example.aichat.ui.reply

import com.example.aichat.data.settings.WebSearchEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** The info string of a fence that starts a web search block. */
internal const val WebSearchInfo = "web-search"

/**
 * The status of one web search, written by the app as a fenced block whose info string is `web-search`, as JSON such as
 * `{"query": "latest Android news", "results": 1, "sources": ["https://example.com/news"]}`. [query] is the text the
 * search was for, [results] is the number of sources the search returned, and [sources] holds their URLs in the order
 * they were returned. A block written before [sources] existed has none.
 */
@Serializable
internal data class WebSearchStatus(
    val query: String,
    val results: Int,
    val sources: List<String> = emptyList(),
    val engine: WebSearchEngine? = null,
)

/** Reads the JSON of a web search block, or returns null when it is not a valid status, so the block is shown as code. */
internal fun parseWebSearchStatus(json: String): WebSearchStatus? {
    val status = runCatching { Json.decodeFromString<WebSearchStatus>(json) }.getOrNull() ?: return null
    return status.takeIf { it.query.isNotBlank() && it.results > 0 }
}

internal fun WebSearchStatus.toJson(): String = Json.encodeToString(this)

private val ActionJson = Json { prettyPrint = true; prettyPrintIndent = "  " }

/**
 * The search as JSON in the shape OpenRouter uses for a search action: an `action` with its type, its query and its
 * sources, each source given by its URL. It is pretty-printed, because the card shows it as code.
 */
internal fun WebSearchStatus.actionJson(): String {
    val root = buildJsonObject {
        putJsonObject("action") {
            put("type", "search")
            put("query", query)
            putJsonArray("sources") {
                sources.forEach { url ->
                    addJsonObject {
                        put("type", "url")
                        put("url", url)
                    }
                }
            }
        }
    }
    return ActionJson.encodeToString(JsonElement.serializer(), root)
}
