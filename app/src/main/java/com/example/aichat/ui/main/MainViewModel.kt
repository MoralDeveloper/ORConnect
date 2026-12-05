package com.example.aichat.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.aichat.data.chat.ChatHistoryRepository
import com.example.aichat.data.chat.ChatInterruptedException
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import com.example.aichat.data.chat.ChatService
import com.example.aichat.data.chat.SavedChat
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.settings.DefaultWebSearchEngine
import com.example.aichat.data.settings.DefaultWebSearchMaxResults
import com.example.aichat.data.settings.MaxWebSearchResults
import com.example.aichat.data.settings.MinWebSearchResults
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.WebSearchEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.util.UUID
import kotlin.random.Random

/** Why a send did not produce a complete reply. The screen words each case. */
sealed interface ReplyError {
    /** Nothing is selected, so there is no model to ask. The typed text is kept. */
    data object NoModelSelected : ReplyError

    /** No OpenRouter key is saved. The typed text is kept. */
    data object MissingApiKey : ReplyError

    /** The connection ended before the reply was complete. The text received so far is kept. */
    data object Interrupted : ReplyError

    /** OpenRouter rejected the request or reported an error. [detail] is its message. */
    data class Failed(val detail: String) : ReplyError
}

data class MainUiState(
    /** Text typed into the input bar. */
    val inputText: String = "",
    /**
     * Random value picked when the ViewModel is created, so each app launch shows a different subtitle. The
     * screen maps it onto the localized subtitle list, which keeps the choice stable across recompositions.
     */
    val subtitleSeed: Int = 0,
    /** Whether the add models side sheet is open, opened from the "Add model" item in the header dropdown. */
    val addModelsOpen: Boolean = false,
    /** Whether the chat history side sheet is open, opened from the menu button. */
    val chatsOpen: Boolean = false,
    /** Whether the chat settings side sheet is open, opened from the "Chat settings" item in the input bar menu. */
    val chatSettingsOpen: Boolean = false,
    /** Whether web search is on. It is saved, so it stays on or off after the app restarts. */
    val webSearchEnabled: Boolean = false,
    /** The engine web search runs with. It is saved, like whether web search is on. */
    val webSearchEngine: WebSearchEngine = DefaultWebSearchEngine,
    /** How many results each web search asks for. It is saved, like the engine. */
    val webSearchMaxResults: Int = DefaultWebSearchMaxResults,
    /** Whether the web search settings dialog is open. The arrow on the Web Search row opens it. */
    val webSearchSettingsOpen: Boolean = false,
    /**
     * Ids of the models whose provider endpoints run web search natively. The dialog checks the first selected model
     * when it opens, and the Native engine is offered only for such a model.
     */
    val nativeWebSearchModelIds: Set<String> = emptySet(),
    /** Saved chats, most recently updated first. */
    val chats: List<SavedChat> = emptyList(),
    /** The saved chat the conversation belongs to. It is null until the first message of a new chat is sent. */
    val currentChatId: String? = null,
    /** Models the user selected, in the order they were picked. The first one answers chat messages. */
    val selectedModels: List<OpenRouterModel> = emptyList(),
    /** Whether the model dropdown under the header is open. */
    val modelMenuOpen: Boolean = false,
    /** The conversation, oldest first. While a reply streams in, the last message is the reply so far. */
    val messages: List<ChatMessage> = emptyList(),
    /** Whether a reply is streaming in. Sending is turned off until it finishes. */
    val replying: Boolean = false,
    /** The problem with the last send, or null when it worked or none was made yet. */
    val replyError: ReplyError? = null,
) {
    /** True when the first selected model, which answers chat messages, runs web search natively. */
    val nativeWebSearchAvailable: Boolean
        get() = selectedModels.firstOrNull()?.let { it.id in nativeWebSearchModelIds } == true
}

/** Longest chat title in characters, before it is cut short with an ellipsis. */
private const val MaxTitleLength = 60

