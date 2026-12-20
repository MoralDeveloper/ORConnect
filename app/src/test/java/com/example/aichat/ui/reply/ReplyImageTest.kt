package com.example.aichat.ui.reply

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.example.aichat.R
import com.example.aichat.ui.components.pngDataUrl
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ReplyImageTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val imageDescription by lazy { context.getString(R.string.generated_image_description) }
    private val closeDescription by lazy { context.getString(R.string.close) }

    @Test
    fun tappingAGeneratedImageOpensItAndItsCloseButtonClosesIt() {
        composeTestRule.setContent {
            AIChatTheme {
                ReplyImage(GeneratedImage(pngDataUrl(4, 3), width = 4, height = 3), immediate = true)
            }
        }

        composeTestRule.onNodeWithContentDescription(imageDescription).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(closeDescription).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithContentDescription(closeDescription).assertCountEquals(0)
    }

    @Test
    fun anImageThatCannotBeDecodedHasNothingToOpen() {
        composeTestRule.setContent {
            AIChatTheme {
                ReplyImage(GeneratedImage("https://a.example/cat.png", width = 4, height = 3), immediate = true)
            }
        }

        composeTestRule.onAllNodesWithContentDescription(imageDescription).assertCountEquals(0)
    }
}
