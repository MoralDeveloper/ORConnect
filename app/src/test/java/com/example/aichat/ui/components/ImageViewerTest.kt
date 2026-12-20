package com.example.aichat.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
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
                ImageViewerContent(picture, "A picture", onCloseClick = onClose)
            }
        }
    }
}
