package com.example.aichat.ui.main

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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

    private fun engineLabel(engine: WebFetchEngine): String = context.getString(engine.labelRes())

    private fun setDialog(
        engine: WebFetchEngine = WebFetchEngine.Exa,
        nativeFetchAvailable: Boolean = true,
        onEngineSelect: (WebFetchEngine) -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                WebFetchSettingsDialog(
                    engine = engine,
                    nativeFetchAvailable = nativeFetchAvailable,
                    onEngineSelect = onEngineSelect,
                    onDismissRequest = {},
                )
            }
        }
        composeTestRule.waitForIdle()
    }
}