class MainViewModel(
    private val settingsRepository: SettingsRepository,
    private val chatService: ChatService,
    private val chatHistoryRepository: ChatHistoryRepository,
    private val modelsRepository: ModelsRepository,
    random: Random = Random.Default,
    // Loads and saves run here. One thread runs them in the order they were started, so a save never overtakes
    // an earlier one.
    private val storageDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        MainUiState(
            subtitleSeed = random.nextInt(),
            selectedModels = settingsRepository.loadSelectedModels(),
            webSearchEnabled = settingsRepository.loadWebSearchEnabled(),
            webSearchEngine = settingsRepository.loadWebSearchEngine(),
            webSearchMaxResults = settingsRepository.loadWebSearchMaxResults(),
        ),
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val chats = withContext(storageDispatcher) { chatHistoryRepository.loadChats() }
            _uiState.update { it.copy(chats = chats) }
        }
        viewModelScope.launch { refreshSelectedModelsWithoutParameters() }
    }

    /**
     * Selections saved before the catalog's `supported_parameters` were read have none, so their
     * [OpenRouterModel.supportsTools] is false. When any selection is like that, the catalog is read and each
     * selection is replaced by its current entry. A selection missing from the catalog, or a catalog that cannot be
     * read, is kept as it was saved.
     */
    private suspend fun refreshSelectedModelsWithoutParameters() {
        if (_uiState.value.selectedModels.none { it.supportedParameters.isEmpty() }) return
        val catalog = try {
            withContext(storageDispatcher) { modelsRepository.loadModels() }
        } catch (error: IOException) {
            return
        } catch (error: SerializationException) {
            return
        }
        _uiState.update { state ->
            state.copy(
                selectedModels = state.selectedModels.map { saved -> catalog.firstOrNull { it.id == saved.id } ?: saved },
            )
        }
        settingsRepository.saveSelectedModels(_uiState.value.selectedModels)
    }

    fun onInputChange(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    /**
     * Sends the typed text as a user message and streams the reply from the first selected model. Blank text, and
     * sends while a reply is streaming in, are ignored. If nothing is selected or no key is saved, the text stays
     * in the input and [MainUiState.replyError] says why. The chat is saved once the user message is sent and again
     * when the reply ends, so a reply that stops early keeps the text received so far.
     */
    fun onSend() {
        val state = _uiState.value
        val text = state.inputText.trim()
        if (text.isEmpty() || state.replying) return

        val model = state.selectedModels.firstOrNull()
        val apiKey = settingsRepository.loadOpenRouterKey()
        if (model == null || apiKey.isBlank()) {
            val problem = if (model == null) ReplyError.NoModelSelected else ReplyError.MissingApiKey
            _uiState.update { it.copy(replyError = problem) }
            return
        }

        val chatId = state.currentChatId ?: UUID.randomUUID().toString()
        val history = state.messages + ChatMessage(ChatRole.USER, text)
        _uiState.update {
            it.copy(
                inputText = "",
                messages = history + ChatMessage(ChatRole.ASSISTANT, ""),
                currentChatId = chatId,
                replying = true,
                replyError = null,
            )
        }
        viewModelScope.launch {
            saveChat(chatId, history)
            streamReply(apiKey, model.id, model.supportsTools, state, history)
            saveChat(chatId, _uiState.value.messages)
        }
    }

    /** Streams the reply into the last message. A failure keeps the text received before it. */
    private suspend fun streamReply(
        apiKey: String,
        modelId: String,
        supportsTools: Boolean,
        settings: MainUiState,
        history: List<ChatMessage>,
    ) {
        val reply = StringBuilder()
        var problem: ReplyError? = null
        try {
            chatService.streamReply(
                apiKey = apiKey,
                model = modelId,
                messages = history,
                supportsTools = supportsTools,
                webSearch = settings.webSearchEnabled,
                webSearchEngine = settings.webSearchEngine,
                webSearchMaxResults = settings.webSearchMaxResults,
            ).collect { fragment ->
                reply.append(fragment)
                _uiState.update { state ->
                    val messages = state.messages.dropLast(1) + ChatMessage(ChatRole.ASSISTANT, reply.toString())
                    state.copy(messages = messages)
                }
            }
        } catch (interrupted: ChatInterruptedException) {
            problem = ReplyError.Interrupted
        } catch (failure: IOException) {
            problem = ReplyError.Failed(failure.message ?: failure.toString())
        }
        _uiState.update { state ->
            // A reply that failed before any text arrived leaves no empty message behind.
            val messages = if (reply.isEmpty()) state.messages.dropLast(1) else state.messages
            state.copy(messages = messages, replying = false, replyError = problem)
        }
    }

    /**
     * Saves [messages] as chat [chatId] and moves it to the top of the chat list. A chat that cannot be written
     * stays in the conversation, but it is not listed in the chat history.
     */
    private suspend fun saveChat(chatId: String, messages: List<ChatMessage>) {
        val chat = SavedChat(id = chatId, title = chatTitle(messages), messages = messages)
        val chats = try {
            withContext(storageDispatcher) { chatHistoryRepository.saveChat(chat) }
        } catch (failure: IOException) {
            return
        }
        _uiState.update { it.copy(chats = chats) }
    }

    fun onAddModelsOpenChange(open: Boolean) {
        _uiState.update { it.copy(addModelsOpen = open) }
    }

    fun onModelMenuOpenChange(open: Boolean) {
        _uiState.update { it.copy(modelMenuOpen = open) }
    }

    fun onChatsOpenChange(open: Boolean) {
        _uiState.update { it.copy(chatsOpen = open) }
    }

    fun onChatSettingsOpenChange(open: Boolean) {
        _uiState.update { it.copy(chatSettingsOpen = open) }
    }

    fun onWebSearchChange(enabled: Boolean) {
        settingsRepository.saveWebSearchEnabled(enabled)
        _uiState.update { it.copy(webSearchEnabled = enabled) }
    }

    fun onWebSearchSettingsOpenChange(open: Boolean) {
        _uiState.update { it.copy(webSearchSettingsOpen = open) }
        if (open) checkNativeWebSearch()
    }

    /**
     * Asks OpenRouter whether the first selected model, which answers chat messages, runs web search natively. A
     * failed or unreadable answer counts as no, so the Native engine is not offered.
     */
    private fun checkNativeWebSearch() {
        val modelId = _uiState.value.selectedModels.firstOrNull()?.id ?: return
        viewModelScope.launch {
            val supported = try {
                modelsRepository.supportsNativeWebSearch(modelId)
            } catch (error: IOException) {
                false
            } catch (error: SerializationException) {
                false
            }
            _uiState.update { state ->
                val ids = if (supported) state.nativeWebSearchModelIds + modelId else state.nativeWebSearchModelIds - modelId
                state.copy(nativeWebSearchModelIds = ids)
            }
        }
    }

    fun onWebSearchEngineChange(engine: WebSearchEngine) {
        settingsRepository.saveWebSearchEngine(engine)
        _uiState.update { it.copy(webSearchEngine = engine) }
    }

    /**
     * Saves [count] as the number of results per search. A count outside the allowed range is ignored, so the
     * saved value always stays valid.
     */
    fun onWebSearchMaxResultsChange(count: Int) {
        if (count !in MinWebSearchResults..MaxWebSearchResults) return
        settingsRepository.saveWebSearchMaxResults(count)
        _uiState.update { it.copy(webSearchMaxResults = count) }
    }

    /**
     * Starts an empty chat. Its messages are saved the first time it is sent. Ignored while a reply is streaming in,
     * because that reply would otherwise land in the new chat.
     */
    fun onNewChat() {
        if (_uiState.value.replying) return
        _uiState.update { it.copy(messages = emptyList(), currentChatId = null, replyError = null) }
    }

    /** Opens the saved chat [chatId] in the conversation. Ignored while a reply is streaming in. */
    fun onChatSelect(chatId: String) {
        val state = _uiState.value
        if (state.replying) return
        val chat = state.chats.firstOrNull { it.id == chatId } ?: return
        _uiState.update { it.copy(messages = chat.messages, currentChatId = chat.id, replyError = null) }
    }

    /** Selects [model], or deselects it when it is already selected. New selections go to the end of the list. */
    fun onModelToggle(model: OpenRouterModel) {
        val current = _uiState.value.selectedModels
        val updated = if (current.any { it.id == model.id }) {
            current.filterNot { it.id == model.id }
        } else {
            current + model
        }
        settingsRepository.saveSelectedModels(updated)
        _uiState.update { it.copy(selectedModels = updated) }
    }
}

/** The first message the user sent, on one line and cut to [MaxTitleLength] characters. */
internal fun chatTitle(messages: List<ChatMessage>): String {
    val firstMessage = messages.firstOrNull { it.role == ChatRole.USER }?.content.orEmpty()
    val oneLine = firstMessage.trim().replace(Regex("\\s+"), " ")
    return if (oneLine.length <= MaxTitleLength) {
        oneLine
    } else {
        oneLine.take(MaxTitleLength - 1).trimEnd() + "…"
    }
}
