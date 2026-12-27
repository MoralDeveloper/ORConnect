package com.example.aichat.ui.main

import android.content.ClipboardManager
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AssistantReplyActionsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theActionsCopyOnlyOutputAndRunTheirCallbacks() {
        var retryCount = 0
        var deleteCount = 0
        val reasoning = "```reasoning\n{\"text\":\"Hidden thoughts\"}\n```"
        val toolCall = "```shell-command\n{\"commands\":[\"ls -la\"]}\n```"
        composeTestRule.setContent {
            AIChatTheme {
                AssistantReplyActions(
                    text = "Hello **world**.\n\n$reasoning\n\n$toolCall\n\nDone.",
                    onRetryReply = { retryCount++ },
                    onDeleteReply = { deleteCount++ },
                )
            }
        }

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.copy_reply)).performClick()
        composeTestRule.waitForIdle()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        assertEquals("Hello **world**.\n\nDone.", clipboard.primaryClip?.getItemAt(0)?.text?.toString())

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.retry_reply)).performClick()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.delete_reply)).performClick()
        assertEquals(1, retryCount)
        assertEquals(1, deleteCount)
    }
}
