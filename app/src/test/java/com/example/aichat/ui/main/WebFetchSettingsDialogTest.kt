package com.example.aichat.ui.main

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.example.aichat.R
import com.example.aichat.data.settings.DefaultWebFetchMaxContentTokens
import com.example.aichat.data.settings.DefaultWebFetchMaxUses
import com.example.aichat.data.settings.WebFetchEngine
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
class WebFetchSettingsDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theEngineButtonOpensAVerticalMenuOfEveryEngineWhenTheModelRunsFetchNatively() {
        setDialog(engine = WebFetchEngine.Exa, nativeFetchAvailable = true)

        composeTestRule.onNodeWithText(engineLabel(WebFetchEngine.Exa)).performClick()

        // Exa is also on the button, so it is counted with the menu item rather than found once.
        WebFetchEngine.entries.filter { it != WebFetchEngine.Exa }.forEach { engine ->
            composeTestRule.onNodeWithText(engineLabel(engine)).assertIsDisplayed()
        }
        composeTestRule.onAllNodesWithText(engineLabel(WebFetchEngine.Exa)).assertCountEquals(2)
    }

    @Test
    fun theNativeEngineIsNotOfferedWhenTheModelDoesNotRunFetchNatively() {
        setDialog(engine = WebFetchEngine.Exa, nativeFetchAvailable = false)

        composeTestRule.onNodeWithText(engineLabel(WebFetchEngine.Exa)).performClick()

        composeTestRule.onAllNodesWithText(engineLabel(WebFetchEngine.Native)).assertCountEquals(0)
        WebFetchEngine.entries.filter { it != WebFetchEngine.Native && it != WebFetchEngine.Exa }.forEach { engine ->
            composeTestRule.onNodeWithText(engineLabel(engine)).assertIsDisplayed()
        }
    }

    @Test
    fun pickingAnEngineSavesItAndClosesTheMenu() {
        val picks = mutableListOf<WebFetchEngine>()
        setDialog(engine = WebFetchEngine.Exa, onEngineSelect = { picks += it })
        composeTestRule.onNodeWithText(engineLabel(WebFetchEngine.Exa)).performClick()

        composeTestRule.onNodeWithText(engineLabel(WebFetchEngine.OpenRouter)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(WebFetchEngine.OpenRouter), picks)
        composeTestRule.onAllNodesWithText(engineLabel(WebFetchEngine.Parallel)).assertCountEquals(0)
    }

    @Test
    fun anUnchangedCountFieldShowsItsDefaultAsThePlaceholder() {
        setDialog()

        composeTestRule.onNodeWithContentDescription("${maxFetchesLabel()}, ${DefaultWebFetchMaxUses}").assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription("${maxContentTokensLabel()}, ${DefaultWebFetchMaxContentTokens}")
            .assertIsDisplayed()
    }

    @Test
    fun eachCountFieldIsNamedByItsLabelAndTheCountItHolds() {
        setDialog(maxUses = 3, maxContentTokens = 20000)

        composeTestRule.onNodeWithContentDescription("${maxFetchesLabel()}, 3").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("${maxContentTokensLabel()}, 20000").assertIsDisplayed()
    }

    @Test
    fun eachCountFieldHasAnInsideLabel() {
        setDialog()

        maxFetchesField()
            .assert(hasText(maxFetchesLabel()))
            .assertIsDisplayed()
        maxContentTokensField()
            .assert(hasText(maxContentTokensLabel()))
            .assertIsDisplayed()
    }

    @Test
    fun aCountBelowOneIsAnnouncedAsAnError() {
        setDialog(maxUses = 3)

        maxFetchesField().performTextReplacement("0")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription("${maxFetchesLabel()}, 0").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Error, context.getString(R.string.web_fetch_count_minimum)),
        )
    }

    @Test
    fun aValidCountIsNotAnnouncedAsAnError() {
        setDialog(maxUses = 3)

        composeTestRule.onNodeWithContentDescription("${maxFetchesLabel()}, 3").assert(
            SemanticsMatcher.keyNotDefined(SemanticsProperties.Error),
        )
    }

    @Test
    fun aSavedCountIsShownInItsField() {
        setDialog(maxUses = 3, maxContentTokens = 20000)

        assertFieldText(maxFetchesField(), "3")
        assertFieldText(maxContentTokensField(), "20000")
    }

    @Test
    fun aCountTypedInTheFieldIsPassedOnAsItIsTyped() {
        val counts = mutableListOf<Int>()
        setDialog(maxUses = 3, onMaxUsesChange = { counts += it })

        maxFetchesField().performTextReplacement("12")
        composeTestRule.waitForIdle()

        assertEquals(listOf(12), counts)
    }

    @Test
    fun anEmptyCountFieldPassesOnTheDefault() {
        val counts = mutableListOf<Int>()
        setDialog(maxContentTokens = 20000, onMaxContentTokensChange = { counts += it })

        maxContentTokensField().performTextReplacement("")
        composeTestRule.waitForIdle()

        assertEquals(listOf(DefaultWebFetchMaxContentTokens), counts)
    }

    @Test
    fun lettersAndSymbolsAreRefusedInACountField() {
        val counts = mutableListOf<Int>()
        setDialog(maxUses = 3, onMaxUsesChange = { counts += it })

        maxFetchesField().performTextReplacement("1a")
        composeTestRule.waitForIdle()

        assertFieldText(maxFetchesField(), "3")
        assertEquals(emptyList<Int>(), counts)
    }

    @Test
    fun aCountBelowOneShowsAnErrorAndIsNotPassedOn() {
        val counts = mutableListOf<Int>()
        setDialog(maxUses = 3, onMaxUsesChange = { counts += it })

        maxFetchesField().performTextReplacement("0")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.web_fetch_count_minimum)).assertIsDisplayed()
        assertEquals(emptyList<Int>(), counts)
    }

    private fun maxFetchesField() = composeTestRule.onAllNodes(hasSetTextAction())[0]

    private fun maxContentTokensField() = composeTestRule.onAllNodes(hasSetTextAction())[1]

    private fun assertFieldText(field: SemanticsNodeInteraction, expected: String) {
        val text = field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals(expected, text)
    }

    private fun engineLabel(engine: WebFetchEngine): String = context.getString(engine.labelRes())

    private fun maxFetchesLabel(): String = context.getString(R.string.web_fetch_max_uses)

    private fun maxContentTokensLabel(): String = context.getString(R.string.web_fetch_max_content_tokens)

    private fun setDialog(
        engine: WebFetchEngine = WebFetchEngine.Exa,
        nativeFetchAvailable: Boolean = true,
        maxUses: Int = DefaultWebFetchMaxUses,
        maxContentTokens: Int = DefaultWebFetchMaxContentTokens,
        onEngineSelect: (WebFetchEngine) -> Unit = {},
        onMaxUsesChange: (Int) -> Unit = {},
        onMaxContentTokensChange: (Int) -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                WebFetchSettingsDialog(
                    engine = engine,
                    nativeFetchAvailable = nativeFetchAvailable,
                    maxUses = maxUses,
                    maxContentTokens = maxContentTokens,
                    onEngineSelect = onEngineSelect,
                    onMaxUsesChange = onMaxUsesChange,
                    onMaxContentTokensChange = onMaxContentTokensChange,
                    onDismissRequest = {},
                )
            }
        }
        composeTestRule.waitForIdle()
    }
}
