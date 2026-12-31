package com.example.aichat.data

/**
 * The headers that identify this app to OpenRouter, so its requests can be told apart on the OpenRouter dashboard.
 * They are sent with every request made to OpenRouter.
 */
object OpenRouterAttribution {
    /** The app's name, shown as the title of the app on OpenRouter. */
    const val Title = "ORConnect"

    /** The app's website, used as the referer of its requests on OpenRouter. */
    const val Referer = "https://example.com/aichat"

    /** The header fields that identify the app, keyed by header name. */
    val headers: Map<String, String> = mapOf(
        "HTTP-Referer" to Referer,
        "X-OpenRouter-Title" to Title,
    )
}
