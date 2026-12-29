package com.example.aichat.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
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

// A phone-sized window, the size the viewer is shown in.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ImageViewerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val picture by lazy { requireNotNull(decodeDownsampledImage(pngBytes(4, 3))) }

    @Test
    fun closeButtonClosesTheViewer() {
        var closes = 0
        setContent { closes++ }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, closes)
    }

    @Test
    fun tappingTheBackdropClosesTheViewer() {
        var closes = 0
        setContent { closes++ }

        // The top-left corner is backdrop: the close button sits inside its inset, and the picture is fitted to the
        // centre of the window.
        composeTestRule.onNodeWithTag(ImageViewerScrimTag)
            .performTouchInput { click(Offset(5f, 5f)) }
        composeTestRule.waitForIdle()

        assertEquals(1, closes)
    }

    @Test
    fun thePictureFitsInsideTheInsetAtItsOwnAspectRatio() {
        setContent {}

        val inset = ImageViewerPictureInset.value * context.resources.displayMetrics.density
        val root = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        // The backdrop merges its children's semantics, so the picture's own node is found in the unmerged tree.
        val picture = composeTestRule.onNodeWithContentDescription("A picture", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot

        assertEquals(root.left + inset, picture.left, 0.5f)
        assertEquals(root.right - inset, picture.right, 0.5f)
        assertTrue(picture.top >= root.top + inset - 0.5f)
        assertTrue(picture.bottom <= root.bottom - inset + 0.5f)
        assertEquals((root.top + root.bottom) / 2f, (picture.top + picture.bottom) / 2f, 0.5f)
        assertEquals(4f / 3f, picture.width / picture.height, 0.01f)
    }

    @Test
    fun theViewerInADialogClosesFromItsCloseButton() {
        var closes = 0
        composeTestRule.setContent {
            AIChatTheme {
                ImageViewer(picture, "A picture") { closes++ }
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, closes)
    }

    private fun setContent(onClose: () -> Unit) {
        composeTestRule.setContent {
            AIChatTheme {
                ImageViewerContent(picture, "A picture", glow = ambientGlow(picture), onCloseClick = onClose)
            }
        }
    }
}
