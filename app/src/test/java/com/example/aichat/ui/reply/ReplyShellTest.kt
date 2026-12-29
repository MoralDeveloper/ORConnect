package com.example.aichat.ui.reply

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReplyShellTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun shellStartsCollapsedAndExpandsToTheFullCommandAndOutput() {
        val command = "which git curl; echo done"
        val output = "/usr/bin/git\n/usr/bin/curl"
        val item = buildJsonObject {
            putJsonArray("output") {
                addJsonObject {
                    put("stdout", output)
                    put("stderr", "")
                }
            }
        }
        composeTestRule.setContent {
            AIChatTheme {
                ReplyShell(ShellCall(listOf(command), item), style = MaterialTheme.typography.bodyLarge)
            }
        }

        composeTestRule.onAllNodes(hasText(output, substring = true)).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(command).assertCountEquals(1)
        composeTestRule.onNode(hasClickAction()).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasText(output, substring = true)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.code)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(command).assertCountEquals(2)

        composeTestRule.onAllNodes(hasClickAction())[0].performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodes(hasText(output, substring = true)).assertCountEquals(0)
    }

    @Test
    fun aLegacyShellCallWithoutOutputCanStillBeExpanded() {
        composeTestRule.setContent {
            AIChatTheme {
                ReplyShell(ShellCall(listOf("ls -la")), style = MaterialTheme.typography.bodyLarge)
            }
        }

        composeTestRule.onNode(hasClickAction()).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.shell_no_output)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.code)).assertDoesNotExist()
    }
}
