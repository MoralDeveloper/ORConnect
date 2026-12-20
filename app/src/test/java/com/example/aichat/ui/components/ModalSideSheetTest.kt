package com.example.aichat.ui.components

import android.view.WindowManager
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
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

    @Test
    fun closingTheSheetLetsTapsReachTheScreenWhileItSlidesOut() {
        var dismissals = 0
        setSheet { dismissals++ }
        val dialogWindow = requireNotNull(ShadowDialog.getLatestDialog()).window!!
        assertEquals(0, dialogWindow.attributes.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()

        // Checked before any frame is drawn: taps must pass through from the tap that starts the close.
        assertTrue(dialogWindow.attributes.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals("The sheet should still be sliding out", 0, dismissals)
    }

    @Test
    fun theSheetIsDismissedAsSoonAsItHasLeftTheWindow() {
        var dismissals = 0
        setSheet { dismissals++ }
        val windowEnd = composeTestRule.onNodeWithTag(ModalSideSheetScrimTag).fetchSemanticsNode().boundsInWindow.right

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        // The panel's start edge before each frame. Read before advancing, since the dismissal removes the sheet.
        val panelStarts = mutableListOf<Float>()
        while (dismissals == 0 && panelStarts.size < MAX_FRAMES) {
            panelStarts += panelStart()
            composeTestRule.mainClock.advanceTimeByFrame()
        }
        val dismissedAtFrame = panelStarts.size

        assertEquals(1, dismissals)
        assertTrue("The sheet should move before it is dismissed", panelStarts.size >= 2)
        val leftWindowFrame = panelStarts.indexOfFirst { it >= windowEnd }
        if (leftWindowFrame >= 0) {
            assertTrue(
                "Dismissed ${dismissedAtFrame - leftWindowFrame} frames after the sheet left the window",
                dismissedAtFrame - leftWindowFrame <= DISMISS_FRAME_TOLERANCE,
            )
        } else {
            // The sheet can clear the edge on the same frame it is dismissed, so it must be about to.
            val step = panelStarts.last() - panelStarts[panelStarts.size - 2]
            assertTrue(
                "Dismissed while the sheet was still far from the window edge",
                windowEnd - panelStarts.last() <= DISMISS_FRAME_TOLERANCE * step,
            )
        }
    }

    @Test
    fun aStartSideSheetSitsOnTheStartEdgeAndIsDismissedFromTheOtherSide() {
        var dismissals = 0
        composeTestRule.setContent {
            AIChatTheme {
                ModalSideSheet(
                    headline = HEADLINE,
                    onDismissRequest = { dismissals++ },
                    side = ModalSideSheetSide.Start,
                )
            }
        }

        // The headline is on the panel, so tapping it keeps the sheet open.
        composeTestRule.onNodeWithText(HEADLINE).performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, dismissals)

        // The top-right corner is outside a start-side panel, so tapping it dismisses the sheet.
        composeTestRule.onNodeWithTag(ModalSideSheetScrimTag)
            .performTouchInput { click(Offset(width - 5f, 5f)) }
        composeTestRule.waitForIdle()
        assertEquals(1, dismissals)
    }

    @Test
    fun aCloseCallbackGivenToTheContentDismissesTheSheet() {
        var dismissals = 0
        composeTestRule.setContent {
            AIChatTheme {
                ModalSideSheet(headline = HEADLINE, onDismissRequest = { dismissals++ }) { closeSheet ->
                    Button(onClick = closeSheet) { Text(ACTION) }
                }
            }
        }

        composeTestRule.onNodeWithText(ACTION).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, dismissals)
    }

    @Test
    fun aPanelOnAPhoneSizedWindowIsThreeQuartersOfTheWindowWidth() {
        setSheet {}

        val panelWidth = composeTestRule.onNode(hasTestTag(ModalSideSheetPanelTag), useUnmergedTree = true)
            .fetchSemanticsNode().size.width
        assertEquals(411 * 0.75f * composeTestRule.density.density, panelWidth.toFloat(), 1f)
    }

    @Test
    @Config(qualifiers = "w1920dp-h1080dp")
    fun aPanelOnAWideWindowIsCappedAt500Dp() {
        setSheet {}

        val panelWidth = composeTestRule.onNode(hasTestTag(ModalSideSheetPanelTag), useUnmergedTree = true)
            .fetchSemanticsNode().size.width
        assertEquals(with(composeTestRule.density) { 500.dp.toPx() }, panelWidth.toFloat(), 1f)
    }

    @Test
    fun theHeadlineSitsTwentyFourDpFromThePanelEdge() {
        setSheet {}

        val panel = composeTestRule.onNode(hasTestTag(ModalSideSheetPanelTag), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInWindow
        val headline = composeTestRule.onNodeWithText(HEADLINE, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInWindow
        assertEquals(with(composeTestRule.density) { 24.dp.toPx() }, headline.left - panel.left, 1f)
    }

    @Test
    fun theCloseIconSitsTwentyFourDpFromThePanelEdge() {
        setSheet {}

        val panel = composeTestRule.onNode(hasTestTag(ModalSideSheetPanelTag), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInWindow
        // The 24dp icon box, not its button. The drawn X is about 5.3dp inside the box, so the box sits 18.7dp from
        // the edge to put the X 24dp from it.
        val closeIcon = composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.close),
            useUnmergedTree = true,
        ).fetchSemanticsNode().boundsInWindow
        assertEquals(with(composeTestRule.density) { 18.7.dp.toPx() }, panel.right - closeIcon.right, 1f)
    }

    private fun setSheet(onDismissRequest: () -> Unit) {
        composeTestRule.setContent {
            AIChatTheme {
                ModalSideSheet(headline = HEADLINE, onDismissRequest = onDismissRequest)
            }
        }
    }

    // The panel's start edge in window coordinates; it moves as the sheet slides out.
    private fun panelStart(): Float =
        composeTestRule.onNode(hasTestTag(ModalSideSheetPanelTag), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInWindow.left

    private companion object {
        const val HEADLINE = "Add models"
        const val ACTION = "Do it"
        const val MAX_FRAMES = 300
        const val DISMISS_FRAME_TOLERANCE = 3
    }
}
