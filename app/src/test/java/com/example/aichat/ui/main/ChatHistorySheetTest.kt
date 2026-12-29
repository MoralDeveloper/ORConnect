package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.chat.ChatSummary
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun searchingFiltersTitlesAndClearingRestoresTheList() {
        setSheet()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.search_chats))
            .performTextReplacement("  WEEKEND  ")
        composeTestRule.onNodeWithText(chats[1].title).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(chats[0].title).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(chats[2].title).assertCountEquals(0)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.clear_search)).performClick()
        chats.forEach { composeTestRule.onNodeWithText(it.title).assertIsDisplayed() }
    }

    @Test
    fun noMatchesShowsASeparateMessageAndClearingRecovers() {
        setSheet()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.search_chats))
            .performTextReplacement("not found")
        composeTestRule.onNodeWithText(context.getString(R.string.no_matching_chats)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(context.getString(R.string.no_chats)).assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.clear_search)).performClick()
        composeTestRule.onNodeWithText(chats[0].title).assertIsDisplayed()
    }

    @Test
    fun selectingAFilteredChatUsesItsOriginalId() {
        var selectedId: String? = null
        var dismissals = 0
        setSheet(onChatSelect = { selectedId = it }, onDismissRequest = { dismissals++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.search_chats))
            .performTextReplacement("weekend")
        composeTestRule.onNodeWithText(chats[1].title).performClick()
        composeTestRule.waitForIdle()
        assertEquals(chats[1].id, selectedId)
        assertEquals(1, dismissals)
    }

    @Test
    fun theChatsAreListedUnderTheSectionsTheyWereUpdatedIn() {
        composeTestRule.setContent {
            AIChatTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        ChatHistoryContent(
                            chats = chats,
                            searchState = rememberTextFieldState(),
                            today = ChatHistorySamples.today,
                            currentChatId = null,
                            actionsEnabled = true,
                            onNewChatClick = {},
                            onChatClick = {},
                            onChatLongClick = {},
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.chats_today)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.chats_yesterday)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.chats_last_week)).assertIsDisplayed()
    }

    @Test
    fun theSearchFieldKeepsAMinimumTouchTargetAtTheDefaultFontSize() {
        setSearchField(fontScale = 1f)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.search_chats))
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun theSearchFieldGrowsWhenTheFontSizeIsLarger() {
        var fontScale by mutableFloatStateOf(1f)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AIChatTheme {
                    Column(modifier = Modifier.fillMaxSize()) {
                        ChatHistoryContent(
                            chats = chats,
                            searchState = rememberTextFieldState(),
                            today = ChatHistorySamples.today,
                            currentChatId = null,
                            actionsEnabled = true,
                            onNewChatClick = {},
                            onChatClick = {},
                            onChatLongClick = {},
                        )
                    }
                }
            }
        }
        val searchField = composeTestRule.onNodeWithContentDescription(context.getString(R.string.search_chats))
        val defaultHeight = searchField.fetchSemanticsNode().size.height

        composeTestRule.runOnIdle { fontScale = 2f }
        composeTestRule.waitForIdle()

        assertTrue(searchField.fetchSemanticsNode().size.height > defaultHeight)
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

    @Test
    fun holdingAChatOpensItsActionsWithoutShare() {
        setSheet()

        composeTestRule.onNodeWithText(chats[1].title).performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.pin_chat)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.rename_chat)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.delete_chat)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Share conversation").assertCountEquals(0)
    }

    @Test
    fun aPinnedChatOffersUnpin() {
        setSheet(chats = chats.map { it.copy(pinned = true) })

        composeTestRule.onNodeWithText(chats[1].title).performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.unpin_chat)).assertIsDisplayed()
    }

    @Test
    fun pinningFromTheActionsSendsTheChatAndClosesThem() {
        var pinned: Pair<String, Boolean>? = null
        setSheet(onChatPinChange = { id, value -> pinned = id to value })

        composeTestRule.onNodeWithText(chats[1].title).performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(context.getString(R.string.pin_chat)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(chats[1].id to true, pinned)
        composeTestRule.onAllNodesWithText(context.getString(R.string.delete_chat)).assertCountEquals(0)
    }

    @Test
    fun deletingFromTheActionsDeletesTheChat() {
        var deletedId: String? = null
        setSheet(onChatDelete = { deletedId = it })

        composeTestRule.onNodeWithText(chats[1].title).performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(context.getString(R.string.delete_chat)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(chats[1].id, deletedId)
    }

    @Test
    fun renamingAllowsLettersAndSymbolsAndSendsTheTrimmedTitle() {
        var renamed: Pair<String, String>? = null
        val title = "Café & Kotlin: #1!"
        setSheet(onChatRename = { id, title -> renamed = id to title })

        composeTestRule.onNodeWithText(chats[1].title).performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(context.getString(R.string.rename_chat)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasSetTextAction() and hasText(chats[1].title)).performTextReplacement("  $title  ")
        composeTestRule.onNodeWithText(context.getString(R.string.save)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(chats[1].id to title, renamed)
    }

    @Test
    fun holdingAChatDoesNothingWhileAReplyStreamsIn() {
        setSheet(actionsEnabled = false)

        composeTestRule.onNodeWithText(chats[1].title).performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText(context.getString(R.string.pin_chat)).assertCountEquals(0)
    }

    private fun setSearchField(fontScale: Float) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AIChatTheme {
                    Column(modifier = Modifier.fillMaxSize()) {
                        ChatHistoryContent(
                            chats = chats,
                            searchState = rememberTextFieldState(),
                            today = ChatHistorySamples.today,
                            currentChatId = null,
                            actionsEnabled = true,
                            onNewChatClick = {},
                            onChatClick = {},
                            onChatLongClick = {},
                        )
                    }
                }
            }
        }
    }

    private fun setSheet(
        chats: List<ChatSummary> = this.chats,
        actionsEnabled: Boolean = true,
        onNewChat: () -> Unit = {},
        onChatSelect: (String) -> Unit = {},
        onChatPinChange: (String, Boolean) -> Unit = { _, _ -> },
        onChatRename: (String, String) -> Unit = { _, _ -> },
        onChatDelete: (String) -> Unit = {},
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
                    onChatPinChange = onChatPinChange,
                    onChatRename = onChatRename,
                    onChatDelete = onChatDelete,
                    onDismissRequest = onDismissRequest,
                )
            }
        }
    }
}
