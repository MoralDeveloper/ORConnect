package com.example.aichat.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import com.example.aichat.R
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.ui.main.ModelCatalog
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SettingsContentTest {

    private val maskedKey = "\u2022".repeat(5)

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theKeyFieldSitsToTheRightOfItsLabel() {
        setSettingsContent()

        val label = composeTestRule.onNodeWithText(context.getString(R.string.settings_openrouter_key))
            .fetchSemanticsNode().boundsInRoot
        val field = composeTestRule.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot

        assertTrue(field.left >= label.right)
        assertEquals(label.center.y, field.center.y, 1f)
    }

    @Test
    fun typingReportsTheNewKey() {
        val key = mutableStateOf("")
        composeTestRule.setContent {
            AIChatTheme {
                SettingsContent(
                    uiState = SettingsUiState(openRouterKey = key.value),
                    onOpenRouterKeyChange = { key.value = it },
                    onAudioModelClick = {},
                    onAudioModelDismiss = {},
                    onAudioModelRetry = {},
                    onAudioModelSelect = {},
                    onNavigateUp = {},
                )
            }
        }

        composeTestRule.onNode(hasSetTextAction()).performTextInput("sk-or")
        composeTestRule.waitUntil(timeoutMillis = 5_000) { key.value == "sk-or" }

        assertEquals("sk-or", key.value)
    }

    @Test
    fun theKeyIsHiddenUntilTheEyeButtonIsPressed() {
        setSettingsContent(uiState = SettingsUiState(openRouterKey = "sk-or"))
        assertEquals(maskedKey, shownKeyText())

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.show_openrouter_key)).performClick()
        composeTestRule.waitForIdle()
        assertEquals("sk-or", shownKeyText())

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.hide_openrouter_key)).performClick()
        composeTestRule.waitForIdle()
        assertEquals(maskedKey, shownKeyText())
    }

    /** The text the key field draws after its visual transformation, such as dots while the key is hidden. */
    private fun shownKeyText(): String {
        val layouts = mutableListOf<TextLayoutResult>()
        composeTestRule.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
            .action?.invoke(layouts)
        return layouts.single().layoutInput.text.text
    }

    @Test
    fun theBackButtonNavigatesUp() {
        var navigatedUp = false
        setSettingsContent(onNavigateUp = { navigatedUp = true })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()

        assertTrue(navigatedUp)
    }

    @Test
    fun theAudioModelButtonShowsTheChosenModelName() {
        setSettingsContent(uiState = SettingsUiState(audioModel = GPT_AUDIO))

        composeTestRule.onNodeWithText("GPT-4o Audio").assertIsDisplayed()
    }

    @Test
    fun theAudioModelButtonAsksToOpenTheDialog() {
        var opened = false
        setSettingsContent(onAudioModelClick = { opened = true })

        composeTestRule.onNodeWithText(context.getString(R.string.select_model)).performClick()

        assertTrue(opened)
    }

    @Test
    fun choosingAnAudioModelReportsIt() {
        var chosen: OpenRouterModel? = null
        setSettingsContent(
            uiState = SettingsUiState(
                audioModelDialogVisible = true,
                audioModelCatalog = ModelCatalog.Loaded(listOf(GPT_AUDIO, GEMINI_AUDIO)),
            ),
            onAudioModelSelect = { chosen = it },
        )

        composeTestRule.onNodeWithText("Gemini 2.5 Flash").performClick()

        assertEquals(GEMINI_AUDIO, chosen)
    }

    @Test
    fun aFailedAudioModelLoadCanBeRetried() {
        var retried = false
        setSettingsContent(
            uiState = SettingsUiState(
                audioModelDialogVisible = true,
                audioModelCatalog = ModelCatalog.Failed,
            ),
            onAudioModelRetry = { retried = true },
        )

        composeTestRule.onNodeWithText(context.getString(R.string.retry)).performClick()

        assertTrue(retried)
    }

    private fun setSettingsContent(
        uiState: SettingsUiState = SettingsUiState(),
        onOpenRouterKeyChange: (String) -> Unit = {},
        onAudioModelClick: () -> Unit = {},
        onAudioModelDismiss: () -> Unit = {},
        onAudioModelRetry: () -> Unit = {},
        onAudioModelSelect: (OpenRouterModel) -> Unit = {},
        onNavigateUp: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                SettingsContent(
                    uiState = uiState,
                    onOpenRouterKeyChange = onOpenRouterKeyChange,
                    onAudioModelClick = onAudioModelClick,
                    onAudioModelDismiss = onAudioModelDismiss,
                    onAudioModelRetry = onAudioModelRetry,
                    onAudioModelSelect = onAudioModelSelect,
                    onNavigateUp = onNavigateUp,
                )
            }
        }
    }

    private companion object {
        val GPT_AUDIO = OpenRouterModel(
            id = "openai/gpt-4o-audio-preview",
            name = "OpenAI: GPT-4o Audio",
            architecture = ModelArchitecture(listOf("text", "audio")),
        )
        val GEMINI_AUDIO = OpenRouterModel(
            id = "google/gemini-2.5-flash",
            name = "Google: Gemini 2.5 Flash",
            architecture = ModelArchitecture(listOf("text", "audio", "image")),
        )
    }
}
