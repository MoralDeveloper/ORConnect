package com.example.aichat.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.media3.common.PlaybackException
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class VideoViewerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val picture by lazy { requireNotNull(decodeDownsampledImage(pngBytes(4, 3))) }

    @Test
    fun closeButtonClosesTheViewer() {
        var closes = 0
        setContent(onClose = { closes++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, closes)
    }

    @Test
    fun tappingTheBackdropClosesTheViewer() {
        var closes = 0
        setContent(onClose = { closes++ })

        composeTestRule.onNodeWithTag(VideoViewerScrimTag)
            .performTouchInput { click(Offset(5f, 5f)) }
        composeTestRule.waitForIdle()

        assertEquals(1, closes)
    }

    @Test
    fun tappingTheVideoTogglesTheControls() {
        var toggles = 0
        setContent(onClose = {}, onToggleControls = { toggles++ })

        composeTestRule.onNodeWithTag(VideoViewerPlayerTag).performTouchInput {
            click(Offset(center.x + 100f, center.y))
        }
        composeTestRule.waitForIdle()

        assertEquals(1, toggles)
    }

    @Test
    fun theVideoStaysInsideTheInset() {
        setContent(onClose = {})

        val inset = VideoViewerPictureInset.value * context.resources.displayMetrics.density
        val root = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        val video = composeTestRule.onNodeWithContentDescription("A video", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot

        assertEquals(root.left + inset, video.left, 0.5f)
        assertEquals(root.right - inset, video.right, 0.5f)
        assertTrue(video.top >= root.top + inset - 0.5f)
        assertTrue(video.bottom <= root.bottom - inset + 0.5f)
    }

    @Test
    fun decoderFailureTriggersSoftwareFallback() {
        assertTrue(shouldUseSoftwareDecoder(PlaybackException.ERROR_CODE_DECODING_FAILED, false))
    }

    @Test
    fun nonDecoderFailureDoesNotTriggerSoftwareFallback() {
        assertFalse(shouldUseSoftwareDecoder(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, false))
    }

    @Test
    fun softwareDecoderFailureDoesNotRetry() {
        assertFalse(shouldUseSoftwareDecoder(PlaybackException.ERROR_CODE_DECODING_FAILED, true))
    }

    private fun setContent(
        onClose: () -> Unit,
        onToggleControls: () -> Unit = {},
        showControls: Boolean = true,
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                VideoViewerLayout(
                    player = null,
                    preview = picture,
                    contentDescription = "A video",
                    showControls = showControls,
                    onToggleControls = onToggleControls,
                    onCloseClick = onClose,
                )
            }
        }
    }
}
