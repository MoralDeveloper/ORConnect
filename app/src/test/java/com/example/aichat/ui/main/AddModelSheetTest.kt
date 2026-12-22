package com.example.aichat.ui.main

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.aichat.R
import com.example.aichat.data.models.HttpStatusException
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.ModelsTransport
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.OutputModality
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class AddModelSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val settings = SettingsRepository(
        context.getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE),
    )
    private var failNextLoad = false
    private var dismissals = 0
    private val requestedUrls = mutableListOf<String>()

    @Test
    fun theTranscriptionSheetShowsItsHeadlineAndListsOnlyTranscriptionModels() {
        setSheet(output = OutputModality.Transcription, headline = "Add microphone model")

        composeTestRule.onNodeWithText("Add microphone model").assertIsDisplayed()
        assertTrue(requestedUrls.all { it.contains("output_modalities=transcription") })
    }

    @Test
    fun theSheetListsTheCatalogModelsWithoutTheCompanyName() {
        setSheet()

        composeTestRule.onNodeWithText(GPT_TITLE).assertIsDisplayed()
        composeTestRule.onNodeWithText(CLAUDE_TITLE).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(GPT_NAME).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(CLAUDE_NAME).assertCountEquals(0)
    }

    @Test
    fun theSearchFieldNarrowsTheList() {
        setSheet()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("claude")
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText(GPT_TITLE).assertCountEquals(0)
        composeTestRule.onNodeWithText(CLAUDE_TITLE).assertIsDisplayed()
    }

    @Test
    fun aFavoriteStarMovesTheModelToTheFavoriteTab() {
        setSheet()

        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.add_favorite))[0].performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.tab_favorite)).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(GPT_TITLE).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(CLAUDE_TITLE).assertCountEquals(0)
        assertEquals(listOf(GPT_ID), settings.loadFavoriteModelIds())
    }

    @Test
    fun theFavoriteTabSaysWhenNothingIsFavorite() {
        setSheet()

        composeTestRule.onNodeWithText(context.getString(R.string.tab_favorite)).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.no_favorite_models)).assertIsDisplayed()
    }

    @Test
    fun pickingAModelAddsItToTheRecentTab() {
        setSheet()

        composeTestRule.onNodeWithText(GPT_TITLE).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.tab_recent)).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(GPT_TITLE).assertIsDisplayed()
        assertEquals(listOf(GPT_ID), settings.loadRecentModelIds())
    }

    @Test
    fun aFailedLoadShowsARetryThatLoadsTheModels() {
        failNextLoad = true
        setSheet()

        composeTestRule.onNodeWithText(context.getString(R.string.models_load_error)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.retry)).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(GPT_TITLE).assertIsDisplayed()
    }

    @Test
    fun closeButtonDismissesTheSheet() {
        setSheet()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, dismissals)
    }

    @Test
    fun theSelectedModelIsMarkedAsSelected() {
        setSheet(selectedModelId = GPT_ID)

        composeTestRule.onNode(isSelectable() and hasText(GPT_TITLE)).assertIsSelected()
        composeTestRule.onNode(isSelectable() and hasText(CLAUDE_TITLE)).assertIsNotSelected()
    }

    @Test
    fun pickingAModelSelectsIt() {
        var selected: OpenRouterModel? = null
        setSheet(onModelSelect = { selected = it })

        composeTestRule.onNodeWithText(CLAUDE_TITLE).performClick()
        composeTestRule.waitForIdle()

        assertEquals(OpenRouterModel(CLAUDE_ID, CLAUDE_NAME), selected)
    }

    private fun setSheet(
        selectedModelId: String? = null,
        output: OutputModality = OutputModality.All,
        headline: String = context.getString(R.string.add_model),
        onModelSelect: (OpenRouterModel) -> Unit = {},
    ) {
        val transport = object : ModelsTransport {
            override suspend fun get(url: String, bearerToken: String?): String {
                requestedUrls += url
                if (failNextLoad) {
                    failNextLoad = false
                    throw IOException("offline")
                }
                if (bearerToken != null) throw HttpStatusException(401)
                return if (url.contains("offset=0")) CATALOG_JSON else "{\"data\":[]}"
            }
        }
        composeTestRule.setContent {
            AIChatTheme {
                AddModelSheet(
                    modelsRepository = ModelsRepository(settings, transport),
                    settingsRepository = settings,
                    headline = headline,
                    selectedModelId = selectedModelId,
                    onModelSelect = onModelSelect,
                    onDismissRequest = { dismissals++ },
                    output = output,
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    private companion object {
        const val GPT_ID = "openai/gpt-4o"
        const val CLAUDE_ID = "anthropic/claude-sonnet-4.5"
        const val GPT_NAME = "OpenAI: GPT-4o"
        const val CLAUDE_NAME = "Anthropic: Claude Sonnet 4.5"
        const val GPT_TITLE = "GPT-4o"
        const val CLAUDE_TITLE = "Claude Sonnet 4.5"

        const val CATALOG_JSON = "{\"data\":[" +
            "{\"id\":\"$GPT_ID\",\"name\":\"$GPT_NAME\"}," +
            "{\"id\":\"$CLAUDE_ID\",\"name\":\"$CLAUDE_NAME\"}" +
            "]}"
    }
}
