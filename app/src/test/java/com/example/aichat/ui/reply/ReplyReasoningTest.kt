package com.example.aichat.ui.reply

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReplyReasoningTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun reasoningStartsCollapsedAndExpandsWhenTapped() {
        val reasoning = "Think through the answer."
        composeTestRule.setContent {
            AIChatTheme {
                ReplyReasoning(text = reasoning, style = MaterialTheme.typography.bodyLarge)
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.reasoning_title)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(reasoning).assertCountEquals(0)

        composeTestRule.onNode(hasClickAction()).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(reasoning).assertIsDisplayed()
    }
}
