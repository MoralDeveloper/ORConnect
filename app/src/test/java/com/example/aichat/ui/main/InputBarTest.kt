package com.example.aichat.ui.main

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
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
class InputBarTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val input = mutableStateOf("")
    private val imeVisible = mutableStateOf(false)
    private var backDispatcher: OnBackPressedDispatcher? = null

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

    @Test
    fun hidingTheKeyboardReturnsTheBarToItsNormalWidth() {
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }

        imeVisible.value = true
        composeTestRule.waitForIdle()
        imeVisible.value = false

        composeTestRule.waitUntil(timeoutMillis = 5_000) { kotlin.math.abs(barWidth() - collapsedWidth) < 0.5f }
    }

    @Test
    fun backPressReturnsTheBarToItsNormalWidthWhileTheKeyboardIsStillUp() {
        imeVisible.value = true
        showInputBar()
        val collapsedWidth = barWidth()
        composeTestRule.onNodeWithTag(InputBarTestTag).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { barWidth() > collapsedWidth + 1f }

        composeTestRule.runOnUiThread { backDispatcher!!.onBackPressed() }

        composeTestRule.waitUntil(timeoutMillis = 5_000) { kotlin.math.abs(barWidth() - collapsedWidth) < 0.5f }
        assertTrue(imeVisible.value)
    }

    @Test
    fun tappingThePlusButtonOpensTheMenu() {
        showInputBar()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        listOf(R.string.camera, R.string.gallery, R.string.files, R.string.chat_settings).forEach { label ->
            composeTestRule.onNodeWithText(context.getString(label)).assertIsDisplayed()
        }
    }

    @Test
    fun openingTheMenuDoesNotMoveTheBarContents() {
        showInputBar()
        val before = barElementBounds()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        val after = barElementBounds()
        before.zip(after).forEach { (old, new) ->
            assertEquals(old.center.y, new.center.y, 0.5f)
            assertEquals(old.top, new.top, 0.5f)
            assertEquals(old.bottom, new.bottom, 0.5f)
        }
    }

    @Test
    fun tappingAMenuItemClosesTheMenu() {
        showInputBar()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        // A real touch goes through hit testing, so this also checks that the menu items above the bar receive it.
        composeTestRule.onNodeWithText(context.getString(R.string.camera)).performTouchInput { click() }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText(context.getString(R.string.camera)).fetchSemanticsNodes().isEmpty()
        }
    }

    /** Bounds of the bar and the things on it, in the same order every time. */
    private fun barElementBounds(): List<Rect> = listOf(
        composeTestRule.onNodeWithTag(InputBarTestTag),
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)),
        composeTestRule.onNodeWithText(context.getString(R.string.input_placeholder)),
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.voice_input)),
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.voice_mode)),
    ).map { it.fetchSemanticsNode().boundsInRoot }

    private fun barWidth(): Float =
        composeTestRule.onNodeWithTag(InputBarTestTag).fetchSemanticsNode().boundsInRoot.width

    /** Places the bar at the bottom of a full-size screen, as the main screen does, so the menu has room above it. */
    private fun showInputBar() {
        composeTestRule.setContent {
            AIChatTheme {
                backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    InputBar(
                        text = input.value,
                        onTextChange = { input.value = it },
                        imeVisible = imeVisible.value,
                    )
                }
            }
        }
    }
}
