package com.example.aichat.ui.main

import android.content.Context
import com.example.aichat.data.chat.ChatInterruptedException
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import com.example.aichat.data.chat.ChatService
import com.example.aichat.data.chat.ChatStreamException
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.testSecretCipher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class MainViewModelTest {

    private val preferences = RuntimeEnvironment.getApplication()
        .getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE)
    private val settings = SettingsRepository(preferences, testSecretCipher())
    private val chatService = FakeChatService()
    private val viewModel = MainViewModel(settings, chatService)

    @Before
    fun saveKey() {
        settings.saveOpenRouterKey("sk-test")
    }

    @Test
    fun initialInputIsEmpty() {
        assertEquals("", viewModel.uiState.value.inputText)
    }

    @Test
    fun onInputChangeReplacesTheInputText() {
        viewModel.onInputChange("hello")
        assertEquals("hello", viewModel.uiState.value.inputText)

        viewModel.onInputChange("hello there")
        assertEquals("hello there", viewModel.uiState.value.inputText)
    }

    @Test
    fun clearingTheInputEmptiesIt() {
        viewModel.onInputChange("hello")
        viewModel.onInputChange("")

        assertEquals("", viewModel.uiState.value.inputText)
    }

    @Test
    fun addModelsSheetIsClosedInitially() {
        assertFalse(viewModel.uiState.value.addModelsOpen)
    }

    @Test
    fun onAddModelsOpenChangeOpensAndClosesTheSheet() {
        viewModel.onAddModelsOpenChange(true)
        assertTrue(viewModel.uiState.value.addModelsOpen)

        viewModel.onAddModelsOpenChange(false)
        assertFalse(viewModel.uiState.value.addModelsOpen)
    }

    @Test
    fun theModelMenuIsClosedInitiallyAndOpensAndCloses() {
        assertFalse(viewModel.uiState.value.modelMenuOpen)

        viewModel.onModelMenuOpenChange(true)
        assertTrue(viewModel.uiState.value.modelMenuOpen)

        viewModel.onModelMenuOpenChange(false)
        assertFalse(viewModel.uiState.value.modelMenuOpen)
    }

    @Test
    fun noModelIsSelectedInitially() {
        assertEquals(emptyList<OpenRouterModel>(), viewModel.uiState.value.selectedModels)
    }

    @Test
    fun togglingAModelSelectsIt() {
        viewModel.onModelToggle(GPT)

        assertEquals(listOf(GPT), viewModel.uiState.value.selectedModels)
    }

    @Test
    fun togglingASelectedModelDeselectsIt() {
        viewModel.onModelToggle(GPT)
        viewModel.onModelToggle(GPT)

        assertEquals(emptyList<OpenRouterModel>(), viewModel.uiState.value.selectedModels)
    }

    @Test
    fun selectedModelsKeepTheOrderTheyWerePicked() {
        viewModel.onModelToggle(CLAUDE)
        viewModel.onModelToggle(GPT)

        assertEquals(listOf(CLAUDE, GPT), viewModel.uiState.value.selectedModels)
    }

    @Test
    fun selectedModelsAreSavedForTheNextLaunch() {
        viewModel.onModelToggle(GPT)
        viewModel.onModelToggle(CLAUDE)

        val nextLaunch = MainViewModel(SettingsRepository(preferences, testSecretCipher()), chatService)

        assertEquals(listOf(GPT, CLAUDE), nextLaunch.uiState.value.selectedModels)
    }

    @Test
    fun subtitleSeedIsPickedWhenTheViewModelIsCreated() {
        val seededViewModel = MainViewModel(settings, chatService, Random(42))

        assertEquals(Random(42).nextInt(), seededViewModel.uiState.value.subtitleSeed)
    }

    @Test
    fun inputChangesKeepTheSubtitleSeed() {
        val seededViewModel = MainViewModel(settings, chatService, Random(42))
        val seed = seededViewModel.uiState.value.subtitleSeed

        seededViewModel.onInputChange("hello")

        assertEquals(seed, seededViewModel.uiState.value.subtitleSeed)
    }

    @Test
    fun sendingAddsTheUserMessageAndStreamsTheReplyIntoTheConversation() {
        viewModel.onModelToggle(GPT)
        chatService.reply = flowOf("Hel", "lo")

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Hello")), state.messages)
        assertEquals("", state.inputText)
        assertFalse(state.replying)
        assertNull(state.replyError)
    }

    @Test
    fun theRequestGoesToTheFirstSelectedModelWithTheSavedKey() {
        viewModel.onModelToggle(CLAUDE)
        viewModel.onModelToggle(GPT)

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val request = chatService.requests.single()
        assertEquals("sk-test", request.apiKey)
        assertEquals(CLAUDE.id, request.model)
        assertEquals(listOf(USER_HI), request.messages)
    }

    @Test
    fun aFollowUpSendsTheWholeConversationSoFar() {
        viewModel.onModelToggle(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        viewModel.onInputChange("More")
        viewModel.onSend()

        assertEquals(
            listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Hello"), ChatMessage(ChatRole.USER, "More")),
            chatService.requests.last().messages,
        )
    }

    @Test
    fun blankInputIsNotSent() {
        viewModel.onModelToggle(GPT)

        viewModel.onInputChange("   ")
        viewModel.onSend()

        assertTrue(chatService.requests.isEmpty())
        assertTrue(viewModel.uiState.value.messages.isEmpty())
    }

    @Test
    fun sendingWithoutAModelKeepsTheTextAndSaysSo() {
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.NoModelSelected, state.replyError)
        assertEquals("Hi", state.inputText)
        assertTrue(state.messages.isEmpty())
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun sendingWithoutASavedKeyKeepsTheTextAndSaysSo() {
        settings.saveOpenRouterKey("")
        viewModel.onModelToggle(GPT)

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.MissingApiKey, state.replyError)
        assertEquals("Hi", state.inputText)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun anInterruptedReplyKeepsTheTextReceivedAndSaysSo() {
        viewModel.onModelToggle(GPT)
        chatService.reply = flow {
            emit("Par")
            throw ChatInterruptedException()
        }

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Par")), state.messages)
        assertEquals(ReplyError.Interrupted, state.replyError)
        assertFalse(state.replying)
    }

    @Test
    fun aFailedReplyReportsTheMessageAndLeavesNoEmptyReply() {
        viewModel.onModelToggle(GPT)
        chatService.reply = flow { throw ChatStreamException("Rate limit exceeded") }

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(listOf(USER_HI), state.messages)
        assertEquals(ReplyError.Failed("Rate limit exceeded"), state.replyError)
        assertFalse(state.replying)
    }

    @Test
    fun aReplyWithNoTextLeavesNoEmptyMessage() {
        viewModel.onModelToggle(GPT)
        chatService.reply = flowOf()

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertEquals(listOf(USER_HI), viewModel.uiState.value.messages)
        assertNull(viewModel.uiState.value.replyError)
    }

    @Test
    fun sendingIsIgnoredWhileAReplyIsStreaming() {
        viewModel.onModelToggle(GPT)
        chatService.reply = flow {
            emit("Partial")
            awaitCancellation()
        }
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        assertTrue(viewModel.uiState.value.replying)

        viewModel.onInputChange("Second")
        viewModel.onSend()

        assertEquals(1, chatService.requests.size)
        assertEquals("Second", viewModel.uiState.value.inputText)
    }

    private class FakeChatService : ChatService {
        var reply: Flow<String> = flowOf("Hello")
        val requests = mutableListOf<Request>()

        override fun streamReply(apiKey: String, model: String, messages: List<ChatMessage>): Flow<String> {
            requests += Request(apiKey, model, messages)
            return reply
        }

        data class Request(val apiKey: String, val model: String, val messages: List<ChatMessage>)
    }

    private companion object {
        val GPT = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o")
        val CLAUDE = OpenRouterModel("anthropic/claude-sonnet-4.5", "Anthropic: Claude Sonnet 4.5")
        val USER_HI = ChatMessage(ChatRole.USER, "Hi")
    }
}
