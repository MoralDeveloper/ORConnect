package com.example.aichat.ui.main

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.aichat.R
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MainContentTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val gpt = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o")
    private val claude = OpenRouterModel("anthropic/claude-sonnet-4.5", "Anthropic: Claude Sonnet 4.5")

    @Test
    fun openingTheMenuDoesNotMoveTheTitleOrSubtitle() {
        val subtitle = context.resources.getStringArray(R.array.intro_subtitles)[0]
        setMain(MainUiState(subtitleSeed = 0))

        val titleBefore = boundsOf(context.getString(R.string.app_name))
        val subtitleBefore = boundsOf(subtitle)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(titleBefore.center.y, boundsOf(context.getString(R.string.app_name)).center.y, 0.5f)
        assertEquals(subtitleBefore.center.y, boundsOf(subtitle).center.y, 0.5f)
    }

    @Test
    fun theModelButtonSaysToSelectAModelWhenNothingIsSelected() {
        setMain(MainUiState())

        composeTestRule.onNodeWithText(context.getString(R.string.select_model)).assertIsDisplayed()
    }

    @Test
    fun theModelButtonShowsTheNameOfTheSelectedModel() {
        setMain(MainUiState(selectedModels = listOf(gpt)))

        composeTestRule.onNodeWithText("GPT-4o").assertIsDisplayed()
    }

    @Test
    fun theModelButtonCountsWhenSeveralModelsAreSelected() {
        setMain(MainUiState(selectedModels = listOf(gpt, claude)))

        composeTestRule.onNodeWithText(context.getString(R.string.models_selected_count, 2)).assertIsDisplayed()
    }

    @Test
    fun tappingTheModelButtonAsksToOpenTheMenu() {
        var menuRequest: Boolean? = null
        setMain(MainUiState(), onModelMenuOpenChange = { menuRequest = it })

        composeTestRule.onNodeWithText(context.getString(R.string.select_model)).performClick()

        assertEquals(true, menuRequest)
    }

    @Test
    fun theOpenMenuListsTheSelectedModelsAndAnAddModelItem() {
        setMain(MainUiState(selectedModels = listOf(gpt), modelMenuOpen = true))

        composeTestRule.onNode(hasText("GPT-4o") and hasAnyAncestor(isPopup())).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.add_model)).assertIsDisplayed()
    }

    @Test
    fun tappingASelectedModelInTheMenuDeselectsIt() {
        var toggled: OpenRouterModel? = null
        setMain(MainUiState(selectedModels = listOf(gpt), modelMenuOpen = true), onModelToggle = { toggled = it })

        composeTestRule.onNode(hasText("GPT-4o") and hasAnyAncestor(isPopup())).performClick()

        assertEquals(gpt, toggled)
    }

    @Test
    fun theAddModelItemClosesTheMenuAndOpensTheSheet() {
        var menuRequest: Boolean? = null
        var sheetRequest: Boolean? = null
        setMain(
            MainUiState(modelMenuOpen = true),
            onAddModelsOpenChange = { sheetRequest = it },
            onModelMenuOpenChange = { menuRequest = it },
        )

        composeTestRule.onNodeWithText(context.getString(R.string.add_model)).performClick()

        assertEquals(false, menuRequest)
        assertEquals(true, sheetRequest)
    }

    @Test
    fun theModelButtonHasNoEntriesInTheMenuWhenNothingIsSelected() {
        setMain(MainUiState(modelMenuOpen = true))

        composeTestRule.onAllNodesWithText("GPT-4o").assertCountEquals(0)
        composeTestRule.onNodeWithText(context.getString(R.string.add_model)).assertIsDisplayed()
    }

    private fun setMain(
        uiState: MainUiState,
        onAddModelsOpenChange: (Boolean) -> Unit = {},
        onModelMenuOpenChange: (Boolean) -> Unit = {},
        onModelToggle: (OpenRouterModel) -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                MainContent(
                    uiState = uiState,
                    onInputChange = {},
                    onAddModelsOpenChange = onAddModelsOpenChange,
                    onModelMenuOpenChange = onModelMenuOpenChange,
                    onModelToggle = onModelToggle,
                    onOpenSettings = {},
                )
            }
        }
    }

    private fun boundsOf(text: String): Rect =
        composeTestRule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
}
