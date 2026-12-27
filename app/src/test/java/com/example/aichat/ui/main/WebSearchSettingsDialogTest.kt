package com.example.aichat.ui.main

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.example.aichat.R
import com.example.aichat.data.settings.MaxWebSearchResults
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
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
        WebSearchEngine.entries.filter { it != WebSearchEngine.Exa }.forEach { engine ->
            composeTestRule.onNodeWithText(engineLabel(engine)).assertIsDisplayed()
        }
        composeTestRule.onAllNodesWithText(engineLabel(WebSearchEngine.Exa)).assertCountEquals(2)
    }

    @Test
    fun theNativeEngineIsNotOfferedWhenTheModelDoesNotRunSearchNatively() {
        setDialog(engine = WebSearchEngine.Exa, nativeSearchAvailable = false)

        composeTestRule.onNodeWithText(engineLabel(WebSearchEngine.Exa)).performClick()

        composeTestRule.onAllNodesWithText(engineLabel(WebSearchEngine.Native)).assertCountEquals(0)
        WebSearchEngine.entries.filter { it != WebSearchEngine.Native && it != WebSearchEngine.Exa }.forEach { engine ->
            composeTestRule.onNodeWithText(engineLabel(engine)).assertIsDisplayed()
        }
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
    fun theMaxResultsFieldShowsTheSavedCount() {
        setDialog(maxResults = 7)

        assertMaxResultsText("7")
    }

    @Test
    fun lettersAndSymbolsAreRefusedInTheMaxResultsField() {
        val counts = mutableListOf<Int>()
        setDialog(maxResults = 5, onMaxResultsChange = { counts += it })

        composeTestRule.onNode(hasSetTextAction()).performTextReplacement("1a")
        composeTestRule.waitForIdle()

        assertMaxResultsText("5")
        assertEquals(emptyList<Int>(), counts)
    }

    @Test
    fun aCountWithMoreThanTwoDigitsIsRefused() {
        setDialog(maxResults = 5)

        composeTestRule.onNode(hasSetTextAction()).performTextReplacement("123")
        composeTestRule.waitForIdle()

        assertMaxResultsText("5")
    }

    @Test
    fun aCountInRangeIsPassedOnAsItIsTyped() {
        val counts = mutableListOf<Int>()
        setDialog(maxResults = 5, onMaxResultsChange = { counts += it })

        composeTestRule.onNode(hasSetTextAction()).performTextReplacement("12")
        composeTestRule.waitForIdle()

        assertEquals(listOf(12), counts)
    }

    @Test
    fun aCountOutsideTheRangeShowsAnErrorAndIsNotPassedOn() {
        val counts = mutableListOf<Int>()
        setDialog(maxResults = 5, onMaxResultsChange = { counts += it })

        composeTestRule.onNode(hasSetTextAction()).performTextReplacement("0")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.web_search_max_results_range, MaxWebSearchResults))
            .assertIsDisplayed()
        assertEquals(emptyList<Int>(), counts)
    }

    private fun assertMaxResultsText(expected: String) {
        val text = composeTestRule.onNode(hasSetTextAction()).fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text
        assertEquals(expected, text)
    }

    private fun engineLabel(engine: WebSearchEngine): String = context.getString(engine.labelRes())

    private fun setDialog(
        engine: WebSearchEngine = WebSearchEngine.Exa,
        maxResults: Int = 5,
        nativeSearchAvailable: Boolean = true,
        onEngineSelect: (WebSearchEngine) -> Unit = {},
        onMaxResultsChange: (Int) -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                WebSearchSettingsDialog(
                    engine = engine,
                    maxResults = maxResults,
                    nativeSearchAvailable = nativeSearchAvailable,
                    onEngineSelect = onEngineSelect,
                    onMaxResultsChange = onMaxResultsChange,
                    onDismissRequest = {},
                )
            }
        }
        composeTestRule.waitForIdle()
    }
}
