package com.example.aichat.data.settings

/**
 * The engine OpenRouter's web search server tool runs its searches with. [apiValue] is the `engine` sent in the
 * request. The names are stored in preferences, so renaming a constant resets the saved choice to the default.
 */
enum class WebSearchEngine(
    val apiValue: String,
    val maxResults: Int = MaxWebSearchResults,
    val supportsContextSize: Boolean = true,
) {
    Auto("auto"),
    Native("native", supportsContextSize = false),
    Exa("exa"),
    Firecrawl("firecrawl", supportsContextSize = false),
    Parallel("parallel"),

    /** Perplexity returns at most 20 results per search. */
    Perplexity("perplexity", maxResults = 20),
}

data class WebSearchMode(val apiValue: String) {
    companion object {
        val Instant = WebSearchMode("instant")
        val Fast = WebSearchMode("fast")
        val Auto = WebSearchMode("auto")
        val DeepLite = WebSearchMode("deep-lite")
        val Deep = WebSearchMode("deep")
        val DeepReasoning = WebSearchMode("deep-reasoning")
        val Turbo = WebSearchMode("turbo")
        val Basic = WebSearchMode("basic")
        val Advanced = WebSearchMode("advanced")

        private val LegacyValues = mapOf(
            "Instant" to Instant,
            "Fast" to Fast,
            "Auto" to Auto,
            "DeepLite" to DeepLite,
            "Deep" to Deep,
            "DeepReasoning" to DeepReasoning,
            "Turbo" to Turbo,
            "Basic" to Basic,
            "Advanced" to Advanced,
        )

        fun fromStorage(value: String?): WebSearchMode? {
            if (value.isNullOrBlank()) return null
            return LegacyValues[value] ?: WebSearchMode(value)
        }
    }
}

data class WebSearchModeCatalog(
    private val engines: Map<String, EngineModes>,
) {
    data class EngineModes(
        val modes: List<WebSearchMode>,
        val defaultMode: WebSearchMode?,
    )

    fun modesFor(engine: WebSearchEngine): List<WebSearchMode> =
        engines[engine.apiValue]?.modes.orEmpty()

    fun defaultModeFor(engine: WebSearchEngine): WebSearchMode? =
        engines[engine.apiValue]?.defaultMode

    fun resolveMode(engine: WebSearchEngine, saved: WebSearchMode?): WebSearchMode? {
        val modes = modesFor(engine)
        return modes.firstOrNull { it == saved }
            ?: modes.firstOrNull { it == defaultModeFor(engine) }
            ?: modes.firstOrNull()
    }

    companion object {
        val Fallback = WebSearchModeCatalog(
            mapOf(
                WebSearchEngine.Exa.apiValue to EngineModes(
                    modes = listOf(
                        WebSearchMode.Instant,
                        WebSearchMode.Fast,
                        WebSearchMode.Auto,
                        WebSearchMode.DeepLite,
                        WebSearchMode.Deep,
                        WebSearchMode.DeepReasoning,
                    ),
                    defaultMode = WebSearchMode.Auto,
                ),
                WebSearchEngine.Parallel.apiValue to EngineModes(
                    modes = listOf(
                        WebSearchMode.Turbo,
                        WebSearchMode.Fast,
                        WebSearchMode.Basic,
                        WebSearchMode.Advanced,
                    ),
                    defaultMode = WebSearchMode.Basic,
                ),
            ),
        )
    }
}

val DefaultWebSearchMode = WebSearchMode.Auto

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
