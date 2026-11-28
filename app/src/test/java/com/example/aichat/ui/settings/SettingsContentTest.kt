package com.example.aichat.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.aichat.R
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

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theKeyFieldSitsToTheRightOfItsLabel() {
        composeTestRule.setContent {
            AIChatTheme {
                SettingsContent(uiState = SettingsUiState(), onOpenRouterKeyChange = {}, onNavigateUp = {})
            }
        }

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
                    onNavigateUp = {},
                )
            }
        }

        composeTestRule.onNode(hasSetTextAction()).performTextInput("sk-or")
        composeTestRule.waitUntil(timeoutMillis = 5_000) { key.value == "sk-or" }

        assertEquals("sk-or", key.value)
    }

    @Test
    fun theBackButtonNavigatesUp() {
        var navigatedUp = false
        composeTestRule.setContent {
            AIChatTheme {
                SettingsContent(
                    uiState = SettingsUiState(),
                    onOpenRouterKeyChange = {},
                    onNavigateUp = { navigatedUp = true },
                )
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()

        assertTrue(navigatedUp)
    }
}
