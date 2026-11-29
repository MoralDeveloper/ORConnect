package com.example.aichat.ui.main

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.aichat.R
import com.example.aichat.data.chat.SavedChat
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ChatHistorySheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val chats = ChatHistorySamples.chats

    @Test
    fun theSavedChatsAreListed() {
        setSheet()

        chats.forEach { composeTestRule.onNodeWithText(it.title).assertIsDisplayed() }
    }

    @Test
    fun anEmptyHistorySaysThereAreNoChats() {
        setSheet(chats = emptyList())

        composeTestRule.onNodeWithText(context.getString(R.string.no_chats)).assertIsDisplayed()
    }

    @Test
    fun tappingAChatOpensItAndClosesTheSheet() {
        var selectedId: String? = null
        var dismissals = 0
        setSheet(onChatSelect = { selectedId = it }, onDismissRequest = { dismissals++ })

        composeTestRule.onNodeWithText(chats[1].title).performClick()
        composeTestRule.waitForIdle()

        assertEquals(chats[1].id, selectedId)
        assertEquals(1, dismissals)
    }

    @Test
    fun tappingNewChatStartsANewChatAndClosesTheSheet() {
        var newChatRequests = 0
        var dismissals = 0
        setSheet(onNewChat = { newChatRequests++ }, onDismissRequest = { dismissals++ })

        composeTestRule.onNodeWithText(context.getString(R.string.new_chat)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, newChatRequests)
        assertEquals(1, dismissals)
    }

    @Test
    fun theNewChatButtonAndTheChatsAreOffWhileAReplyStreamsIn() {
        setSheet(actionsEnabled = false)

        composeTestRule.onNodeWithText(context.getString(R.string.new_chat)).assertIsNotEnabled()
        composeTestRule.onNodeWithText(chats.first().title).assertIsNotEnabled()
    }

    private fun setSheet(
        chats: List<SavedChat> = this.chats,
        actionsEnabled: Boolean = true,
        onNewChat: () -> Unit = {},
        onChatSelect: (String) -> Unit = {},
        onDismissRequest: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                ChatHistorySheet(
                    chats = chats,
                    currentChatId = chats.firstOrNull()?.id,
                    actionsEnabled = actionsEnabled,
                    onNewChat = onNewChat,
                    onChatSelect = onChatSelect,
                    onDismissRequest = onDismissRequest,
                )
            }
        }
    }
}
