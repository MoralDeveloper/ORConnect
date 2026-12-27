package com.example.aichat.ui.reply

import com.example.aichat.data.settings.WebFetchEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The info string of a fence that starts a web fetch block. */
internal const val WebFetchInfo = "web-fetch"

/**
 * The status of one web fetch, written by the app as a fenced block whose info string is `web-fetch`, as JSON such as
 * `{"url": "https://example.com/article"}`. [url] is the page the model asked to read.
 */
@Serializable
internal data class WebFetchStatus(val url: String, val engine: WebFetchEngine? = null)

/** Reads the JSON of a web fetch block, or returns null when it has no URL, so the block is shown as code. */
internal fun parseWebFetchStatus(json: String): WebFetchStatus? {
    val status = runCatching { Json.decodeFromString<WebFetchStatus>(json) }.getOrNull() ?: return null
    return status.takeIf { it.url.isNotBlank() }
}

internal fun WebFetchStatus.toJson(): String = Json.encodeToString(this)
