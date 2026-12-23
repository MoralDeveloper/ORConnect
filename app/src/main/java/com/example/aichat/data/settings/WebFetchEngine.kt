package com.example.aichat.data.settings

/**
 * The engine OpenRouter's web fetch server tool runs its fetches with. [apiValue] is the `engine` sent in the request.
 * The names are stored in preferences, so renaming a constant resets the saved choice to the default.
 */
enum class WebFetchEngine(val apiValue: String) {
    Auto("auto"),
    Native("native"),
    Exa("exa"),
    Firecrawl("firecrawl"),
    Parallel("parallel"),
    OpenRouter("openrouter"),
}

/** The engine used when none is saved. It matches the engine web search uses by default. */
val DefaultWebFetchEngine = WebFetchEngine.Exa

/** Most fetches one request makes when none is saved. The tool returns an error for each fetch after this many. */
const val DefaultWebFetchMaxUses = 10

/**
 * Longest content, in approximate tokens, one fetch returns when none is saved. Longer content is truncated.
 */
const val DefaultWebFetchMaxContentTokens = 100000
