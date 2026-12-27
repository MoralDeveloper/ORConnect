package com.example.aichat.ui.navigation

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.aichat.R
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatHistoryRepository
import com.example.aichat.data.chat.OpenRouterChatService
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.ui.theme.AIChatTheme
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class AppNavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theSettingsButtonOpensSettingsAndBackReturnsToTheMainScreen() {
        setNavigation()
        val keyLabel = context.getString(R.string.settings_openrouter_key)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.settings)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(keyLabel).assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithText(keyLabel).fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.settings)).assertIsDisplayed()
    }

    @Test
    fun changingScreensHidesTheKeyboard() {
        val keyboard = FakeKeyboardController()
        setNavigation(keyboard)

        composeTestRule.onNode(hasSetTextAction()).performClick()
        assertEquals(0, keyboard.hides)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.settings)).performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, keyboard.hides)

        composeTestRule.onNode(hasSetTextAction()).performClick()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, keyboard.hides)
    }

    private fun setNavigation(keyboard: SoftwareKeyboardController = FakeKeyboardController()) {
        val preferences = context.getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE)
        val repository = SettingsRepository(preferences)
        val attachments = ChatAttachments(File(context.filesDir, "attachments"))
        composeTestRule.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                AIChatTheme {
                    AppNavigation(
                        settingsRepository = repository,
                        modelsRepository = ModelsRepository(repository),
                        chatService = OpenRouterChatService(client = OkHttpClient(), attachments = attachments),
                        chatHistoryRepository = ChatHistoryRepository(File(context.filesDir, "chats"), attachments),
                        chatAttachments = attachments,
                    )
                }
            }
        }
    }

    private class FakeKeyboardController : SoftwareKeyboardController {
        var hides = 0
            private set

        override fun show() = Unit

        override fun hide() {
            hides++
        }
    }
}
