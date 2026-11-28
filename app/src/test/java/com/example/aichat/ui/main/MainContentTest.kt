package com.example.aichat.ui.main

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.aichat.R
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

    @Test
    fun openingTheMenuDoesNotMoveTheTitleOrSubtitle() {
        val subtitle = context.resources.getStringArray(R.array.intro_subtitles)[0]
        composeTestRule.setContent {
            AIChatTheme {
                MainContent(
                    uiState = MainUiState(subtitleSeed = 0),
                    onInputChange = {},
                    onAddModelsOpenChange = {},
                    onOpenSettings = {},
                )
            }
        }
        val titleBefore = boundsOf(context.getString(R.string.app_name))
        val subtitleBefore = boundsOf(subtitle)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(titleBefore.center.y, boundsOf(context.getString(R.string.app_name)).center.y, 0.5f)
        assertEquals(subtitleBefore.center.y, boundsOf(subtitle).center.y, 0.5f)
    }

    @Test
    fun modelButtonAsksToOpenTheAddModelsSheet() {
        var openRequest: Boolean? = null
        composeTestRule.setContent {
            AIChatTheme {
                MainContent(
                    uiState = MainUiState(),
                    onInputChange = {},
                    onAddModelsOpenChange = { openRequest = it },
                    onOpenSettings = {},
                )
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.model)).performClick()

        assertEquals(true, openRequest)
    }

    @Test
    fun openAddModelsSheetShowsItsHeadline() {
        composeTestRule.setContent {
            AIChatTheme {
                MainContent(
                    uiState = MainUiState(addModelsOpen = true),
                    onInputChange = {},
                    onAddModelsOpenChange = {},
                    onOpenSettings = {},
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.add_models)).assertIsDisplayed()
    }

    @Test
    fun closeButtonAsksToCloseTheAddModelsSheet() {
        var openRequest: Boolean? = null
        composeTestRule.setContent {
            AIChatTheme {
                MainContent(
                    uiState = MainUiState(addModelsOpen = true),
                    onInputChange = {},
                    onAddModelsOpenChange = { openRequest = it },
                    onOpenSettings = {},
                )
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(false, openRequest)
    }

    private fun boundsOf(text: String): Rect =
        composeTestRule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
}
