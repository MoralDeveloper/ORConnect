package com.example.aichat.data.settings

/**
 * The engine OpenRouter's web search server tool runs its searches with. [apiValue] is the `engine` sent in the
 * request. The names are stored in preferences, so renaming a constant resets the saved choice to the default.
 */
enum class WebSearchEngine(val apiValue: String, val maxResults: Int = MaxWebSearchResults) {
    Auto("auto"),
    Native("native"),
    Exa("exa"),
    Firecrawl("firecrawl"),
    Parallel("parallel"),

    /** Perplexity returns at most 20 results per search. */
    Perplexity("perplexity", maxResults = 20),
}

enum class WebSearchMode(val apiValue: String) {
    Instant("instant"),
    Fast("fast"),
    Auto("auto"),
    DeepLite("deep-lite"),
    Deep("deep"),
    DeepReasoning("deep-reasoning"),
    Turbo("turbo"),
    Basic("basic"),
    Advanced("advanced"),
}

private val ExaWebSearchModes = listOf(
    WebSearchMode.Instant,
    WebSearchMode.Fast,
    WebSearchMode.Auto,
    WebSearchMode.DeepLite,
    WebSearchMode.Deep,
    WebSearchMode.DeepReasoning,
)

private val ParallelWebSearchModes = listOf(
    WebSearchMode.Turbo,
    WebSearchMode.Fast,
    WebSearchMode.Basic,
    WebSearchMode.Advanced,
)

val DefaultWebSearchMode = WebSearchMode.Auto

val WebSearchEngine.supportedModes: List<WebSearchMode>
    get() = when (this) {
        WebSearchEngine.Exa -> ExaWebSearchModes
        WebSearchEngine.Parallel -> ParallelWebSearchModes
        else -> emptyList()
    }

val WebSearchEngine.defaultMode: WebSearchMode?
    get() = when (this) {
        WebSearchEngine.Exa -> WebSearchMode.Auto
        WebSearchEngine.Parallel -> WebSearchMode.Basic
        else -> null
    }

fun WebSearchEngine.resolveMode(mode: WebSearchMode?): WebSearchMode? =
    mode?.takeIf { it in supportedModes } ?: defaultMode

enum class WebSearchContextSize(val apiValue: String) {
    Low("low"),
    Medium("medium"),
    High("high"),
}

val DefaultWebSearchContextSize = WebSearchContextSize.Medium

/** The engine used when none is saved. It matches the search the app ran before engines could be chosen. */
val DefaultWebSearchEngine = WebSearchEngine.Exa

/** Results per search when none is saved, the same as before max results could be chosen. */
const val DefaultWebSearchMaxResults = 5

/** Fewest results a search can ask for. */
const val MinWebSearchResults = 0

/** Most results a search can ask for on the engines that allow 25. Perplexity is limited by [WebSearchEngine.maxResults]. */
const val MaxWebSearchResults = 25

const val DefaultWebSearchMaxSearches = 5
const val MinWebSearchMaxSearches = 0

const val DefaultWebSearchTotalResultsLimit = 50
const val MinWebSearchTotalResultsLimit = 0
