package com.example.aichat.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

// A phone-sized window, so the panel leaves room at its start edge for the scrim.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ModalSideSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun closeButtonDismissesTheSheet() {
        var dismissals = 0
        setSheet { dismissals++ }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, dismissals)
    }

    @Test
    fun tappingTheScrimDismissesTheSheet() {
        var dismissals = 0
        setSheet { dismissals++ }

        // The top-left corner is outside the panel, which sits at the end edge.
        composeTestRule.onNodeWithTag(ModalSideSheetScrimTag)
            .performTouchInput { click(Offset(5f, 5f)) }
        composeTestRule.waitForIdle()

        assertEquals(1, dismissals)
    }

    @Test
    fun tappingTheSheetKeepsItOpen() {
        var dismissals = 0
        setSheet { dismissals++ }

        composeTestRule.onNodeWithText(HEADLINE).performClick()
        composeTestRule.waitForIdle()

        assertEquals(0, dismissals)
    }

    @Test
    fun closingTheSheetUndimsTheScreenBeforeTheSheetLeaves() {
        var dismissals = 0
        setSheet { dismissals++ }
        val dialogWindow = requireNotNull(ShadowDialog.getLatestDialog()).window!!
        assertTrue(dialogWindow.attributes.dimAmount > 0f)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        var frames = 0
        while (dialogWindow.attributes.dimAmount > 0f && frames < MAX_FRAMES) {
            composeTestRule.mainClock.advanceTimeByFrame()
            frames++
        }

        assertEquals(0f, dialogWindow.attributes.dimAmount, 0f)
        assertEquals("The sheet should still be sliding out when the dim is gone", 0, dismissals)
    }

    private fun setSheet(onDismissRequest: () -> Unit) {
        composeTestRule.setContent {
            AIChatTheme {
                ModalSideSheet(headline = HEADLINE, onDismissRequest = onDismissRequest)
            }
        }
    }

    private companion object {
        const val HEADLINE = "Add models"
        const val MAX_FRAMES = 300
    }
}
