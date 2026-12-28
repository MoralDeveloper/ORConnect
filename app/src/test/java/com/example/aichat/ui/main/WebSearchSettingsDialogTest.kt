package com.example.aichat.ui.main

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.example.aichat.R
import com.example.aichat.data.settings.DefaultWebSearchMode
import com.example.aichat.data.settings.MaxWebSearchResults
import com.example.aichat.data.settings.MinWebSearchMaxSearches
import com.example.aichat.data.settings.MinWebSearchResults
import com.example.aichat.data.settings.MinWebSearchTotalResultsLimit
import com.example.aichat.data.settings.WebSearchContextSize
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.data.settings.WebSearchMode
import com.example.aichat.data.settings.WebSearchModeCatalog
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class WebSearchSettingsDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theEngineButtonOpensAVerticalMenuOfEveryEngineWhenTheModelRunsSearchNatively() {
        setDialog(engine = WebSearchEngine.Exa, nativeSearchAvailable = true)

        composeTestRule.onNodeWithText(engineLabel(WebSearchEngine.Exa)).performClick()

        // Exa is also on the button, so it is counted with the menu item rather than found once.
        WebSearchEngine.entries.filter { it != WebSearchEngine.Exa && it != WebSearchEngine.Auto }.forEach { engine ->
            composeTestRule.onNodeWithText(engineLabel(engine)).assertIsDisplayed()
        }
        composeTestRule.onAllNodesWithText(engineLabel(WebSearchEngine.Exa)).assertCountEquals(2)
        composeTestRule.onAllNodesWithText(engineLabel(WebSearchEngine.Auto)).assertCountEquals(2)
    }

    @Test
    fun theNativeEngineIsNotOfferedWhenTheModelDoesNotRunSearchNatively() {
        setDialog(engine = WebSearchEngine.Exa, nativeSearchAvailable = false)

        composeTestRule.onNodeWithText(engineLabel(WebSearchEngine.Exa)).performClick()

        composeTestRule.onAllNodesWithText(engineLabel(WebSearchEngine.Native)).assertCountEquals(0)
        WebSearchEngine.entries.filter {
            it != WebSearchEngine.Native && it != WebSearchEngine.Exa && it != WebSearchEngine.Auto
        }.forEach { engine ->
            composeTestRule.onNodeWithText(engineLabel(engine)).assertIsDisplayed()
        }
        composeTestRule.onAllNodesWithText(engineLabel(WebSearchEngine.Auto)).assertCountEquals(2)
    }

    @Test
    fun pickingAnEngineSavesItAndClosesTheMenu() {
        val picks = mutableListOf<WebSearchEngine>()
        setDialog(engine = WebSearchEngine.Exa, onEngineSelect = { picks += it })
        composeTestRule.onNodeWithText(engineLabel(WebSearchEngine.Exa)).performClick()

        composeTestRule.onNodeWithText(engineLabel(WebSearchEngine.Parallel)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(WebSearchEngine.Parallel), picks)
        composeTestRule.onAllNodesWithText(engineLabel(WebSearchEngine.Perplexity)).assertCountEquals(0)
    }

    @Test
    fun theExaModeButtonOpensAMenuWithEveryExaMode() {
        setDialog(engine = WebSearchEngine.Exa, mode = WebSearchMode.Auto)

        composeTestRule.onNodeWithText(modeLabel(WebSearchMode.Auto)).performClick()

        val exaModes = listOf(
            WebSearchMode.Instant,
            WebSearchMode.Fast,
            WebSearchMode.Auto,
            WebSearchMode.DeepLite,
            WebSearchMode.Deep,
            WebSearchMode.DeepReasoning,
        )
        exaModes.filter { it != WebSearchMode.Auto }.forEach { mode ->
            composeTestRule.onNodeWithText(modeLabel(mode)).assertIsDisplayed()
        }
        composeTestRule.onAllNodesWithText(modeLabel(WebSearchMode.Auto)).assertCountEquals(2)
        listOf(WebSearchMode.Turbo, WebSearchMode.Basic, WebSearchMode.Advanced).forEach { mode ->
            composeTestRule.onAllNodesWithText(modeLabel(mode)).assertCountEquals(0)
        }
    }

    @Test
    fun theParallelModeButtonOpensOnlyParallelModes() {
        setDialog(engine = WebSearchEngine.Parallel, mode = WebSearchMode.Basic)

        composeTestRule.onNodeWithText(modeLabel(WebSearchMode.Basic)).performClick()

        val parallelModes = listOf(
            WebSearchMode.Turbo,
            WebSearchMode.Fast,
            WebSearchMode.Basic,
            WebSearchMode.Advanced,
        )
        parallelModes.filter { it != WebSearchMode.Basic }.forEach { mode ->
            composeTestRule.onNodeWithText(modeLabel(mode)).assertIsDisplayed()
        }
        composeTestRule.onAllNodesWithText(modeLabel(WebSearchMode.Basic)).assertCountEquals(2)
        listOf(
            WebSearchMode.Instant,
            WebSearchMode.Auto,
            WebSearchMode.DeepLite,
            WebSearchMode.Deep,
            WebSearchMode.DeepReasoning,
        ).forEach { mode ->
            composeTestRule.onAllNodesWithText(modeLabel(mode)).assertCountEquals(0)
        }
    }

    @Test
    fun pickingAModeSavesItAndClosesTheMenu() {
        val picks = mutableListOf<WebSearchMode>()
        setDialog(
            engine = WebSearchEngine.Exa,
            mode = WebSearchMode.Auto,
            onModeSelect = { picks += it },
        )
        composeTestRule.onNodeWithText(modeLabel(WebSearchMode.Auto)).performClick()

        composeTestRule.onNodeWithText(modeLabel(WebSearchMode.DeepReasoning)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(WebSearchMode.DeepReasoning), picks)
        composeTestRule.onAllNodesWithText(modeLabel(WebSearchMode.Instant)).assertCountEquals(0)
    }

    @Test
    fun aCustomRuntimeModeIsDisplayedAndReturnedUnchangedWhenPicked() {
        val runtimeMode = WebSearchMode("ultra-deep")
        val catalog = WebSearchModeCatalog(
            mapOf(
                WebSearchEngine.Exa.apiValue to WebSearchModeCatalog.EngineModes(
                    modes = listOf(WebSearchMode.Auto, runtimeMode),
                    defaultMode = WebSearchMode.Auto,
                ),
            ),
        )
        val picks = mutableListOf<WebSearchMode>()
        setDialog(
            engine = WebSearchEngine.Exa,
            mode = WebSearchMode.Auto,
            catalog = catalog,
            onModeSelect = { picks += it },
        )
        composeTestRule.onNodeWithText(modeLabel(WebSearchMode.Auto)).performClick()

        composeTestRule.onNodeWithText(modeLabel(runtimeMode)).assertIsDisplayed()
        composeTestRule.onNodeWithText(modeLabel(runtimeMode)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(runtimeMode), picks)
    }

    @Test
    fun theModeMenuIsHiddenForAnEngineWithoutModes() {
        setDialog(engine = WebSearchEngine.Firecrawl, mode = WebSearchMode.Auto)

        composeTestRule.onAllNodesWithText(context.getString(R.string.web_search_mode)).assertCountEquals(0)
    }

    @Test
    fun theContextSizeMenuIsHiddenForNative() {
        setDialog(engine = WebSearchEngine.Native)

        composeTestRule.onAllNodesWithText(context.getString(R.string.web_search_context_size)).assertCountEquals(0)
    }

    @Test
    fun theContextSizeMenuIsHiddenForFirecrawl() {
        setDialog(engine = WebSearchEngine.Firecrawl)

        composeTestRule.onAllNodesWithText(context.getString(R.string.web_search_context_size)).assertCountEquals(0)
    }

    @Test
    fun theContextSizeButtonOpensAMenuWithLowMediumAndHigh() {
        setDialog(contextSize = WebSearchContextSize.Medium)

        composeTestRule.onNodeWithText(contextSizeLabel(WebSearchContextSize.Medium)).performClick()

        composeTestRule.onNodeWithText(contextSizeLabel(WebSearchContextSize.Low)).assertIsDisplayed()
        composeTestRule.onNodeWithText(contextSizeLabel(WebSearchContextSize.High)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(contextSizeLabel(WebSearchContextSize.Medium)).assertCountEquals(2)
    }

    @Test
    fun pickingAContextSizeSavesItAndClosesTheMenu() {
        val picks = mutableListOf<WebSearchContextSize>()
        setDialog(
            contextSize = WebSearchContextSize.Medium,
            onContextSizeChange = { picks += it },
        )
        composeTestRule.onNodeWithText(contextSizeLabel(WebSearchContextSize.Medium)).performClick()

        composeTestRule.onNodeWithText(contextSizeLabel(WebSearchContextSize.High)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(WebSearchContextSize.High), picks)
        composeTestRule.onAllNodesWithText(contextSizeLabel(WebSearchContextSize.Low)).assertCountEquals(0)
    }

    @Test
    fun searchModeAndContextSizeAreBetweenTheEngineAndResultFields() {
        setDialog()

        val engineBottom = composeTestRule.onNodeWithText(engineLabel(WebSearchEngine.Exa))
            .fetchSemanticsNode().boundsInRoot.bottom
        val modeButton = composeTestRule.onNodeWithText(modeLabel(WebSearchMode.Auto))
        val modeTop = modeButton.fetchSemanticsNode().boundsInRoot.top
        val modeBottom = modeButton.fetchSemanticsNode().boundsInRoot.bottom
        val contextSizeButton = composeTestRule.onNodeWithText(contextSizeLabel(WebSearchContextSize.Medium))
        val contextSizeTop = contextSizeButton.fetchSemanticsNode().boundsInRoot.top
        val contextSizeBottom = contextSizeButton.fetchSemanticsNode().boundsInRoot.bottom
        val resultsTop = resultsPerSearchField().fetchSemanticsNode().boundsInRoot.top
        assertTrue(modeTop > engineBottom)
        assertTrue(contextSizeTop > modeBottom)
        assertTrue(contextSizeBottom < resultsTop)
    }

    @Test
    fun theResultFieldsShowTheirDefaults() {
        setDialog()

        assertFieldText(maxSearchesField(), "5")
        assertFieldText(resultsPerSearchField(), "5")
        assertFieldText(totalResultsLimitField(), "50")
    }

    @Test
    fun theResultFieldsShowTheirSavedCounts() {
        setDialog(maxSearches = 3, maxResults = 7, totalResultsLimit = 80)

        assertFieldText(maxSearchesField(), "3")
        assertFieldText(resultsPerSearchField(), "7")
        assertFieldText(totalResultsLimitField(), "80")
    }

    @Test
    fun maxSearchesIsTheBottomTextField() {
        setDialog()

        val maxSearchesTop = maxSearchesField().fetchSemanticsNode().boundsInRoot.top
        assertTrue(maxSearchesTop > resultsPerSearchField().fetchSemanticsNode().boundsInRoot.top)
        assertTrue(maxSearchesTop > totalResultsLimitField().fetchSemanticsNode().boundsInRoot.top)
    }

    @Test
    fun theMaxSearchesFieldAcceptsLargeCountsAndZero() {
        val counts = mutableListOf<Int>()
        setDialog(maxSearches = 5, onMaxSearchesChange = { counts += it })

        maxSearchesField().performTextReplacement(Int.MAX_VALUE.toString())
        composeTestRule.waitForIdle()
        maxSearchesField().performTextReplacement("0")
        composeTestRule.waitForIdle()

        assertEquals(listOf(Int.MAX_VALUE, 0), counts)
    }

    @Test
    fun anEmptyMaxSearchesFieldShowsAnErrorAndIsNotPassedOn() {
        val counts = mutableListOf<Int>()
        setDialog(maxSearches = 5, onMaxSearchesChange = { counts += it })

        maxSearchesField().performTextReplacement("")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(
            context.getString(
                R.string.web_search_max_searches_range,
                MinWebSearchMaxSearches,
                Int.MAX_VALUE,
            ),
        ).assertIsDisplayed()
        assertEquals(emptyList<Int>(), counts)
    }

    @Test
    fun aMaxSearchesCountAboveIntMaxShowsAnErrorAndIsNotPassedOn() {
        val counts = mutableListOf<Int>()
        setDialog(maxSearches = 5, onMaxSearchesChange = { counts += it })

        maxSearchesField().performTextReplacement((Int.MAX_VALUE.toLong() + 1).toString())
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(
            context.getString(
                R.string.web_search_max_searches_range,
                MinWebSearchMaxSearches,
                Int.MAX_VALUE,
            ),
        ).assertIsDisplayed()
        assertEquals(emptyList<Int>(), counts)
    }

    @Test
    fun lettersAndSymbolsAreRefusedInTheResultsPerSearchField() {
        val counts = mutableListOf<Int>()
        setDialog(maxResults = 5, onMaxResultsChange = { counts += it })

        resultsPerSearchField().performTextReplacement("1a")
        composeTestRule.waitForIdle()

        assertFieldText(resultsPerSearchField(), "5")
        assertEquals(emptyList<Int>(), counts)
    }

    @Test
    fun aResultsPerSearchCountWithMoreThanTwoDigitsIsRefused() {
        setDialog(maxResults = 5)

        resultsPerSearchField().performTextReplacement("123")
        composeTestRule.waitForIdle()

        assertFieldText(resultsPerSearchField(), "5")
    }

    @Test
    fun aResultsPerSearchCountInRangeIsPassedOnAsItIsTyped() {
        val counts = mutableListOf<Int>()
        setDialog(maxResults = 5, onMaxResultsChange = { counts += it })

        resultsPerSearchField().performTextReplacement(MaxWebSearchResults.toString())
        composeTestRule.waitForIdle()

        assertEquals(listOf(MaxWebSearchResults), counts)
    }

    @Test
    fun zeroResultsPerSearchIsPassedOn() {
        val counts = mutableListOf<Int>()
        setDialog(maxResults = 5, onMaxResultsChange = { counts += it })

        resultsPerSearchField().performTextReplacement("0")
        composeTestRule.waitForIdle()

        assertEquals(listOf(0), counts)
    }

    @Test
    fun aResultsPerSearchCountOutsideTheRangeShowsAnErrorAndIsNotPassedOn() {
        val counts = mutableListOf<Int>()
        setDialog(maxResults = 5, onMaxResultsChange = { counts += it })

        resultsPerSearchField().performTextReplacement((MaxWebSearchResults + 1).toString())
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(
            context.getString(
                R.string.web_search_results_per_search_range,
                MinWebSearchResults,
                MaxWebSearchResults,
            ),
        ).assertIsDisplayed()
        assertEquals(emptyList<Int>(), counts)
    }

    @Test
    fun theTotalResultsLimitAcceptsLargeCountsAndZero() {
        val counts = mutableListOf<Int>()
        setDialog(totalResultsLimit = 50, onTotalResultsLimitChange = { counts += it })

        totalResultsLimitField().performTextReplacement(Int.MAX_VALUE.toString())
        composeTestRule.waitForIdle()
        totalResultsLimitField().performTextReplacement("0")
        composeTestRule.waitForIdle()

        assertEquals(listOf(Int.MAX_VALUE, 0), counts)
    }

    @Test
    fun anEmptyTotalResultsLimitShowsAnErrorAndIsNotPassedOn() {
        val counts = mutableListOf<Int>()
        setDialog(totalResultsLimit = 50, onTotalResultsLimitChange = { counts += it })

        totalResultsLimitField().performTextReplacement("")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(
            context.getString(
                R.string.web_search_total_results_limit_range,
                MinWebSearchTotalResultsLimit,
                Int.MAX_VALUE,
            ),
        ).assertIsDisplayed()
        assertEquals(emptyList<Int>(), counts)
    }

    @Test
    fun aTotalResultsLimitAboveIntMaxShowsAnErrorAndIsNotPassedOn() {
        val counts = mutableListOf<Int>()
        setDialog(totalResultsLimit = 50, onTotalResultsLimitChange = { counts += it })

        totalResultsLimitField().performTextReplacement((Int.MAX_VALUE.toLong() + 1).toString())
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(
            context.getString(
                R.string.web_search_total_results_limit_range,
                MinWebSearchTotalResultsLimit,
                Int.MAX_VALUE,
            ),
        ).assertIsDisplayed()
        assertEquals(emptyList<Int>(), counts)
    }

    private fun resultsPerSearchField() = composeTestRule.onAllNodes(hasSetTextAction())[0]

    private fun totalResultsLimitField() = composeTestRule.onAllNodes(hasSetTextAction())[1]

    private fun maxSearchesField() = composeTestRule.onAllNodes(hasSetTextAction())[2]

    private fun assertFieldText(field: SemanticsNodeInteraction, expected: String) {
        val text = field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals(expected, text)
    }

    private fun engineLabel(engine: WebSearchEngine): String = context.getString(engine.labelRes())

    private fun modeLabel(mode: WebSearchMode): String {
        val labelRes = mode.labelRes()
        return if (labelRes != null) context.getString(labelRes) else mode.apiValue
    }

    private fun contextSizeLabel(contextSize: WebSearchContextSize): String = context.getString(contextSize.labelRes())

    private fun setDialog(
        engine: WebSearchEngine = WebSearchEngine.Exa,
        mode: WebSearchMode = DefaultWebSearchMode,
        catalog: WebSearchModeCatalog = WebSearchModeCatalog.Fallback,
        contextSize: WebSearchContextSize = WebSearchContextSize.Medium,
        maxSearches: Int = 5,
        maxResults: Int = 5,
        totalResultsLimit: Int = 50,
        nativeSearchAvailable: Boolean = true,
        onEngineSelect: (WebSearchEngine) -> Unit = {},
        onModeSelect: (WebSearchMode) -> Unit = {},
        onContextSizeChange: (WebSearchContextSize) -> Unit = {},
        onMaxSearchesChange: (Int) -> Unit = {},
        onMaxResultsChange: (Int) -> Unit = {},
        onTotalResultsLimitChange: (Int) -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                WebSearchSettingsDialog(
                    engine = engine,
                    mode = catalog.resolveMode(engine, mode),
                    modeOptions = catalog.modesFor(engine),
                    contextSize = contextSize,
                    maxSearches = maxSearches,
                    maxResults = maxResults,
                    totalResultsLimit = totalResultsLimit,
                    nativeSearchAvailable = nativeSearchAvailable,
                    onEngineSelect = onEngineSelect,
                    onModeSelect = onModeSelect,
                    onContextSizeChange = onContextSizeChange,
                    onMaxSearchesChange = onMaxSearchesChange,
                    onMaxResultsChange = onMaxResultsChange,
                    onTotalResultsLimitChange = onTotalResultsLimitChange,
                    onDismissRequest = {},
                )
            }
        }
        composeTestRule.waitForIdle()
    }
}
