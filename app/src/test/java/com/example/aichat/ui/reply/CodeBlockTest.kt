package com.example.aichat.ui.reply

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CodeBlockTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun aFencedBlockShowsItsLanguageAndCopiesItsCode() {
        composeTestRule.setContent {
            AIChatTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    AssistantReply(
                        text = "```kotlin\nval x = 1\n```",
                        style = TextStyle(fontSize = 16.sp),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier,
                    )
                }
            }
        }

        composeTestRule.waitUntilExactlyOneExists(hasText("KOTLIN"))
        composeTestRule.onNodeWithText("KOTLIN").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.copy_code)).performClick()
        composeTestRule.waitForIdle()

        val clipboard = context.getSystemService(ClipboardManager::class.java)
        assertEquals("val x = 1", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }
}
