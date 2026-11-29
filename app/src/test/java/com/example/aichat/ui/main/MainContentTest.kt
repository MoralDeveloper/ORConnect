package com.example.aichat.ui.main

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MainContentTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val gpt = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o")
    private val claude = OpenRouterModel("anthropic/claude-sonnet-4.5", "Anthropic: Claude Sonnet 4.5")

    @Test
    fun openingTheMenuDoesNotMoveTheTitleOrSubtitle() {
        val subtitle = context.resources.getStringArray(R.array.intro_subtitles)[0]
        setMain(MainUiState(subtitleSeed = 0))

        val titleBefore = boundsOf(context.getString(R.string.app_name))
        val subtitleBefore = boundsOf(subtitle)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(titleBefore.center.y, boundsOf(context.getString(R.string.app_name)).center.y, 0.5f)
        assertEquals(subtitleBefore.center.y, boundsOf(subtitle).center.y, 0.5f)
    }

    @Test
    fun theModelButtonSaysToSelectAModelWhenNothingIsSelected() {
        setMain(MainUiState())

        composeTestRule.onNodeWithText(context.getString(R.string.select_model)).assertIsDisplayed()
    }

    @Test
    fun theModelButtonShowsTheNameOfTheSelectedModel() {
        setMain(MainUiState(selectedModels = listOf(gpt)))

        composeTestRule.onNodeWithText("GPT-4o").assertIsDisplayed()
    }

    @Test
    fun theModelButtonCountsWhenSeveralModelsAreSelected() {
        setMain(MainUiState(selectedModels = listOf(gpt, claude)))

        composeTestRule.onNodeWithText(context.getString(R.string.models_selected_count, 2)).assertIsDisplayed()
    }

    @Test
    fun tappingTheModelButtonAsksToOpenTheMenu() {
        var menuRequest: Boolean? = null
        setMain(MainUiState(), onModelMenuOpenChange = { menuRequest = it })

        composeTestRule.onNodeWithText(context.getString(R.string.select_model)).performClick()

        assertEquals(true, menuRequest)
    }

    @Test
    fun theOpenMenuListsTheSelectedModelsAndAnAddModelItem() {
        setMain(MainUiState(selectedModels = listOf(gpt), modelMenuOpen = true))

        composeTestRule.onNode(hasText("GPT-4o") and hasAnyAncestor(isPopup())).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.add_model)).assertIsDisplayed()
    }

    @Test
    fun aSelectedModelInTheMenuIsShownChecked() {
        setMain(MainUiState(selectedModels = listOf(gpt, claude), modelMenuOpen = true))

        composeTestRule.onNode(hasText("GPT-4o") and hasAnyAncestor(isPopup())).assertIsSelected()
        composeTestRule.onNode(hasText("Claude Sonnet 4.5") and hasAnyAncestor(isPopup())).assertIsSelected()
    }

    @Test
    fun theModelButtonIsNoWiderThanItsLabel() {
        setMain(MainUiState(selectedModels = listOf(gpt)))

        val button = composeTestRule.onNode(hasText("GPT-4o") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val label = composeTestRule.onNode(hasText("GPT-4o") and !hasClickAction(), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val paddingAndIconAllowance = with(composeTestRule.density) { 60.dp.toPx() }

        assertTrue(button.width - label.width <= paddingAndIconAllowance)
    }

    @Test
    fun tappingASelectedModelInTheMenuDeselectsIt() {
        var toggled: OpenRouterModel? = null
        setMain(MainUiState(selectedModels = listOf(gpt), modelMenuOpen = true), onModelToggle = { toggled = it })

        composeTestRule.onNode(hasText("GPT-4o") and hasAnyAncestor(isPopup())).performClick()

        assertEquals(gpt, toggled)
    }

    @Test
    fun theAddModelItemClosesTheMenuAndOpensTheSheet() {
        var menuRequest: Boolean? = null
        var sheetRequest: Boolean? = null
        setMain(
            MainUiState(modelMenuOpen = true),
            onAddModelsOpenChange = { sheetRequest = it },
            onModelMenuOpenChange = { menuRequest = it },
        )

        composeTestRule.onNodeWithText(context.getString(R.string.add_model)).performClick()

        assertEquals(false, menuRequest)
        assertEquals(true, sheetRequest)
    }

    @Test
    fun theModelButtonHasNoEntriesInTheMenuWhenNothingIsSelected() {
        setMain(MainUiState(modelMenuOpen = true))

        composeTestRule.onAllNodesWithText("GPT-4o").assertCountEquals(0)
        composeTestRule.onNodeWithText(context.getString(R.string.add_model)).assertIsDisplayed()
    }

    @Test
    fun theConversationReplacesTheIntroAndShowsBothSides() {
        val subtitle = context.resources.getStringArray(R.array.intro_subtitles)[0]
        setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "What is Kotlin?"),
                    ChatMessage(ChatRole.ASSISTANT, "A programming language."),
                ),
            ),
        )

        composeTestRule.onNodeWithText("What is Kotlin?").assertIsDisplayed()
        // The reply is Markdown, which is parsed in the background, so it appears a moment after the first frame.
        composeTestRule.waitUntilExactlyOneExists(hasText("A programming language."))
        composeTestRule.onNodeWithText("A programming language.").assertIsDisplayed()
        composeTestRule.onAllNodesWithText(subtitle).assertCountEquals(0)
    }

    @Test
    fun theIntroShowsBeforeAnyMessage() {
        val subtitle = context.resources.getStringArray(R.array.intro_subtitles)[0]
        setMain(MainUiState(subtitleSeed = 0))

        composeTestRule.onNodeWithText(subtitle).assertIsDisplayed()
    }

    @Test
    fun aMissingModelIsReportedInTheConversationArea() {
        setMain(MainUiState(replyError = ReplyError.NoModelSelected))

        composeTestRule.onNodeWithText(context.getString(R.string.reply_error_no_model)).assertIsDisplayed()
    }

    @Test
    fun aFailedReplyShowsOpenRouterMessage() {
        setMain(MainUiState(replyError = ReplyError.Failed("Rate limit exceeded")))

        composeTestRule.onNodeWithText(context.getString(R.string.reply_error_failed, "Rate limit exceeded"))
            .assertIsDisplayed()
    }

    @Test
    fun anInterruptedReplyIsReported() {
        setMain(
            MainUiState(
                messages = listOf(ChatMessage(ChatRole.ASSISTANT, "Par")),
                replyError = ReplyError.Interrupted,
            ),
        )

        composeTestRule.onNodeWithText("Par").assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.reply_error_interrupted)).assertIsDisplayed()
    }

    @Test
    fun anAssistantReplyDrawsItsMath() {
        val reply = "The result is\n\$\$\\frac{1}{2}\$\$"
        setMain(MainUiState(messages = listOf(ChatMessage(ChatRole.ASSISTANT, reply))))

        composeTestRule.waitUntil {
            composeTestRule.onAllNodesWithContentDescription("\\frac{1}{2}").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("The result is").assertIsDisplayed()
    }

    @Test
    fun theSendButtonIsOffWhileAReplyStreamsIn() {
        setMain(MainUiState(inputText = "Next question", replying = true))

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.send)).assertIsNotEnabled()
    }

    @Test
    fun theMenuButtonAsksToOpenTheChatHistory() {
        var chatsRequest: Boolean? = null
        setMain(MainUiState(), onChatsOpenChange = { chatsRequest = it })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.menu)).performClick()

        assertEquals(true, chatsRequest)
    }

    @Test
    fun theHeaderNewChatButtonStartsANewChat() {
        var newChatRequests = 0
        setMain(MainUiState(), onNewChat = { newChatRequests++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.new_chat)).performClick()

        assertEquals(1, newChatRequests)
    }

    @Test
    fun theHeaderNewChatButtonIsOffWhileAReplyStreamsIn() {
        setMain(MainUiState(replying = true))

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.new_chat)).assertIsNotEnabled()
    }

    private fun setMain(
        uiState: MainUiState,
        onAddModelsOpenChange: (Boolean) -> Unit = {},
        onModelMenuOpenChange: (Boolean) -> Unit = {},
        onModelToggle: (OpenRouterModel) -> Unit = {},
        onChatsOpenChange: (Boolean) -> Unit = {},
        onNewChat: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                MainContent(
                    uiState = uiState,
                    onInputChange = {},
                    onSend = {},
                    onAddModelsOpenChange = onAddModelsOpenChange,
                    onModelMenuOpenChange = onModelMenuOpenChange,
                    onModelToggle = onModelToggle,
                    onChatsOpenChange = onChatsOpenChange,
                    onNewChat = onNewChat,
                    onOpenSettings = {},
                )
            }
        }
    }

    private fun boundsOf(text: String): Rect =
        composeTestRule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
}
