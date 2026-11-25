package com.example.aichat.ui.main

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class InputBarTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val input = mutableStateOf("")

    @Test
    fun typingUpdatesTheInputText() {
        showInputBar()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("hello")
        composeTestRule.waitUntil(timeoutMillis = 5_000) { input.value == "hello" }
    }

    @Test
    fun placeholderShowsWhileTheInputIsEmpty() {
        showInputBar()

        composeTestRule.onNodeWithText(context.getString(R.string.input_placeholder)).assertExists()
    }

    @Test
    fun typedTextIsShownInsteadOfThePlaceholder() {
        input.value = "hello"
        showInputBar()

        composeTestRule.onNodeWithText(context.getString(R.string.input_placeholder)).assertDoesNotExist()
        assertEquals("hello", input.value)
    }

    @Test
    fun tappingTheBarWidensItByTheFocusedExpansion() {
        showInputBar()
        val collapsedWidth = barWidth()

        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitForIdle()

        val expectedGrowth = with(composeTestRule.density) { InputBarFocusedExpansion.toPx() }
        assertEquals(expectedGrowth, barWidth() - collapsedWidth, 0.5f)
    }

    private fun barWidth(): Float =
        composeTestRule.onNodeWithTag(InputBarTestTag).fetchSemanticsNode().boundsInRoot.width

    private fun showInputBar() {
        composeTestRule.setContent {
            AIChatTheme {
                InputBar(
                    text = input.value,
                    onTextChange = { input.value = it },
                )
            }
        }
    }
}
