package com.example.aichat.ui.main

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.aichat.data.audio.AacAudioRecorder
import com.example.aichat.data.audio.AudioGenerationService
import com.example.aichat.data.audio.AudioInput
import com.example.aichat.data.audio.AudioRecorder
import com.example.aichat.data.audio.AudioSpeechRequest
import com.example.aichat.data.audio.AudioTranscriptionRequest
import com.example.aichat.data.audio.AudioTranscriptionService
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatHistoryRepository
import com.example.aichat.data.chat.ChatInterruptedException
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import com.example.aichat.data.chat.ChatService
import com.example.aichat.data.chat.ChatSummary
import com.example.aichat.data.chat.JpegPreviewLabel
import com.example.aichat.data.chat.MediaKind
import com.example.aichat.data.chat.MediaRead
import com.example.aichat.data.chat.PictureSize
import com.example.aichat.data.chat.SavedChat
import com.example.aichat.data.chat.mediaKindOf
import com.example.aichat.data.chat.shortTitle
import com.example.aichat.data.image.ImageGenerationRequest
import com.example.aichat.data.image.ImageGenerationService
import com.example.aichat.data.models.EndpointImageParameterNames
import com.example.aichat.data.models.ModelProvider
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.settings.DefaultFileParserEngine
import com.example.aichat.data.settings.DefaultWebFetchEngine
import com.example.aichat.data.settings.DefaultWebFetchMaxContentTokens
import com.example.aichat.data.settings.DefaultWebFetchMaxUses
import com.example.aichat.data.settings.DefaultWebSearchContextSize
import com.example.aichat.data.settings.DefaultWebSearchEngine
import com.example.aichat.data.settings.DefaultWebSearchMaxResults
import com.example.aichat.data.settings.DefaultWebSearchMaxSearches
import com.example.aichat.data.settings.DefaultWebSearchMode
import com.example.aichat.data.settings.DefaultWebSearchTotalResultsLimit
import com.example.aichat.data.settings.FileParserEngine
import com.example.aichat.data.settings.MaxWebSearchResults
import com.example.aichat.data.settings.MinWebSearchMaxSearches
import com.example.aichat.data.settings.MinWebSearchResults
import com.example.aichat.data.settings.MinWebSearchTotalResultsLimit
import com.example.aichat.data.settings.ModelAudioSettings
import com.example.aichat.data.settings.ModelImageSettings
import com.example.aichat.data.settings.ModelReasoningSettings
import com.example.aichat.data.settings.ModelSamplingSettings
import com.example.aichat.data.settings.ModelVideoSettings
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.WebFetchEngine
import com.example.aichat.data.settings.WebSearchContextSize
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.data.settings.WebSearchMode
import com.example.aichat.data.settings.WebSearchModeCatalog
import com.example.aichat.data.video.VideoGenerationService
import com.example.aichat.ui.audio.AudioGenerationError
import com.example.aichat.ui.audio.AudioRequestValidationException
import com.example.aichat.ui.audio.buildAudioSpeechRequest
import com.example.aichat.ui.audio.buildAudioTranscriptionRequest
import com.example.aichat.ui.audio.filterCompatibleAudioParameters
import com.example.aichat.ui.components.pictureSize
import com.example.aichat.ui.image.ImageGenerationError
import com.example.aichat.ui.image.ImageRequestValidationException
import com.example.aichat.ui.image.buildImageGenerationRequest
import com.example.aichat.ui.image.filterCompatibleImageParameters
import com.example.aichat.ui.reply.GeneratedImage
import com.example.aichat.ui.reply.asBlock
import com.example.aichat.ui.reply.generatedImageOfBlock
import com.example.aichat.ui.reply.mimeType
import com.example.aichat.ui.reply.prewarmGeneratedImage
import com.example.aichat.ui.video.VideoGenerationError
import com.example.aichat.ui.video.VideoGenerationOwner
import com.example.aichat.ui.video.VideoGenerationRunner
import com.example.aichat.ui.video.VideoGenerationRunnerState
import com.example.aichat.ui.video.VideoRequestValidationException
import com.example.aichat.ui.video.buildVideoGenerationRequest
import com.example.aichat.ui.video.filterCompatibleVideoParameters
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.random.Random

/** Why a send did not produce a complete reply. The screen words each case. */
sealed interface ReplyError {
    /** Nothing is selected, so there is no model to ask. The typed text is kept. */
    data object NoModelSelected : ReplyError

    /** No OpenRouter key is saved. The typed text is kept. */
    data object MissingApiKey : ReplyError

    data object NoMicrophoneModelSelected : ReplyError

    data object MicrophonePermissionDenied : ReplyError

    data object MicrophoneCaptureFailed : ReplyError

    data object EmptyTranscription : ReplyError

    data object RecordingTooLong : ReplyError

    data class TranscriptionFailed(val detail: String) : ReplyError

    /** The connection ended before the reply was complete. The text received so far is kept. */
    data object Interrupted : ReplyError

    /** OpenRouter rejected the request or reported an error. [detail] is its message. */
    data class Failed(val detail: String) : ReplyError

    /** The selected model cannot read images. The text and the picked items are kept. */
    data object ImagesNotSupported : ReplyError

    /** The selected model cannot read videos. The text and the picked items are kept. */
    data object VideosNotSupported : ReplyError

    /** A picked video is larger than [MaxVideoMegabytes]. The text and the picked items are kept. */
    data object VideoTooLarge : ReplyError

    /** The selected model cannot read audio. The text and the picked items are kept. */
    data object AudioNotSupported : ReplyError

    /** A picked audio file is larger than [MaxAudioMegabytes]. The text and the picked items are kept. */
    data object AudioTooLarge : ReplyError

    /** The selected model cannot read documents. The text and the picked items are kept. */
    data object FilesNotSupported : ReplyError

    /** A picked document is larger than [MaxFileMegabytes]. The text and the picked items are kept. */
    data object FileTooLarge : ReplyError

    /**
     * A picked item is not a supported picture, video, audio file, or document, or cannot be read. The text and the picked
     * items are kept.
     */
    data object UnreadableImage : ReplyError

    data object VideoMediaNotSupported : ReplyError

    data object VideoGenerationUnavailable : ReplyError

    data object ImageMediaNotSupported : ReplyError

    data object ImageGenerationUnavailable : ReplyError

    data object SpeechMediaNotSupported : ReplyError

    data object TranscriptionMediaNotSupported : ReplyError

    data object AudioGenerationUnavailable : ReplyError

    data object AudioModelNotSupported : ReplyError

    data object ChatSaveFailed : ReplyError

    data class VideoGeneration(val error: VideoGenerationError) : ReplyError

    data class ImageGeneration(val error: ImageGenerationError) : ReplyError

    data class AudioGeneration(val error: AudioGenerationError) : ReplyError
}

data class MainUiState(
    /** Text typed into the input bar. */
    val inputText: String = "",
    val voiceInput: VoiceInputUiState = VoiceInputUiState(),
    /** Images and videos picked from the Gallery item of the plus menu, in the order they were picked. */
    val pickedMedia: List<Uri> = emptyList(),
    val editingMessageIndex: Int? = null,
    /**
     * Random value picked when the ViewModel is created, so each app launch shows a different subtitle. The
     * screen maps it onto the localized subtitle list, which keeps the choice stable across recompositions.
     */
    val subtitleSeed: Int = 0,
    /** Whether the add model side sheet is open, opened from the "Add model" item in the header dropdown. */
    val addModelOpen: Boolean = false,
    /** Whether the chat history side sheet is open, opened from the menu button. */
    val chatsOpen: Boolean = false,
    /** Whether the chat settings side sheet is open, opened from the "Chat settings" item in the input bar menu. */
    val chatSettingsOpen: Boolean = false,
    /** Whether the model settings side sheet is open, opened from the "Model Settings" item in the input bar menu. */
    val modelSettingsOpen: Boolean = false,
    /** Whether requests are limited to providers with zero data retention. It is saved, so it stays after the app restarts. */
    val zeroDataRetentionEnabled: Boolean = false,
    /** Whether replies stream in as they are written. It is saved, so it stays after the app restarts. */
    val streamingEnabled: Boolean = true,
    /**
     * Whether the model reasons before it answers. It is saved for each model, so the selected model keeps the setting
     * it was last used with.
     */
    val reasoningEnabled: Boolean = false,
    /**
     * The reasoning effort the user picked for the selected model. It is saved for each model, and is used only when
     * the model accepts it.
     */
    val reasoningEffort: String? = null,
    /**
     * The sampling settings of the selected model. They are saved for each model, and only the parameters the model
     * lists in [samplingParameters] are shown in the model settings sheet.
     */
    val sampling: ModelSamplingSettings = ModelSamplingSettings(),
    val videoParameterValues: Map<String, String> = emptyMap(),
    val imageParameterValues: Map<String, String> = emptyMap(),
    val audioParameterValues: Map<String, String> = emptyMap(),
    val videoGeneration: VideoGenerationRunnerState? = null,
    /**
     * The providers that serve the selected model, from its endpoints on OpenRouter. The provider menu lists them, and
     * it is empty until they are loaded.
     */
    val modelProviders: List<ModelProvider> = emptyList(),
    /**
     * The tag of the provider picked for the selected model, or null to let OpenRouter choose. It is saved for each
     * model.
     */
    val providerTag: String? = null,
    /** The engine that reads PDFs in requests. It is saved, so it stays after the app restarts. */
    val fileParserEngine: FileParserEngine = DefaultFileParserEngine,
    /** Whether web search is on. It is saved, so it stays on or off after the app restarts. */
    val webSearchEnabled: Boolean = false,
    /** The engine web search runs with. It is saved, like whether web search is on. */
    val webSearchEngine: WebSearchEngine = DefaultWebSearchEngine,
    val webSearchMode: WebSearchMode = DefaultWebSearchMode,
    val webSearchModeCatalog: WebSearchModeCatalog = WebSearchModeCatalog.Fallback,
    val webSearchContextSize: WebSearchContextSize = DefaultWebSearchContextSize,
    val webSearchMaxSearches: Int = DefaultWebSearchMaxSearches,
    /** How many results each web search asks for. It is saved, like the engine. */
    val webSearchMaxResults: Int = DefaultWebSearchMaxResults,
    val webSearchTotalResultsLimit: Int = DefaultWebSearchTotalResultsLimit,
    /** Whether the web search settings dialog is open. The arrow on the Web Search row opens it. */
    val webSearchSettingsOpen: Boolean = false,
    /** Whether the shell server tool is on. It is saved, so it stays on or off after the app restarts. */
    val shellEnabled: Boolean = false,
    val chatMemory: Int? = null,
    /** Whether the date and time server tool is on. It is saved, so it stays on or off after the app restarts. */
    val datetimeEnabled: Boolean = false,
    /** The time zone the date and time tool uses, or null for the device's zone. It is saved, like whether the tool is on. */
    val dateTimeZone: String? = null,
    /** Whether the time zone dialog is open. The arrow on the Date and time row opens it. */
    val dateTimeSettingsOpen: Boolean = false,
    /**
     * Ids of the models whose provider endpoints run web search natively. The dialog checks the selected model when
     * it opens, and the Native engine is offered only for such a model.
     */
    val nativeWebSearchModelIds: Set<String> = emptySet(),
    /** Whether web fetch is on. It is saved, so it stays on or off after the app restarts. */
    val webFetchEnabled: Boolean = false,
    /** The engine web fetch runs with. It is saved, like whether web fetch is on. */
    val webFetchEngine: WebFetchEngine = DefaultWebFetchEngine,
    /** How many fetches one request may make. It is saved, like the engine. */
    val webFetchMaxUses: Int = DefaultWebFetchMaxUses,
    /** The longest content one fetch returns, in approximate tokens. It is saved, like the engine. */
    val webFetchMaxContentTokens: Int = DefaultWebFetchMaxContentTokens,
    /** Whether the web fetch settings dialog is open. The arrow on the Web Fetch row opens it. */
    val webFetchSettingsOpen: Boolean = false,
    /**
     * Ids of the models whose provider endpoints run web fetch natively. The dialog checks the selected model when it
     * opens, and the Native engine is offered only for such a model.
     */
    val nativeWebFetchModelIds: Set<String> = emptySet(),
    /** Saved chats, most recently updated first. */
    val chats: List<ChatSummary> = emptyList(),
    /** The saved chat the conversation belongs to. It is null until the first message of a new chat is sent. */
    val currentChatId: String? = null,
    /** The model the user selected. It answers chat messages. Null when no model is selected. */
    val selectedModel: OpenRouterModel? = null,
    /** Whether the model dropdown under the header is open. */
    val modelMenuOpen: Boolean = false,
    /** The conversation, oldest first. While a reply streams in, the last message is the reply so far. */
    val messages: List<ChatMessage> = emptyList(),
    /** Whether a reply is streaming in. Sending is turned off until it finishes. */
    val replying: Boolean = false,
    /** The problem with the last send, or null when it worked or none was made yet. */
    val replyError: ReplyError? = null,
) {
    /** True when the selected model runs web search natively. */
    val nativeWebSearchAvailable: Boolean
        get() = selectedModel?.let { it.id in nativeWebSearchModelIds } == true

    /** True when the selected model runs web fetch natively. */
    val nativeWebFetchAvailable: Boolean
        get() = selectedModel?.let { it.id in nativeWebFetchModelIds } == true

    /** True when the selected model reasons on every request, so the reasoning setting cannot turn it off. */
    val reasoningMandatory: Boolean
        get() = selectedModel?.reasoningMandatory == true

    /** The efforts the selected model accepts, highest first. Empty when it does not list reasoning. */
    val reasoningEffortOptions: List<String>
        get() = selectedModel?.reasoningEfforts.orEmpty()

    /** The effort requests use for the selected model: the picked one when it accepts it, else its default. */
    val activeReasoningEffort: String?
        get() = selectedModel?.reasoningEffortFor(reasoningEffort)

    /** The sampling parameters the selected model lists, such as `temperature`. Empty when no model is selected. */
    val samplingParameters: List<String>
        get() = selectedModel?.supportedParameters.orEmpty()

    /** The provider requests are sent to: the picked one when the selected model still lists it, else null. */
    val activeModelProvider: ModelProvider?
        get() = modelProviders.firstOrNull { it.tag == providerTag }

    val webSearchModeOptions: List<WebSearchMode>
        get() = webSearchModeCatalog.modesFor(webSearchEngine)

    val activeWebSearchMode: WebSearchMode?
        get() = webSearchModeCatalog.resolveMode(webSearchEngine, webSearchMode)

    /** The engines the file parser menu offers. Native is offered only for a model that accepts files. */
    val fileParserEngineOptions: List<FileParserEngine>
        get() = FileParserEngine.entries.filter {
            it != FileParserEngine.Native || selectedModel?.supportsFileInput == true
        }

    /** The engine requests use: the picked one when the selected model offers it, else [DefaultFileParserEngine]. */
    val activeFileParserEngine: FileParserEngine
        get() = fileParserEngine.takeIf { it in fileParserEngineOptions } ?: DefaultFileParserEngine
}

/**
 * A picked item saved as a file of the chat: the reference of its file, the reference of its video preview, its size
 * in pixels when it could be decoded, and the file name of an audio file or a document. A picture's size is the
 * picture's; a video's is the size of its preview.
 */
private class StoredMedia(
    val kind: MediaKind,
    val reference: String,
    val preview: String?,
    val size: PictureSize?,
    val name: String?,
)

/** A picked item that is written to its files, with the references of the files. */
private class SavedMedia(val read: MediaRead.Ready, val reference: String, val previewReference: String?)

private data class VideoTransfer(
    val messages: List<ChatMessage>,
    val chats: List<ChatSummary>,
    val replacedReferences: List<String>,
)


class MainViewModel(
    private val settingsRepository: SettingsRepository,
    private val chatService: ChatService,
    private val chatHistoryRepository: ChatHistoryRepository,
    private val modelsRepository: ModelsRepository,
    // Reads a picked item as bytes that can be sent, or says why it cannot be.
    private val readMedia: (Uri) -> MediaRead,
    // Keeps the files of the pictures, videos, audio files, and documents of the chats.
    private val attachments: ChatAttachments,
    random: Random = Random.Default,
    // Loads and saves run here. One thread runs them in the order they were started, so a save never overtakes
    // an earlier one.
    private val storageDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    // Pictures are decoded here before they are shown, so their first frame is drawn at its final size. The decodes do
    // not wait for saves on the storage thread.
    private val imageDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val videoService: VideoGenerationService? = null,
    private val imageService: ImageGenerationService? = null,
    private val audioService: AudioGenerationService? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val videoWorkDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val videoPollDelay: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    private val transcriptionService: AudioTranscriptionService? = null,
    private val recordingDirectory: File? = null,
    private val recorderFactory: () -> AudioRecorder = ::AacAudioRecorder,
    private val microphonePermissionGranted: () -> Boolean = { true },
) : ViewModel() {
    // The text typed in the input bar of each chat, keyed by the chat's id. A new chat is keyed by the empty id, which
    // no saved chat has. The drafts are saved, so the input bar shows them again after the app restarts.
    private val drafts: MutableMap<String, String> = settingsRepository.loadInputDrafts().toMutableMap()

    // The model selected when the app last closed, and the reasoning settings it was last used with.
    private val savedModel = settingsRepository.loadSelectedModel()
    private val savedReasoning = reasoningSettingsFor(savedModel)
    private val savedSampling = samplingSettingsFor(savedModel)
    private val savedVideoSettings = videoSettingsFor(savedModel)
    private val savedImageSettings = imageSettingsFor(savedModel)
    private val savedAudioSettings = audioSettingsFor(savedModel)
    private val videoRunner = videoService?.let { service ->
        VideoGenerationRunner(
            service = service,
            attachments = attachments,
            scope = viewModelScope,
            savedStateHandle = savedStateHandle,
            storageDispatcher = storageDispatcher,
            workDispatcher = videoWorkDispatcher,
            pollDelay = videoPollDelay,
        )
    }

    private val _uiState = MutableStateFlow(
        MainUiState(
            subtitleSeed = random.nextInt(),
            selectedModel = savedModel,
            webSearchEnabled = settingsRepository.loadWebSearchEnabled(),
            webSearchEngine = settingsRepository.loadWebSearchEngine(),
            webSearchMode = settingsRepository.loadWebSearchMode(),
            webSearchContextSize = settingsRepository.loadWebSearchContextSize(),
            webSearchMaxSearches = settingsRepository.loadWebSearchMaxSearches(),
            webSearchMaxResults = settingsRepository.loadWebSearchMaxResults(),
            webSearchTotalResultsLimit = settingsRepository.loadWebSearchTotalResultsLimit(),
            webFetchEnabled = settingsRepository.loadWebFetchEnabled(),
            webFetchEngine = settingsRepository.loadWebFetchEngine(),
            webFetchMaxUses = settingsRepository.loadWebFetchMaxUses(),
            webFetchMaxContentTokens = settingsRepository.loadWebFetchMaxContentTokens(),
            shellEnabled = settingsRepository.loadShellEnabled(),
            chatMemory = settingsRepository.loadChatMemory(),
            datetimeEnabled = settingsRepository.loadDateTimeEnabled(),
            dateTimeZone = settingsRepository.loadDateTimeZone(),
            zeroDataRetentionEnabled = settingsRepository.loadZeroDataRetentionEnabled(),
            streamingEnabled = settingsRepository.loadStreamingEnabled(),
            fileParserEngine = settingsRepository.loadFileParserEngine(),
            reasoningEnabled = savedReasoning.enabled,
            reasoningEffort = savedReasoning.effort,
            sampling = savedSampling,
            videoParameterValues = savedVideoSettings,
            imageParameterValues = savedImageSettings,
            audioParameterValues = savedAudioSettings,
            videoGeneration = videoRunner?.state?.value,
            providerTag = savedModel?.let { settingsRepository.loadModelProvider(it.id) },
            inputText = draftOf(settingsRepository.loadOpenChatId()),
        ),
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val voiceInputController = transcriptionService?.let { service ->
        recordingDirectory?.let { directory ->
            VoiceInputController(
                settingsRepository = settingsRepository,
                transcriptionService = service,
                recordingDirectory = directory,
                recorderFactory = recorderFactory,
                permissionGranted = microphonePermissionGranted,
                scope = viewModelScope,
                storageDispatcher = storageDispatcher,
                onTranscription = ::onVoiceTranscription,
                onError = { error -> _uiState.update { it.copy(replyError = error) } },
            )
        }
    }

    // The coroutine that sends the message and streams the reply. It is cancelled by [onStopReply].
    private var replyJob: Job? = null
    private var chatDeletionJob: Job? = null
    private var videoTransferInProgress = false
    private var webSearchModeCatalogJob: Job? = null
    private var imageEndpointParametersJob: Job? = null

    init {
        viewModelScope.launch {
            voiceInputController?.state?.collect { voiceInput ->
                _uiState.update { it.copy(voiceInput = voiceInput) }
            }
        }
        viewModelScope.launch {
            val runner = videoRunner ?: return@launch
            runner.state.collect { state -> onVideoGenerationState(state) }
        }
        viewModelScope.launch {
            val chats = withContext(storageDispatcher) { chatHistoryRepository.loadChats() }
            _uiState.update { it.copy(chats = chats) }
            restoreOpenChat()
        }
        viewModelScope.launch {
            refreshSelectedModel()
            loadImageEndpointParameters()
        }
        loadModelProviders()
    }

    override fun onCleared() {
        voiceInputController?.close()
        videoRunner?.close()
        super.onCleared()
    }

    private suspend fun onVideoGenerationState(videoState: VideoGenerationRunnerState) {
        val ownerChatId = videoState.owner?.chatId
        val error = videoState.error
        _uiState.update { state ->
            val replyError = when {
                error != null && ownerChatId == state.currentChatId -> ReplyError.VideoGeneration(error)
                state.replyError is ReplyError.VideoGeneration &&
                    (ownerChatId == null || ownerChatId == state.currentChatId) -> null
                else -> state.replyError
            }
            state.copy(
                videoGeneration = videoState,
                replying = replyJob?.isActive == true || videoState.isActive || videoTransferInProgress,
                replyError = replyError,
            )
        }
        if (videoState.hasOwnedOutput) transferOwnedVideoOutput(videoState)
    }

    private suspend fun transferOwnedVideoOutput(videoState: VideoGenerationRunnerState) {
        if (videoTransferInProgress) return
        videoTransferInProgress = true
        _uiState.update { it.copy(replying = true) }
        val transferred = try {
            transferVideoOutput(videoState)
        } finally {
            videoTransferInProgress = false
        }
        if (transferred) {
            if (videoRunner?.consumeOutput() == null) {
                _uiState.update { it.copy(replying = false) }
            }
        } else {
            _uiState.update {
                it.copy(
                    replying = false,
                    replyError = ReplyError.VideoGeneration(VideoGenerationError.DownloadFailed(null)),
                )
            }
        }
    }

    private suspend fun transferVideoOutput(videoState: VideoGenerationRunnerState): Boolean {
        val owner = videoState.owner ?: return false
        val reference = videoState.outputReference ?: return false
        val request = videoState.request ?: return false
        val assistant = ChatMessage(
            ChatRole.ASSISTANT,
            "",
            generatedVideos = listOf(reference),
            modelName = videoState.modelName,
        )
        val transfer = try {
            withContext(storageDispatcher) {
                val saved = chatHistoryRepository.loadChat(owner.chatId) ?: return@withContext null
                if (owner.messageIndex > saved.messages.size) return@withContext null
                val messages = saved.messages.toMutableList()
                val originatingUser = messages.getOrNull(owner.messageIndex - 1)
                if (originatingUser?.role != ChatRole.USER || originatingUser.content != request.prompt) {
                    return@withContext null
                }
                val previous = messages.getOrNull(owner.messageIndex)
                if (previous != null &&
                    (previous.role != ChatRole.ASSISTANT || previous.generatedVideos.isEmpty())
                ) {
                    return@withContext null
                }
                if (previous == null) {
                    messages += assistant
                } else {
                    messages[owner.messageIndex] = assistant
                }
                chatHistoryRepository.saveChat(saved.copy(messages = messages))
                VideoTransfer(
                    messages = messages,
                    chats = chatHistoryRepository.loadChats(),
                    replacedReferences = previous?.generatedVideos.orEmpty() - reference,
                )
            }
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        } ?: return false
        _uiState.update { state ->
            state.copy(
                messages = if (state.currentChatId == owner.chatId) transfer.messages else state.messages,
                chats = transfer.chats,
                replyError = if (state.currentChatId == owner.chatId) null else state.replyError,
            )
        }
        if (transfer.replacedReferences.isNotEmpty()) {
            withContext(storageDispatcher) { attachments.delete(transfer.replacedReferences) }
        }
        return true
    }

    /**
     * Opens the chat that was open when the app last closed, with its model and text. When that chat cannot be read,
     * for example because it was deleted, a new chat is open, with the text that was typed in it.
     */
    private suspend fun restoreOpenChat() {
        val openChatId = settingsRepository.loadOpenChatId() ?: return
        val state = _uiState.value
        if (state.currentChatId != null || state.replying) return
        if (openChat(openChatId)) return
        settingsRepository.saveOpenChatId(null)
        setDraft(openChatId, "")
        _uiState.update { it.copy(inputText = draftOf(null)) }
    }

    /** The text typed in the input bar of [chatId], or of a new chat when [chatId] is null. */
    private fun draftOf(chatId: String?): String = drafts[chatId.orEmpty()].orEmpty()

    /**
     * Keeps [text] as the draft of [chatId], or of a new chat when [chatId] is null, and saves the drafts. An empty
     * [text] removes the draft.
     */
    private fun setDraft(chatId: String?, text: String) {
        if (text.isEmpty()) drafts.remove(chatId.orEmpty()) else drafts[chatId.orEmpty()] = text
        settingsRepository.saveInputDrafts(drafts)
    }

    /**
     * A selection saved by an earlier build lacks the catalog's `supported_parameters` and `reasoning`, so its
     * [OpenRouterModel.supportsTools] is false and its reasoning flag is unknown. Once, the catalog is read and the
     * selection is replaced by its current entry. A selection missing from the catalog, or a catalog that cannot be
     * read, is kept as it was saved. A catalog that cannot be read is tried again on the next launch.
     */
    private suspend fun refreshSelectedModel() {
        val savedSelection = settingsRepository.loadSelectedModel() ?: return
        val selectionIsCurrent = settingsRepository.loadSelectedModelFromCatalog()
        if (selectionIsCurrent &&
            (savedSelection.videoGeneration != null || !savedSelection.hasVideoGenerationSignals) &&
            (savedSelection.imageGeneration != null || !savedSelection.hasImageGenerationSignals) &&
            (savedSelection.audioGeneration != null || !savedSelection.hasAudioGenerationSignals)
        ) {
            return
        }
        val catalog = try {
            withContext(storageDispatcher) {
                if (savedSelection.hasVideoGenerationSignals || savedSelection.videoGeneration != null ||
                    savedSelection.hasImageGenerationSignals || savedSelection.imageGeneration != null ||
                    savedSelection.hasAudioGenerationSignals || savedSelection.audioGeneration != null
                ) {
                    modelsRepository.loadModelsWithGenerationCapabilities()
                } else {
                    modelsRepository.loadModels()
                }
            }
        } catch (error: IOException) {
            return
        } catch (error: SerializationException) {
            return
        }
        // The saved selection is read again now, so a model selected while the catalog loaded is the one refreshed.
        val saved = settingsRepository.loadSelectedModel() ?: return
        val refreshed = catalog.firstOrNull { it.id == saved.id } ?: saved
        settingsRepository.saveSelectedModel(refreshed)
        settingsRepository.saveSelectedModelFromCatalog(true)
        // A chat that shows the same model gets the refreshed entry. The catalog may list reasoning defaults the saved
        // selection lacked, so the reasoning settings are read again.
        if (_uiState.value.selectedModel?.id == saved.id) {
            val reasoning = reasoningSettingsFor(refreshed)
            _uiState.update {
                it.copy(
                    selectedModel = refreshed,
                    reasoningEnabled = reasoning.enabled,
                    reasoningEffort = reasoning.effort,
                    videoParameterValues = videoSettingsFor(refreshed),
                    imageParameterValues = imageSettingsFor(refreshed),
                    audioParameterValues = audioSettingsFor(refreshed),
                )
            }
        }
    }

    /**
     * The reasoning settings [model] is used with: the ones saved the last time it was used, or, for a model with none
     * saved, whether the model's API default turns reasoning on, with no effort picked so its default effort is used.
     */
    private fun reasoningSettingsFor(model: OpenRouterModel?): ModelReasoningSettings {
        if (model == null) return ModelReasoningSettings(enabled = false)
        return settingsRepository.loadModelReasoning(model.id)
            ?: ModelReasoningSettings(enabled = model.reasoning?.defaultEnabled == true)
    }

    /** The sampling settings [model] was last used with, or no values when none are saved. */
    private fun samplingSettingsFor(model: OpenRouterModel?): ModelSamplingSettings {
        if (model == null) return ModelSamplingSettings()
        return settingsRepository.loadModelSampling(model.id) ?: ModelSamplingSettings()
    }

    private fun videoSettingsFor(model: OpenRouterModel?): Map<String, String> {
        if (model == null) return emptyMap()
        return filterCompatibleVideoParameters(
            model,
            settingsRepository.loadModelVideoSettings(model.id).values,
        )
    }

    private fun imageSettingsFor(model: OpenRouterModel?): Map<String, String> {
        if (model == null) return emptyMap()
        return filterCompatibleImageParameters(
            model,
            settingsRepository.loadModelImageSettings(model.id).values,
        )
    }

    private fun audioSettingsFor(model: OpenRouterModel?): Map<String, String> {
        if (model == null) return emptyMap()
        return filterCompatibleAudioParameters(
            model,
            settingsRepository.loadModelAudioSettings(model.id).values,
        )
    }

    fun onInputChange(text: String) {
        setDraft(_uiState.value.currentChatId, text)
        _uiState.update { it.copy(inputText = text) }
    }

    fun onStartRecording() {
        val state = _uiState.value
        if (state.replying || state.voiceInput.status != VoiceInputStatus.Idle ||
            chatDeletionJob?.isActive == true
        ) return
        val controller = voiceInputController
        if (controller == null) {
            _uiState.update { it.copy(replyError = ReplyError.MicrophoneCaptureFailed) }
            return
        }
        _uiState.update { it.copy(replyError = null) }
        controller.start(state.currentChatId)
    }

    fun onStopRecording() {
        voiceInputController?.stop()
    }

    fun onMicrophonePermissionDenied() {
        _uiState.update { it.copy(replyError = ReplyError.MicrophonePermissionDenied) }
    }

    fun onHostStop() {
        voiceInputController?.cancel()
    }

    private fun onVoiceTranscription(chatId: String?, text: String) {
        val state = _uiState.value
        if (state.currentChatId == chatId) {
            val textWithTranscription = mergeTranscription(state.inputText, text)
            setDraft(chatId, textWithTranscription)
            _uiState.update { it.copy(inputText = textWithTranscription) }
        } else {
            setDraft(chatId, mergeTranscription(draftOf(chatId), text))
        }
    }

    private fun mergeTranscription(draft: String, transcription: String): String = when {
        draft.isBlank() -> transcription
        draft.last().isWhitespace() -> draft + transcription
        else -> "$draft $transcription"
    }

    fun onEditMessage(index: Int) {
        val state = _uiState.value
        val message = state.messages.getOrNull(index)
        if (state.replying || state.voiceInput.status != VoiceInputStatus.Idle ||
            state.currentChatId == null || message?.role != ChatRole.USER
        ) return
        setDraft(state.currentChatId, message.content)
        _uiState.update { it.copy(inputText = message.content, editingMessageIndex = index) }
    }

    /** Adds the media chosen in the photo picker after the media picked earlier. An item is listed only once. */
    fun onMediaSelected(uris: List<Uri>) {
        if (_uiState.value.voiceInput.status != VoiceInputStatus.Idle) return
        _uiState.update { it.copy(pickedMedia = (it.pickedMedia + uris).distinct()) }
    }

    /** Removes one picked item. The items picked before and after it keep their order. */
    fun onMediaRemoved(uri: Uri) {
        if (_uiState.value.voiceInput.status != VoiceInputStatus.Idle) return
        _uiState.update { it.copy(pickedMedia = it.pickedMedia - uri) }
    }

    private fun startVideoSend(
        state: MainUiState,
        text: String,
        editingIndex: Int?,
        model: OpenRouterModel,
        apiKey: String,
    ) {
        if (state.pickedMedia.isNotEmpty()) {
            _uiState.update { it.copy(replyError = ReplyError.VideoMediaNotSupported) }
            return
        }
        val runner = videoRunner
        if (runner == null) {
            _uiState.update { it.copy(replyError = ReplyError.VideoGenerationUnavailable) }
            return
        }
        val request = try {
            buildVideoGenerationRequest(model, text, state.videoParameterValues)
        } catch (failure: VideoRequestValidationException) {
            _uiState.update { it.copy(replyError = ReplyError.VideoGeneration(failure.error)) }
            return
        }
        val chatId = state.currentChatId ?: UUID.randomUUID().toString()
        val removedMessages = state.messages.drop(editingIndex ?: state.messages.size)
        val history = state.messages.take(editingIndex ?: state.messages.size) +
            ChatMessage(ChatRole.USER, text)
        _uiState.update {
            it.copy(
                replying = true,
                replyError = null,
                inputText = "",
                pickedMedia = emptyList(),
                editingMessageIndex = null,
                messages = history,
                currentChatId = chatId,
            )
        }
        viewModelScope.launch {
            setDraft(state.currentChatId, "")
            if (!saveChat(chatId, history, model)) {
                val restoreDraft = _uiState.value.currentChatId == chatId &&
                    _uiState.value.messages == history && _uiState.value.inputText.isEmpty()
                if (restoreDraft) {
                    setDraft(state.currentChatId, text)
                    _uiState.update {
                        it.copy(
                            replying = false,
                            replyError = ReplyError.ChatSaveFailed,
                            inputText = text,
                            editingMessageIndex = state.editingMessageIndex,
                            messages = state.messages,
                            currentChatId = state.currentChatId,
                        )
                    }
                } else {
                    _uiState.update { it.copy(replying = false, replyError = ReplyError.ChatSaveFailed) }
                }
                    return@launch
                }
                deleteGeneratedMedia(removedMessages)
            settingsRepository.saveOpenChatId(chatId)
            runner.start(
                request = request,
                apiKey = apiKey,
                owner = VideoGenerationOwner(chatId, history.size),
                modelName = modelDisplayName(model),
            )
        }
    }

    private fun startImageSend(
        state: MainUiState,
        text: String,
        editingIndex: Int?,
        model: OpenRouterModel,
        apiKey: String,
    ) {
        if (state.pickedMedia.isNotEmpty()) {
            _uiState.update { it.copy(replyError = ReplyError.ImageMediaNotSupported) }
            return
        }
        val service = imageService
        if (service == null) {
            _uiState.update { it.copy(replyError = ReplyError.ImageGenerationUnavailable) }
            return
        }
        val request = try {
            buildImageGenerationRequest(model, text, state.imageParameterValues)
        } catch (failure: ImageRequestValidationException) {
            _uiState.update { it.copy(replyError = ReplyError.ImageGeneration(failure.error)) }
            return
        }
        val chatId = state.currentChatId ?: UUID.randomUUID().toString()
        val removedMessages = state.messages.drop(editingIndex ?: state.messages.size)
        val history = state.messages.take(editingIndex ?: state.messages.size) +
            ChatMessage(ChatRole.USER, text)
        val placeholder = ChatMessage(
            ChatRole.ASSISTANT,
            "",
            modelName = modelDisplayName(model),
        )
        _uiState.update {
            it.copy(
                replying = true,
                replyError = null,
                inputText = "",
                pickedMedia = emptyList(),
                editingMessageIndex = null,
                messages = history,
                currentChatId = chatId,
            )
        }
        var generationStarted = false
        var saveFailed = false
        replyJob = viewModelScope.launch {
            try {
                setDraft(state.currentChatId, "")
                if (!saveChat(chatId, history, model)) {
                    saveFailed = true
                    val restoreDraft = _uiState.value.currentChatId == chatId &&
                        _uiState.value.messages == history && _uiState.value.inputText.isEmpty()
                    if (restoreDraft) {
                        setDraft(state.currentChatId, text)
                        _uiState.update {
                            it.copy(
                                replying = false,
                                replyError = ReplyError.ChatSaveFailed,
                                inputText = text,
                                editingMessageIndex = state.editingMessageIndex,
                                messages = state.messages,
                                currentChatId = state.currentChatId,
                            )
                        }
                    } else {
                        _uiState.update { it.copy(replying = false, replyError = ReplyError.ChatSaveFailed) }
                    }
                    return@launch
                }
                deleteGeneratedMedia(removedMessages)
                settingsRepository.saveOpenChatId(chatId)
                _uiState.update { it.copy(messages = history + placeholder) }
                generationStarted = true
                generateImageReply(service, apiKey, request, model, chatId)
            } finally {
                if (!generationStarted && !saveFailed) {
                    withContext(NonCancellable) { saveChat(chatId, _uiState.value.messages, model) }
                }
                _uiState.update { it.copy(replying = false) }
            }
        }
    }

    private fun startSpeechSend(
        state: MainUiState,
        text: String,
        editingIndex: Int?,
        model: OpenRouterModel,
        apiKey: String,
    ) {
        if (text.isBlank()) return
        if (!model.supportsTextToSpeechGeneration || state.pickedMedia.isNotEmpty()) {
            _uiState.update { it.copy(replyError = ReplyError.SpeechMediaNotSupported) }
            return
        }
        val service = audioService
        if (service == null) {
            _uiState.update { it.copy(replyError = ReplyError.AudioGenerationUnavailable) }
            return
        }
        val request = try {
            buildAudioSpeechRequest(
                model,
                text,
                state.audioParameterValues,
                providerTag = state.activeModelProvider?.tag,
                zeroDataRetention = state.zeroDataRetentionEnabled,
            )
        } catch (failure: AudioRequestValidationException) {
            _uiState.update { it.copy(replyError = ReplyError.AudioGeneration(failure.error)) }
            return
        }
        val chatId = state.currentChatId ?: UUID.randomUUID().toString()
        val removedMessages = state.messages.drop(editingIndex ?: state.messages.size)
        val history = state.messages.take(editingIndex ?: state.messages.size) +
            ChatMessage(ChatRole.USER, text)
        val placeholder = ChatMessage(
            ChatRole.ASSISTANT,
            "",
            modelName = modelDisplayName(model),
        )
        _uiState.update {
            it.copy(
                replying = true,
                replyError = null,
                inputText = "",
                pickedMedia = emptyList(),
                editingMessageIndex = null,
                messages = history,
                currentChatId = chatId,
            )
        }
        var generationStarted = false
        var saveFailed = false
        replyJob = viewModelScope.launch {
            try {
                setDraft(state.currentChatId, "")
                if (!saveChat(chatId, history, model)) {
                    saveFailed = true
                    val restoreDraft = _uiState.value.currentChatId == chatId &&
                        _uiState.value.messages == history && _uiState.value.inputText.isEmpty()
                    if (restoreDraft) {
                        setDraft(state.currentChatId, text)
                        _uiState.update {
                            it.copy(
                                replying = false,
                                replyError = ReplyError.ChatSaveFailed,
                                inputText = text,
                                editingMessageIndex = state.editingMessageIndex,
                                messages = state.messages,
                                currentChatId = state.currentChatId,
                            )
                        }
                    } else {
                        _uiState.update { it.copy(replying = false, replyError = ReplyError.ChatSaveFailed) }
                    }
                    return@launch
                }
                deleteGeneratedMedia(removedMessages)
                settingsRepository.saveOpenChatId(chatId)
                _uiState.update { it.copy(messages = history + placeholder) }
                generationStarted = true
                generateSpeechReply(service, apiKey, request, model, chatId)
            } finally {
                if (!generationStarted && !saveFailed) {
                    withContext(NonCancellable) { saveChat(chatId, _uiState.value.messages, model) }
                }
                _uiState.update { it.copy(replying = false) }
            }
        }
    }

    private fun startTranscriptionSend(
        state: MainUiState,
        text: String,
        editingIndex: Int?,
        model: OpenRouterModel,
        apiKey: String,
    ) {
        if (state.pickedMedia.size != 1) {
            _uiState.update { it.copy(replyError = ReplyError.TranscriptionMediaNotSupported) }
            return
        }
        val chatId = state.currentChatId ?: UUID.randomUUID().toString()
        _uiState.update { it.copy(replying = true, replyError = null) }
        var saveAttempted = false
        var generationStarted = false
        var saveFailed = false
        var storedReference: String? = null
        var keepStoredReference = false
        replyJob = viewModelScope.launch {
            try {
                val read = readPickedMedia(state.pickedMedia).single()
                val problem = when (read) {
                    is MediaRead.Ready -> if (read.kind == MediaKind.Audio) {
                        null
                    } else {
                        ReplyError.TranscriptionMediaNotSupported
                    }
                    MediaRead.Unreadable -> ReplyError.UnreadableImage
                    MediaRead.AudioTooLarge -> ReplyError.AudioTooLarge
                    else -> ReplyError.TranscriptionMediaNotSupported
                }
                if (problem != null) {
                    _uiState.update { it.copy(replyError = problem) }
                    return@launch
                }
                if (read !is MediaRead.Ready) return@launch
                val service = audioService
                if (service == null) {
                    _uiState.update { it.copy(replyError = ReplyError.AudioGenerationUnavailable) }
                    return@launch
                }
                val audio = AudioInput(
                    bytes = read.bytes,
                    mimeType = read.label,
                    format = audioFormat(read.label, read.name),
                    name = read.name,
                )
                val request = try {
                    buildAudioTranscriptionRequest(
                        model,
                        audio,
                        text,
                        state.audioParameterValues,
                        providerTag = state.activeModelProvider?.tag,
                        zeroDataRetention = state.zeroDataRetentionEnabled,
                    )
                } catch (failure: AudioRequestValidationException) {
                    _uiState.update { it.copy(replyError = ReplyError.AudioGeneration(failure.error)) }
                    return@launch
                }
                val stored = try {
                    storeMedia(listOf(read), onReferenceSaved = { storedReference = it }).single()
                } catch (failure: IOException) {
                    _uiState.update { it.copy(replyError = ReplyError.UnreadableImage) }
                    return@launch
                }
                val removedMessages = state.messages.drop(editingIndex ?: state.messages.size)
                val history = state.messages.take(editingIndex ?: state.messages.size) +
                    ChatMessage(
                        ChatRole.USER,
                        text,
                        audios = listOf(stored.reference),
                        audioNames = listOf(stored.name),
                    )
                val placeholder = ChatMessage(
                    ChatRole.ASSISTANT,
                    "",
                    modelName = modelDisplayName(model),
                )
                setDraft(state.currentChatId, "")
                _uiState.update {
                    it.copy(
                        inputText = "",
                        pickedMedia = emptyList(),
                        editingMessageIndex = null,
                        messages = history,
                        currentChatId = chatId,
                    )
                }
                saveAttempted = true
                val saved = withContext(NonCancellable) { saveChat(chatId, history, model) }
                if (!saved) {
                    saveFailed = true
                    val restoreDraft = _uiState.value.currentChatId == chatId &&
                        _uiState.value.messages == history && _uiState.value.inputText.isEmpty()
                    if (restoreDraft) {
                        setDraft(state.currentChatId, text)
                        _uiState.update {
                            it.copy(
                                replying = false,
                                replyError = ReplyError.ChatSaveFailed,
                                inputText = text,
                                pickedMedia = state.pickedMedia,
                                editingMessageIndex = state.editingMessageIndex,
                                messages = state.messages,
                                currentChatId = state.currentChatId,
                            )
                        }
                    } else {
                        _uiState.update { it.copy(replying = false, replyError = ReplyError.ChatSaveFailed) }
                    }
                    return@launch
                }
                keepStoredReference = true
                deleteGeneratedMedia(removedMessages)
                settingsRepository.saveOpenChatId(chatId)
                _uiState.update { it.copy(messages = history + placeholder) }
                generationStarted = true
                generateTranscriptionReply(service, apiKey, request, model, chatId)
            } finally {
                if (saveAttempted && !generationStarted && !saveFailed) {
                    withContext(NonCancellable) { saveChat(chatId, _uiState.value.messages, model) }
                }
                val unreferencedReference = storedReference
                if (!keepStoredReference && unreferencedReference != null && _uiState.value.messages.none {
                    unreferencedReference in it.audios
                }) {
                    withContext(storageDispatcher + NonCancellable) {
                        attachments.delete(listOf(unreferencedReference))
                    }
                }
                _uiState.update { it.copy(replying = false) }
            }
        }
    }

    /**
     * Sends the typed text as a user message and streams the reply from the selected model. Blank text, and sends
     * while a reply is streaming in, are ignored. If no model is selected or no key is saved, the text stays in the
     * input and [MainUiState.replyError] says why. The chat is saved once the user message is sent and again when the
     * reply ends, so a reply that stops early keeps the text received so far.
     */
    fun onSend() {
        val state = _uiState.value
        val text = state.inputText.trim()
        if (state.replying || state.voiceInput.status != VoiceInputStatus.Idle) return
        val model = state.selectedModel
        if (text.isEmpty() &&
            (model?.supportsAudioTranscription != true || state.pickedMedia.isEmpty())
        ) {
            return
        }
        val editingIndex = state.editingMessageIndex?.takeIf { index ->
            state.messages.getOrNull(index)?.role == ChatRole.USER
        }

        val apiKey = settingsRepository.loadOpenRouterKey()
        if (model == null || apiKey.isBlank()) {
            val problem = if (model == null) ReplyError.NoModelSelected else ReplyError.MissingApiKey
            _uiState.update { it.copy(replyError = problem) }
            return
        }
        if (model.isUnsupportedAudioModel) {
            _uiState.update { it.copy(replyError = ReplyError.AudioModelNotSupported) }
            return
        }
        if (model.supportsAudioTranscription) {
            startTranscriptionSend(state, text, editingIndex, model, apiKey)
            return
        }
        if (model.supportsSpeechGeneration) {
            startSpeechSend(state, text, editingIndex, model, apiKey)
            return
        }
        if (model.supportsVideoGeneration) {
            if (!model.supportsTextToVideoGeneration) {
                _uiState.update { it.copy(replyError = ReplyError.VideoMediaNotSupported) }
                return
            }
            startVideoSend(state, text, editingIndex, model, apiKey)
            return
        }
        if (model.supportsImageGeneration) {
            if (!model.supportsTextToImageGeneration) {
                _uiState.update { it.copy(replyError = ReplyError.ImageMediaNotSupported) }
                return
            }
            startImageSend(state, text, editingIndex, model, apiKey)
            return
        }

        val chatId = state.currentChatId ?: UUID.randomUUID().toString()
        // Replying is set first, so a second send cannot start while the picked files are read.
        _uiState.update { it.copy(replying = true, replyError = null) }
        replyJob = viewModelScope.launch {
            try {
                val reads = readPickedMedia(state.pickedMedia)
                val problem = mediaProblem(model, reads)
                if (problem != null) {
                    // Nothing was sent, so the text and the picked items stay in the input for another try.
                    _uiState.update { it.copy(replyError = problem) }
                    return@launch
                }
                val media = try {
                    storeMedia(reads)
                } catch (failure: IOException) {
                    // The picked items could not be written, so nothing was sent and they stay in the input.
                    _uiState.update { it.copy(replyError = ReplyError.UnreadableImage) }
                    return@launch
                }
                val pictures = media.filter { it.kind == MediaKind.Picture }
                val videos = media.filter { it.kind == MediaKind.Video }
                val audios = media.filter { it.kind == MediaKind.Audio }
                val files = media.filter { it.kind == MediaKind.File }
                val removedMessages = state.messages.drop(editingIndex ?: state.messages.size)
                val history = state.messages.take(editingIndex ?: state.messages.size) + ChatMessage(
                    ChatRole.USER,
                    text,
                    images = pictures.map { it.reference },
                    imageSizes = pictures.map { it.size },
                    videos = videos.map { it.reference },
                    videoPreviews = videos.map { it.preview },
                    videoSizes = videos.map { it.size },
                    audios = audios.map { it.reference },
                    audioNames = audios.map { it.name },
                    files = files.map { it.reference },
                    fileNames = files.map { it.name },
                )
                setDraft(state.currentChatId, "")
                _uiState.update {
                    it.copy(
                        inputText = "",
                        pickedMedia = emptyList(),
                        editingMessageIndex = null,
                        messages = history + ChatMessage(
                            ChatRole.ASSISTANT,
                            "",
                            modelName = modelDisplayName(model),
                        ),
                        currentChatId = chatId,
                    )
                }
                settingsRepository.saveOpenChatId(chatId)
                if (saveChat(chatId, history, model)) deleteGeneratedMedia(removedMessages)
                // Pictures in the request that were not uploaded yet are uploaded now, and their ids are merged into
                // the full chat. The reply then names them by their ids, so each picture is uploaded once.
                val requestHistory = state.chatMemory?.let { history.takeLast(it) } ?: history
                val sent = withUploadedPictures(apiKey, requestHistory, state.zeroDataRetentionEnabled)
                val sentHistory = history.dropLast(requestHistory.size) + sent
                if (sentHistory != history) {
                    _uiState.update {
                        it.copy(
                            messages = sentHistory + ChatMessage(
                                ChatRole.ASSISTANT,
                                "",
                                modelName = modelDisplayName(model),
                            ),
                        )
                    }
                    saveChat(chatId, sentHistory, model)
                }
                streamReply(
                    apiKey,
                    model,
                    state,
                    sentHistory,
                    chatId,
                    offerChatTitle = editingIndex == null,
                )
            } finally {
                // Also runs when the reply is stopped while the picked files are read or the reply streams in.
                _uiState.update { it.copy(replying = false) }
            }
        }
    }

    /**
     * Stops the reply that is streaming in. The text received so far stays in the conversation and is saved, as if
     * the reply had ended there. Does nothing when no reply is streaming in.
     */
    fun onStopReply() {
        if (videoRunner?.state?.value?.isActive == true) {
            videoRunner.stop()
            return
        }
        replyJob?.cancel()
    }

    fun onRetryReply() {
        val state = _uiState.value
        val chatId = state.currentChatId
        if (state.replying || state.voiceInput.status != VoiceInputStatus.Idle || chatId == null) return
        val videoState = state.videoGeneration
        val retainedRequest = videoState?.request
        val retainedOwner = videoState?.owner
        val lastMessage = state.messages.lastOrNull()
        val retainedReplyIsCompatible = lastMessage?.role != ChatRole.ASSISTANT ||
            lastMessage.generatedVideos.isNotEmpty()
        if (videoRunner != null && retainedRequest != null && retainedOwner?.chatId == chatId &&
            retainedReplyIsCompatible &&
            (videoState.resumable || videoState.error != null || videoState.hasOwnedOutput)
        ) {
            if (videoState.hasOwnedOutput) {
                _uiState.update { it.copy(replying = true, replyError = null) }
                viewModelScope.launch { transferOwnedVideoOutput(videoState) }
                return
            }
            val apiKey = settingsRepository.loadOpenRouterKey()
            if (apiKey.isBlank()) {
                _uiState.update { it.copy(replyError = ReplyError.MissingApiKey) }
                return
            }
            _uiState.update { it.copy(replying = true, replyError = null) }
            videoRunner.start(retainedRequest, apiKey, retainedOwner, videoState.modelName)
            return
        }
        val reply = state.messages.lastOrNull()
        val resendingAfterError = reply?.role == ChatRole.USER && state.replyError != null
        if (reply == null || (reply.role != ChatRole.ASSISTANT && !resendingAfterError)) return
        val history = if (resendingAfterError) state.messages else state.messages.dropLast(1)
        if (history.lastOrNull()?.role != ChatRole.USER) return
        val model = state.selectedModel
        val apiKey = settingsRepository.loadOpenRouterKey()
        if (model == null || apiKey.isBlank()) {
            val problem = if (model == null) ReplyError.NoModelSelected else ReplyError.MissingApiKey
            _uiState.update { it.copy(replyError = problem) }
            return
        }
        if (model.isUnsupportedAudioModel) {
            _uiState.update { it.copy(replyError = ReplyError.AudioModelNotSupported) }
            return
        }
        if (model.supportsAudioTranscription) {
            _uiState.update { it.copy(replying = true, replyError = null) }
            replyJob = viewModelScope.launch {
                try {
                    startTranscriptionRetry(state, chatId, history, model, apiKey)
                } finally {
                    _uiState.update { it.copy(replying = false) }
                }
            }
            return
        }
        if (model.supportsSpeechGeneration) {
            if (!model.supportsTextToSpeechGeneration) {
                _uiState.update { it.copy(replyError = ReplyError.SpeechMediaNotSupported) }
                return
            }
            startSpeechRetry(state, chatId, history, model, apiKey)
            return
        }
        val hasVideoReply = reply.generatedVideos.isNotEmpty()
        if (model.supportsVideoGeneration && !model.supportsTextToVideoGeneration) {
            _uiState.update { it.copy(replyError = ReplyError.VideoMediaNotSupported) }
            return
        }
        if (model.supportsImageGeneration && !model.supportsVideoGeneration &&
            !model.supportsTextToImageGeneration
        ) {
            _uiState.update { it.copy(replyError = ReplyError.ImageMediaNotSupported) }
            return
        }
        if (model.supportsTextToVideoGeneration && hasVideoReply) {
            startVideoRetry(state, chatId, history, model, apiKey)
            return
        }
        if (model.supportsTextToImageGeneration && !model.supportsVideoGeneration) {
            startImageRetry(state, chatId, history, model, apiKey)
            return
        }
        startReply(state, chatId, history, model, apiKey)
    }

    private fun startSpeechRetry(
        state: MainUiState,
        chatId: String,
        history: List<ChatMessage>,
        model: OpenRouterModel,
        apiKey: String,
    ) {
        val text = history.last().content.trim()
        if (text.isBlank()) return
        val service = audioService
        if (service == null) {
            _uiState.update { it.copy(replyError = ReplyError.AudioGenerationUnavailable) }
            return
        }
        val request = try {
            buildAudioSpeechRequest(
                model,
                text,
                state.audioParameterValues,
                providerTag = state.activeModelProvider?.tag,
                zeroDataRetention = state.zeroDataRetentionEnabled,
            )
        } catch (failure: AudioRequestValidationException) {
            _uiState.update { it.copy(replyError = ReplyError.AudioGeneration(failure.error)) }
            return
        }
        val previousMessages = state.messages
        val placeholder = ChatMessage(
            ChatRole.ASSISTANT,
            "",
            modelName = modelDisplayName(model),
        )
        _uiState.update {
            it.copy(
                replying = true,
                replyError = null,
                editingMessageIndex = null,
            )
        }
        var generationStarted = false
        replyJob = viewModelScope.launch {
            try {
                if (!saveChat(chatId, history, model)) {
                    _uiState.update { it.copy(replyError = ReplyError.ChatSaveFailed) }
                    return@launch
                }
                _uiState.update { it.copy(messages = history + placeholder) }
                generationStarted = true
                generateSpeechReply(
                    service,
                    apiKey,
                    request,
                    model,
                    chatId,
                    previousMessages = previousMessages,
                )
            } finally {
                if (!generationStarted) {
                    _uiState.update { it.copy(messages = previousMessages) }
                    withContext(NonCancellable) { saveChat(chatId, previousMessages, model) }
                }
                _uiState.update { it.copy(replying = false) }
            }
        }
    }

    private suspend fun startTranscriptionRetry(
        state: MainUiState,
        chatId: String,
        history: List<ChatMessage>,
        model: OpenRouterModel,
        apiKey: String,
    ) {
        val previousMessages = state.messages
        val service = audioService
        if (service == null) {
            _uiState.update { it.copy(replyError = ReplyError.AudioGenerationUnavailable) }
            return
        }
        val user = history.last()
        if (user.audios.size != 1 || user.images.isNotEmpty() || user.videos.isNotEmpty() ||
            user.files.isNotEmpty() || user.generatedVideos.isNotEmpty() || user.generatedAudios.isNotEmpty()
        ) {
            _uiState.update { it.copy(replyError = ReplyError.TranscriptionMediaNotSupported) }
            return
        }
        val reference = user.audios.single()
        val mimeType = withContext(storageDispatcher) { attachments.labelOf(reference) }
        if (mimeType == null || mediaKindOf(mimeType) != MediaKind.Audio) {
            _uiState.update { it.copy(replyError = ReplyError.TranscriptionMediaNotSupported) }
            return
        }
        val bytes = withContext(storageDispatcher) { attachments.read(reference) }
        if (bytes == null) {
            _uiState.update { it.copy(replyError = ReplyError.UnreadableImage) }
            return
        }
        val name = user.audioNames.getOrNull(0)
        val audio = AudioInput(
            bytes = bytes,
            mimeType = mimeType,
            format = audioFormat(mimeType, name),
            name = name,
        )
        val request = try {
            buildAudioTranscriptionRequest(
            model,
            audio,
            user.content,
            state.audioParameterValues,
            providerTag = state.activeModelProvider?.tag,
            zeroDataRetention = state.zeroDataRetentionEnabled,
        )
        } catch (failure: AudioRequestValidationException) {
            _uiState.update { it.copy(replyError = ReplyError.AudioGeneration(failure.error)) }
            return
        }
        val placeholder = ChatMessage(
            ChatRole.ASSISTANT,
            "",
            modelName = modelDisplayName(model),
        )
        _uiState.update { it.copy(editingMessageIndex = null) }
        var generationStarted = false
        try {
            if (!saveChat(chatId, history, model)) {
                _uiState.update { it.copy(replyError = ReplyError.ChatSaveFailed) }
                return
            }
            _uiState.update { it.copy(messages = history + placeholder) }
            generationStarted = true
            generateTranscriptionReply(
                service,
                apiKey,
                request,
                model,
                chatId,
                previousMessages = previousMessages,
            )
        } finally {
            if (!generationStarted) {
                _uiState.update { it.copy(messages = previousMessages) }
                withContext(NonCancellable) { saveChat(chatId, previousMessages, model) }
            }
        }
    }

    private fun startVideoRetry(
        state: MainUiState,
        chatId: String,
        history: List<ChatMessage>,
        model: OpenRouterModel,
        apiKey: String,
    ) {
        val runner = videoRunner
        if (runner == null) {
            _uiState.update { it.copy(replyError = ReplyError.VideoGenerationUnavailable) }
            return
        }
        val request = try {
            buildVideoGenerationRequest(model, history.last().content, state.videoParameterValues)
        } catch (failure: VideoRequestValidationException) {
            _uiState.update { it.copy(replyError = ReplyError.VideoGeneration(failure.error)) }
            return
        }
        _uiState.update { it.copy(replying = true, replyError = null) }
        runner.start(
            request = request,
            apiKey = apiKey,
            owner = VideoGenerationOwner(chatId, state.messages.lastIndex),
            modelName = modelDisplayName(model),
        )
    }

    private fun startImageRetry(
        state: MainUiState,
        chatId: String,
        history: List<ChatMessage>,
        model: OpenRouterModel,
        apiKey: String,
    ) {
        val service = imageService
        if (service == null) {
            _uiState.update { it.copy(replyError = ReplyError.ImageGenerationUnavailable) }
            return
        }
        val request = try {
            buildImageGenerationRequest(model, history.last().content, state.imageParameterValues)
        } catch (failure: ImageRequestValidationException) {
            _uiState.update { it.copy(replyError = ReplyError.ImageGeneration(failure.error)) }
            return
        }
        val previousMessages = state.messages
        val placeholder = ChatMessage(
            ChatRole.ASSISTANT,
            "",
            modelName = modelDisplayName(model),
        )
        _uiState.update {
            it.copy(
                replying = true,
                replyError = null,
                editingMessageIndex = null,
            )
        }
        var generationStarted = false
        replyJob = viewModelScope.launch {
            try {
                if (!saveChat(chatId, history, model)) {
                    _uiState.update { it.copy(replyError = ReplyError.ChatSaveFailed) }
                    return@launch
                }
                _uiState.update { it.copy(messages = history + placeholder) }
                generationStarted = true
                generateImageReply(
                    service,
                    apiKey,
                    request,
                    model,
                    chatId,
                    previousMessages = previousMessages,
                )
            } finally {
                if (!generationStarted) {
                    _uiState.update { it.copy(messages = previousMessages) }
                    withContext(NonCancellable) { saveChat(chatId, previousMessages, model) }
                }
                _uiState.update { it.copy(replying = false) }
            }
        }
    }

    private fun startReply(
        state: MainUiState,
        chatId: String,
        history: List<ChatMessage>,
        model: OpenRouterModel,
        apiKey: String,
    ) {
        _uiState.update {
            it.copy(
                replying = true,
                replyError = null,
                editingMessageIndex = null,
                messages = history + ChatMessage(
                    ChatRole.ASSISTANT,
                    "",
                    modelName = modelDisplayName(model),
                ),
            )
        }
        replyJob = viewModelScope.launch {
            try {
                saveChat(chatId, history, model)
                streamReply(apiKey, model, state, history, chatId, offerChatTitle = false)
            } finally {
                _uiState.update { it.copy(replying = false) }
            }
        }
    }

    fun onDeleteReply() {
        val state = _uiState.value
        val chatId = state.currentChatId
        val reply = state.messages.lastOrNull()
        if (state.replying || state.voiceInput.status != VoiceInputStatus.Idle || chatId == null ||
            reply == null || reply.role != ChatRole.ASSISTANT
        ) return
        val messages = state.messages.dropLast(1)
        val model = state.selectedModel ?: state.chats.firstOrNull { it.id == chatId }?.model
        _uiState.update { it.copy(messages = messages, replyError = null) }
        viewModelScope.launch {
            if (saveChat(chatId, messages, model)) deleteGeneratedMedia(listOf(reply))
        }
    }

    fun onDeleteMessage(index: Int) {
        val state = _uiState.value
        val chatId = state.currentChatId
        val message = state.messages.getOrNull(index)
        if (state.replying || state.voiceInput.status != VoiceInputStatus.Idle || chatId == null ||
            message?.role != ChatRole.USER
        ) return
        val messages = state.messages.filterIndexed { position, _ -> position != index }
        val model = state.selectedModel ?: state.chats.firstOrNull { it.id == chatId }?.model
        _uiState.update { it.copy(messages = messages, replyError = null, editingMessageIndex = null) }
        viewModelScope.launch { saveChat(chatId, messages, model) }
    }

    /** Reads the picked items on the storage thread, in the order they were picked. */
    private suspend fun readPickedMedia(media: List<Uri>): List<MediaRead> =
        withContext(storageDispatcher) { media.map(readMedia) }

    /**
     * [history] with each picture that has no file id yet uploaded to the Files API, and its id recorded in its
     * message. A picture that cannot be uploaded keeps no id, so it is sent as its data, and it is tried again on the
     * next send. Nothing is uploaded when [zeroDataRetention] is on, as an uploaded file is kept in the workspace.
     */
    private suspend fun withUploadedPictures(
        apiKey: String,
        history: List<ChatMessage>,
        zeroDataRetention: Boolean,
    ): List<ChatMessage> {
        if (zeroDataRetention) return history
        return history.map { message ->
            val known = message.images.indices.map { message.imageFileIds.getOrNull(it) }
            if (known.all { it != null }) {
                message
            } else {
                val ids = message.images.mapIndexed { index, reference ->
                    known[index] ?: chatService.uploadPicture(apiKey, reference)
                }
                message.copy(imageFileIds = ids)
            }
        }
    }

    /**
     * The problem with sending [reads] to [model], or null when every item can be sent. A video needs a model that
     * reads videos, an audio file one that reads audio, a document one that reads files, and a picture one that reads
     * images.
     */
    private fun mediaProblem(model: OpenRouterModel, reads: List<MediaRead>): ReplyError? {
        for (read in reads) {
            val problem = when (read) {
                is MediaRead.Ready -> when (read.kind) {
                    MediaKind.Video -> if (model.supportsVideoInput) null else ReplyError.VideosNotSupported
                    MediaKind.Audio -> if (model.supportsAudioInput) null else ReplyError.AudioNotSupported
                    MediaKind.File -> if (model.supportsFileInput) null else ReplyError.FilesNotSupported
                    MediaKind.Picture -> if (model.supportsImageInput) null else ReplyError.ImagesNotSupported
                }
                MediaRead.VideoTooLarge -> ReplyError.VideoTooLarge
                MediaRead.AudioTooLarge -> ReplyError.AudioTooLarge
                MediaRead.FileTooLarge -> ReplyError.FileTooLarge
                MediaRead.Unreadable -> ReplyError.UnreadableImage
            }
            if (problem != null) return problem
        }
        return null
    }

    /**
     * Writes each picked item to a file of its own, and records its size in pixels. The pictures and video previews are
     * decoded to record their sizes, so the bubble of the message is drawn at its final size when it is added. An audio
     * file or a document has no size, as it is shown by its name. Writes run on the storage thread and decoding on the
     * image thread. Call it after [mediaProblem] has found every item readable.
     */
    private suspend fun storeMedia(
        reads: List<MediaRead>,
        onReferenceSaved: (String) -> Unit = {},
    ): List<StoredMedia> {
        val ready = reads.filterIsInstance<MediaRead.Ready>()
        val saved = withContext(storageDispatcher) {
            ready.map { read ->
                val reference = attachments.save(read.label, read.bytes)
                onReferenceSaved(reference)
                SavedMedia(
                    read = read,
                    reference = reference,
                    previewReference = read.preview?.let { attachments.save(JpegPreviewLabel, it) },
                )
            }
        }
        return withContext(imageDispatcher) {
            saved.map { item ->
                val read = item.read
                val size = when (read.kind) {
                    MediaKind.Picture -> prewarmSentImage(item.reference, read.bytes)?.pictureSize()
                    MediaKind.Video -> {
                        val preview = read.preview
                        val reference = item.previewReference
                        if (preview != null && reference != null) {
                            prewarmSentImage(reference, preview)?.pictureSize()
                        } else {
                            null
                        }
                    }
                    MediaKind.Audio, MediaKind.File -> null
                }
                StoredMedia(
                    kind = read.kind,
                    reference = item.reference,
                    preview = item.previewReference,
                    size = size,
                    name = read.name,
                )
            }
        }
    }


    private suspend fun generateSpeechReply(
        service: AudioGenerationService,
        apiKey: String,
        request: AudioSpeechRequest,
        model: OpenRouterModel,
        chatId: String,
        previousMessages: List<ChatMessage>? = null,
    ) {
        var generatedReference: String? = null
        var completed = false
        var problem: ReplyError? = null
        try {
            val result = service.generateSpeech(apiKey, request)
            if (result.bytes.isEmpty()) throw IOException("Empty audio response")
            val reference = withContext(storageDispatcher) {
                attachments.save(result.mediaType, result.bytes).also { generatedReference = it }
            }
            _uiState.update { state ->
                val messages = state.messages.dropLast(1) + ChatMessage(
                    ChatRole.ASSISTANT,
                    "",
                    generatedAudios = listOf(reference),
                    modelName = modelDisplayName(model),
                )
                state.copy(messages = messages)
            }
            completed = true
        } catch (failure: IOException) {
            problem = ReplyError.Failed(failure.message ?: failure.toString())
        } catch (failure: IllegalArgumentException) {
            problem = ReplyError.Failed(failure.message ?: failure.toString())
        } finally {
            finishAudioReply(chatId, model, previousMessages, completed, problem, generatedReference)
        }
    }

    private suspend fun generateTranscriptionReply(
        service: AudioGenerationService,
        apiKey: String,
        request: AudioTranscriptionRequest,
        model: OpenRouterModel,
        chatId: String,
        previousMessages: List<ChatMessage>? = null,
    ) {
        var completed = false
        var problem: ReplyError? = null
        try {
            val text = service.transcribe(apiKey, request).trim()
            if (text.isEmpty()) {
                problem = ReplyError.EmptyTranscription
            } else {
                _uiState.update { state ->
                    val messages = state.messages.dropLast(1) + ChatMessage(
                        ChatRole.ASSISTANT,
                        text,
                        modelName = modelDisplayName(model),
                    )
                    state.copy(messages = messages)
                }
                completed = true
            }
        } catch (failure: IOException) {
            problem = ReplyError.Failed(failure.message ?: failure.toString())
        } finally {
            finishAudioReply(chatId, model, previousMessages, completed, problem)
        }
    }

    private suspend fun finishAudioReply(
        chatId: String,
        model: OpenRouterModel,
        previousMessages: List<ChatMessage>?,
        succeeded: Boolean,
        problem: ReplyError?,
        generatedReference: String? = null,
    ) {
        var resultProblem = problem
        withContext(NonCancellable) {
            val currentMessages = _uiState.value.messages
            if (succeeded && saveChat(chatId, currentMessages, model)) {
                if (previousMessages != null) deleteGeneratedMedia(previousMessages.takeLast(1))
            } else {
                if (succeeded) resultProblem = ReplyError.ChatSaveFailed
                val restoredMessages = previousMessages ?: currentMessages.dropLast(1)
                _uiState.update { it.copy(messages = restoredMessages) }
                if (!saveChat(chatId, restoredMessages, model)) {
                    resultProblem = ReplyError.ChatSaveFailed
                }
                val unreferencedReference = generatedReference
                if (unreferencedReference != null && restoredMessages.none {
                    unreferencedReference in it.generatedAudios
                }) {
                    withContext(storageDispatcher + NonCancellable) {
                        attachments.delete(listOf(unreferencedReference))
                    }
                }
            }
        }
        _uiState.update { it.copy(replyError = resultProblem) }
    }

    private fun audioFormat(mimeType: String, name: String?): String {
        val extension = name?.substringAfterLast('.', "")
            ?.takeIf { it.isNotEmpty() && it != name }
            ?.lowercase()
        return extension ?: when (mimeType) {
            "audio/mpeg" -> "mp3"
            "audio/x-wav" -> "wav"
            else -> mimeType.substringAfter('/').ifEmpty { "audio" }
        }
    }

    private suspend fun generateImageReply(
        service: ImageGenerationService,
        apiKey: String,
        request: ImageGenerationRequest,
        model: OpenRouterModel,
        chatId: String,
        previousMessages: List<ChatMessage>? = null,
    ) {
        val reply = StringBuilder()
        var problem: ReplyError? = null
        try {
            val images = service.generate(apiKey, request)
            if (images.isEmpty()) throw IOException("Empty image response")
            images.forEach { result ->
                val image = GeneratedImage(result.dataUrl)
                if (image.mimeType == "image/svg+xml") {
                    throw IOException("Unsupported image media type: image/svg+xml")
                }
                val decoded = withContext(imageDispatcher) { prewarmGeneratedImage(image) }
                    ?: throw IOException("Unsupported or invalid image data")
                val block = image.copy(width = decoded.width, height = decoded.height).asBlock()
                reply.append(block)
                _uiState.update { state ->
                    val messages = state.messages.dropLast(1) + ChatMessage(
                        ChatRole.ASSISTANT,
                        reply.toString(),
                        modelName = modelDisplayName(model),
                    )
                    state.copy(messages = messages)
                }
            }
        } catch (failure: IOException) {
            problem = ReplyError.Failed(failure.message ?: failure.toString())
        } finally {
            _uiState.update { state ->
                val messages = when {
                    reply.isNotEmpty() -> state.messages
                    previousMessages != null -> previousMessages
                    else -> state.messages.dropLast(1)
                }
                state.copy(messages = messages, replyError = problem)
            }
            withContext(NonCancellable) { saveChat(chatId, _uiState.value.messages, model) }
        }
    }

    /**
     * Streams the reply into the last message and saves the chat as [chatId] when the reply ends or is stopped. A
     * failure keeps the text received before it. The model is offered the chat title tool only in the first message of
     * a chat, and the title it gives is saved with the chat.
     */
    private suspend fun streamReply(
        apiKey: String,
        model: OpenRouterModel,
        settings: MainUiState,
        history: List<ChatMessage>,
        chatId: String,
        offerChatTitle: Boolean = true,
    ) {
        val reply = StringBuilder()
        var problem: ReplyError? = null
        var namedTitle: String? = null
        val reasoning = settings.reasoningEnabled || settings.reasoningMandatory
        val requestHistory = settings.chatMemory?.let { history.takeLast(it) } ?: history
        try {
            chatService.streamReply(
                apiKey = apiKey,
                model = model.id,
                messages = requestHistory,
                supportsTools = model.supportsTools,
                webSearch = settings.webSearchEnabled,
                webSearchEngine = settings.webSearchEngine,
                webSearchMode = settings.activeWebSearchMode,
                webSearchModeCatalog = settings.webSearchModeCatalog,
                webSearchContextSize = settings.webSearchContextSize,
                webSearchMaxSearches = settings.webSearchMaxSearches,
                webSearchMaxResults = settings.webSearchMaxResults,
                webSearchTotalResultsLimit = settings.webSearchTotalResultsLimit,
                webFetch = settings.webFetchEnabled,
                webFetchEngine = settings.webFetchEngine,
                webFetchMaxUses = settings.webFetchMaxUses,
                webFetchMaxContentTokens = settings.webFetchMaxContentTokens,
                shell = settings.shellEnabled,
                datetime = settings.datetimeEnabled,
                dateTimeZone = settings.dateTimeZone,
                nameChat = offerChatTitle && history.count { it.role == ChatRole.USER } == 1,
                onChatTitle = { namedTitle = it },
                zeroDataRetention = settings.zeroDataRetentionEnabled,
                streaming = settings.streamingEnabled,
                // A model that reasons on every request is rejected when reasoning is off, so it is always asked for.
                reasoning = reasoning,
                reasoningEffort = if (reasoning) settings.activeReasoningEffort else null,
                sampling = settings.sampling,
                fileParserEngine = settings.activeFileParserEngine,
                providerTag = settings.activeModelProvider?.tag,
            ).collect { fragment ->
                // A generated image arrives as one block. It is decoded before the block joins the reply, so the image
                // is drawn at its final height rather than growing from nothing when it loads. The block is stored with
                // the size of the decoded picture, so a saved chat can reserve that height too.
                val block = generatedImageOfBlock(fragment)?.let { image ->
                    val decoded = withContext(imageDispatcher) { prewarmGeneratedImage(image) }
                    if (decoded == null) {
                        fragment
                    } else {
                        image.copy(width = decoded.width, height = decoded.height).asBlock()
                    }
                } ?: fragment
                reply.append(block)
                _uiState.update { state ->
                    val messages = state.messages.dropLast(1) + ChatMessage(
                        ChatRole.ASSISTANT,
                        reply.toString(),
                        modelName = modelDisplayName(model),
                    )
                    state.copy(messages = messages)
                }
            }
        } catch (interrupted: ChatInterruptedException) {
            problem = ReplyError.Interrupted
        } catch (failure: IOException) {
            problem = ReplyError.Failed(failure.message ?: failure.toString())
        } finally {
            _uiState.update { state ->
                // A reply that failed or was stopped before any text arrived leaves no empty message behind.
                val messages = if (reply.isEmpty() &&
                    state.messages.lastOrNull()?.generatedVideos?.isNotEmpty() != true &&
                    state.messages.lastOrNull()?.generatedAudios?.isNotEmpty() != true
                ) {
                    state.messages.dropLast(1)
                } else {
                    state.messages
                }
                state.copy(messages = messages, replyError = problem)
            }
            // The save runs even when the reply was stopped, which cancels this coroutine.
            withContext(NonCancellable) { saveChat(chatId, _uiState.value.messages, model, namedTitle) }
        }
    }

    private suspend fun deleteGeneratedMedia(messages: List<ChatMessage>) {
        val references = messages.flatMap { it.generatedVideos + it.generatedAudios }
        if (references.isEmpty()) return
        try {
            withContext(storageDispatcher) { attachments.delete(references) }
        } catch (_: IOException) {
        }
    }

    /**
     * Saves [messages] as chat [chatId], sent to [model], and moves it to the top of the chat list. A chat keeps the
     * title it has in the list, so a renamed chat keeps its new name. A new chat is first saved with the first message
     * as its title. The title the model gave in its reply ([namedTitle]) replaces that one. A chat that cannot be
     * written stays in the conversation, but it is not listed in the chat history.
     */
    private suspend fun saveChat(
        chatId: String,
        messages: List<ChatMessage>,
        model: OpenRouterModel?,
        namedTitle: String? = null,
    ): Boolean {
        val title = namedTitle ?: _uiState.value.chats.firstOrNull { it.id == chatId }?.title
            ?: chatTitle(messages).ifEmpty {
                val user = messages.firstOrNull { it.role == ChatRole.USER }
                user?.audioNames?.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: model?.let(::modelDisplayName).orEmpty()
            }
        val chat = SavedChat(id = chatId, title = title, messages = messages, model = model)
        val chats = try {
            withContext(storageDispatcher) { chatHistoryRepository.saveChat(chat) }
        } catch (failure: IOException) {
            return false
        }
        _uiState.update { it.copy(chats = chats) }
        return true
    }

    fun onAddModelOpenChange(open: Boolean) {
        _uiState.update { it.copy(addModelOpen = open) }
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

    fun onModelSettingsOpenChange(open: Boolean) {
        _uiState.update { it.copy(modelSettingsOpen = open) }
    }

    fun onZeroDataRetentionChange(enabled: Boolean) {
        settingsRepository.saveZeroDataRetentionEnabled(enabled)
        _uiState.update { it.copy(zeroDataRetentionEnabled = enabled) }
    }

    fun onStreamingChange(enabled: Boolean) {
        settingsRepository.saveStreamingEnabled(enabled)
        _uiState.update { it.copy(streamingEnabled = enabled) }
    }

    fun onReasoningChange(enabled: Boolean) {
        val state = _uiState.value
        saveModelReasoning(state.selectedModel, ModelReasoningSettings(enabled, state.reasoningEffort))
        _uiState.update { it.copy(reasoningEnabled = enabled) }
    }

    /** Picks [effort] as the reasoning effort of the selected model, and saves it. */
    fun onReasoningEffortChange(effort: String) {
        val state = _uiState.value
        saveModelReasoning(state.selectedModel, ModelReasoningSettings(state.reasoningEnabled, effort))
        _uiState.update { it.copy(reasoningEffort = effort) }
    }

    /** Saves [sampling] as the sampling settings of the selected model. */
    fun onSamplingChange(sampling: ModelSamplingSettings) {
        val model = _uiState.value.selectedModel
        if (model != null) settingsRepository.saveModelSampling(model.id, sampling)
        _uiState.update { it.copy(sampling = sampling) }
    }

    fun onVideoParameterChange(name: String, value: String) {
        val state = _uiState.value
        val model = state.selectedModel ?: return
        if (!model.supportsTextToVideoGeneration || name !in model.videoParameters || state.replying) return
        if (state.videoParameterValues[name].orEmpty() == value) return
        val values = state.videoParameterValues.toMutableMap()
        if (value.isBlank()) values.remove(name) else values[name] = value
        settingsRepository.saveModelVideoSettings(model.id, ModelVideoSettings(values))
        _uiState.update { it.copy(videoParameterValues = values) }
    }

    fun onImageParameterChange(name: String, value: String) {
        val state = _uiState.value
        val model = state.selectedModel ?: return
        if (
            !model.supportsTextToImageGeneration ||
            model.supportsVideoGeneration ||
            name !in model.imageParameters ||
            state.replying
        ) {
            return
        }
        if (state.imageParameterValues[name].orEmpty() == value) return
        val savedEndpointValues = settingsRepository.loadModelImageSettings(model.id).values.filterKeys {
            it in EndpointImageParameterNames && it !in model.catalogImageParameters
        }
        val values = (savedEndpointValues + state.imageParameterValues).toMutableMap()
        if (value.isBlank()) values.remove(name) else values[name] = value
        settingsRepository.saveModelImageSettings(model.id, ModelImageSettings(values))
        _uiState.update { it.copy(imageParameterValues = values) }
    }

    fun onAudioParameterChange(name: String, value: String) {
        val state = _uiState.value
        val model = state.selectedModel ?: return
        if ((!model.supportsAudioTranscription && !model.supportsTextToSpeechGeneration) ||
            name !in model.audioParameters || state.replying
        ) {
            return
        }
        if (state.audioParameterValues[name].orEmpty() == value) return
        val values = state.audioParameterValues.toMutableMap()
        if (value.isBlank()) values.remove(name) else values[name] = value
        settingsRepository.saveModelAudioSettings(model.id, ModelAudioSettings(values))
        _uiState.update { it.copy(audioParameterValues = values) }
    }

    /** Picks [engine] as the engine that reads PDFs in every request, and saves it. */
    fun onFileParserEngineChange(engine: FileParserEngine) {
        settingsRepository.saveFileParserEngine(engine)
        _uiState.update { it.copy(fileParserEngine = engine) }
    }

    /** Saves [settings] for [model]. Does nothing when no model is selected. */
    private fun saveModelReasoning(model: OpenRouterModel?, settings: ModelReasoningSettings) {
        if (model == null) return
        settingsRepository.saveModelReasoning(model.id, settings)
    }

    fun onWebSearchChange(enabled: Boolean) {
        settingsRepository.saveWebSearchEnabled(enabled)
        _uiState.update { it.copy(webSearchEnabled = enabled) }
    }

    fun onShellChange(enabled: Boolean) {
        settingsRepository.saveShellEnabled(enabled)
        _uiState.update { it.copy(shellEnabled = enabled) }
    }

    fun onChatMemoryChange(count: Int?) {
        settingsRepository.saveChatMemory(count)
        _uiState.update { it.copy(chatMemory = count) }
    }

    fun onDateTimeChange(enabled: Boolean) {
        settingsRepository.saveDateTimeEnabled(enabled)
        _uiState.update { it.copy(datetimeEnabled = enabled) }
    }

    fun onDateTimeSettingsOpenChange(open: Boolean) {
        _uiState.update { it.copy(dateTimeSettingsOpen = open) }
    }

    /** Saves [zone] as the time zone of the date and time tool. A null zone means the device's zone. */
    fun onDateTimeZoneSelect(zone: String?) {
        settingsRepository.saveDateTimeZone(zone)
        _uiState.update { it.copy(dateTimeZone = zone) }
    }

    fun onWebSearchSettingsOpenChange(open: Boolean) {
        _uiState.update { it.copy(webSearchSettingsOpen = open) }
        if (open) {
            checkNativeWebSearch()
            refreshWebSearchModeCatalog()
        }
    }

    private fun refreshWebSearchModeCatalog() {
        if (webSearchModeCatalogJob?.isActive == true) return
        webSearchModeCatalogJob = viewModelScope.launch {
            val catalog = withContext(storageDispatcher) { modelsRepository.loadWebSearchModeCatalog() }
            _uiState.update { it.copy(webSearchModeCatalog = catalog) }
        }
    }

    /**
     * Asks OpenRouter whether the selected model runs web search natively. A failed or unreadable answer counts as
     * no, so the Native engine is not offered.
     */
    private fun checkNativeWebSearch() {
        val modelId = _uiState.value.selectedModel?.id ?: return
        viewModelScope.launch {
            val supported = supportsOrNo { modelsRepository.supportsNativeWebSearch(modelId) }
            _uiState.update { state ->
                state.copy(nativeWebSearchModelIds = state.nativeWebSearchModelIds.withModel(modelId, supported))
            }
        }
    }

    fun onWebSearchEngineChange(engine: WebSearchEngine) {
        settingsRepository.saveWebSearchEngine(engine)
        _uiState.update { it.copy(webSearchEngine = engine) }
    }

    fun onWebSearchModeChange(mode: WebSearchMode) {
        settingsRepository.saveWebSearchMode(mode)
        _uiState.update { it.copy(webSearchMode = mode) }
    }

    fun onWebSearchContextSizeChange(contextSize: WebSearchContextSize) {
        settingsRepository.saveWebSearchContextSize(contextSize)
        _uiState.update { it.copy(webSearchContextSize = contextSize) }
    }

    fun onWebFetchChange(enabled: Boolean) {
        settingsRepository.saveWebFetchEnabled(enabled)
        _uiState.update { it.copy(webFetchEnabled = enabled) }
    }

    fun onWebFetchSettingsOpenChange(open: Boolean) {
        _uiState.update { it.copy(webFetchSettingsOpen = open) }
        if (open) checkNativeWebFetch()
    }

    /**
     * Asks OpenRouter whether the selected model runs web fetch natively. A failed or unreadable answer counts as no,
     * so the Native engine is not offered.
     */
    private fun checkNativeWebFetch() {
        val modelId = _uiState.value.selectedModel?.id ?: return
        viewModelScope.launch {
            val supported = supportsOrNo { modelsRepository.supportsNativeWebFetch(modelId) }
            _uiState.update { state ->
                state.copy(nativeWebFetchModelIds = state.nativeWebFetchModelIds.withModel(modelId, supported))
            }
        }
    }

    fun onWebFetchEngineChange(engine: WebFetchEngine) {
        settingsRepository.saveWebFetchEngine(engine)
        _uiState.update { it.copy(webFetchEngine = engine) }
    }

    /**
     * Saves [count] as the number of fetches per request. A count below 1 is ignored, so the saved value always stays
     * valid.
     */
    fun onWebFetchMaxUsesChange(count: Int) {
        if (count < 1) return
        settingsRepository.saveWebFetchMaxUses(count)
        _uiState.update { it.copy(webFetchMaxUses = count) }
    }

    /**
     * Saves [count] as the longest content one fetch returns, in approximate tokens. A count below 1 is ignored, so the
     * saved value always stays valid.
     */
    fun onWebFetchMaxContentTokensChange(count: Int) {
        if (count < 1) return
        settingsRepository.saveWebFetchMaxContentTokens(count)
        _uiState.update { it.copy(webFetchMaxContentTokens = count) }
    }

    /** Runs [check], and counts a failed or unreadable answer as no. */
    private suspend fun supportsOrNo(check: suspend () -> Boolean): Boolean =
        try {
            check()
        } catch (error: IOException) {
            false
        } catch (error: SerializationException) {
            false
        }

    /** Adds [modelId] to these ids when [supported] is true, and removes it when it is false. */
    private fun Set<String>.withModel(modelId: String, supported: Boolean): Set<String> =
        if (supported) this + modelId else this - modelId

    fun onWebSearchMaxSearchesChange(count: Int) {
        if (count < MinWebSearchMaxSearches) return
        settingsRepository.saveWebSearchMaxSearches(count)
        _uiState.update { it.copy(webSearchMaxSearches = count) }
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

    fun onWebSearchTotalResultsLimitChange(count: Int) {
        if (count < MinWebSearchTotalResultsLimit) return
        settingsRepository.saveWebSearchTotalResultsLimit(count)
        _uiState.update { it.copy(webSearchTotalResultsLimit = count) }
    }

    /**
     * Starts an empty chat. Its messages are saved the first time it is sent. Ignored while a reply is streaming in,
     * because that reply would otherwise land in the new chat. The new chat shows the text typed in the last new chat,
     * and the model selected last.
     */
    fun onNewChat() {
        if (_uiState.value.replying || _uiState.value.voiceInput.status != VoiceInputStatus.Idle) return
        settingsRepository.saveOpenChatId(null)
        _uiState.update {
            it.copy(
                messages = emptyList(),
                currentChatId = null,
                replyError = null,
                inputText = draftOf(null),
                editingMessageIndex = null,
            )
        }
        showModel(settingsRepository.loadSelectedModel())
    }

    /**
     * Opens the saved chat [chatId] in the conversation. Its messages are read from storage first, so the list only
     * holds the summaries. The chat shows the model it was last sent to or picked in, or the model selected last when
     * none was recorded. Ignored while a reply is streaming in, or when the chat cannot be read.
     */
    fun onChatSelect(chatId: String) {
        if (_uiState.value.replying || _uiState.value.voiceInput.status != VoiceInputStatus.Idle) return
        viewModelScope.launch { openChat(chatId) }
    }

    /**
     * Shows the saved chat [chatId] with its messages, its model, and the text typed in it, and keeps it as the open
     * chat. Returns false when the chat cannot be read. The conversation is left as it is while a reply streams in.
     */
    private suspend fun openChat(chatId: String): Boolean {
        val chat = withContext(storageDispatcher) { chatHistoryRepository.loadChat(chatId) } ?: return false
        if (_uiState.value.replying || _uiState.value.voiceInput.status != VoiceInputStatus.Idle) return true
        _uiState.update {
            it.copy(
                messages = chat.messages,
                currentChatId = chat.id,
                replyError = null,
                inputText = draftOf(chat.id),
                editingMessageIndex = null,
            )
        }
        settingsRepository.saveOpenChatId(chat.id)
        showModel(chat.model ?: settingsRepository.loadSelectedModel())
        return true
    }

    /** Pins the saved chat [chatId], or unpins it when [pinned] is false. Ignored while a reply is streaming in. */
    fun onChatPinChange(chatId: String, pinned: Boolean) {
        if (_uiState.value.replying) return
        changeSavedChats { it.setChatPinned(chatId, pinned) }
    }

    /**
     * Renames the saved chat [chatId] to [title]. Blank titles are ignored, as is any change while a reply streams in.
     */
    fun onChatRename(chatId: String, title: String) {
        val trimmed = title.trim()
        if (_uiState.value.replying || trimmed.isEmpty()) return
        changeSavedChats { it.renameChat(chatId, trimmed) }
    }

    /**
     * Deletes the saved chat [chatId]. When it is the open conversation, the conversation is cleared, and the text
     * typed in its input bar stays there. Ignored while a reply is streaming in.
     */
    fun onChatDelete(chatId: String) {
        if (_uiState.value.replying || _uiState.value.voiceInput.status != VoiceInputStatus.Idle) return
        chatDeletionJob = viewModelScope.launch {
            val chats = try {
                withContext(storageDispatcher) { chatHistoryRepository.deleteChat(chatId) }
            } catch (failure: IOException) {
                return@launch
            }
            val current = _uiState.value
            setDraft(chatId, "")
            if (current.currentChatId == chatId) {
                setDraft(null, current.inputText)
                settingsRepository.saveOpenChatId(null)
            }
            _uiState.update { state ->
                if (state.currentChatId == chatId) {
                    state.copy(
                        chats = chats,
                        messages = emptyList(),
                        currentChatId = null,
                        replyError = null,
                        editingMessageIndex = null,
                    )
                } else {
                    state.copy(chats = chats)
                }
            }
        }
    }

    /**
     * Runs [change] on the storage thread and lists the chats it returns. A change that cannot be written is dropped.
     */
    private fun changeSavedChats(change: (ChatHistoryRepository) -> List<ChatSummary>) {
        viewModelScope.launch {
            val chats = try {
                withContext(storageDispatcher) { change(chatHistoryRepository) }
            } catch (failure: IOException) {
                return@launch
            }
            _uiState.update { it.copy(chats = chats) }
        }
    }

    /**
     * Selects [model] as the model that answers chat messages, replacing any model selected before, and saves it as the
     * model new chats start with. An open chat records it too, so the chat opens with it again. Its reasoning and
     * sampling settings are the ones saved the last time it was used, or its API defaults when none are saved. Its
     * providers are loaded, and the provider picked for it the last time it was used is kept.
     */
    fun onModelSelect(model: OpenRouterModel) {
        settingsRepository.saveSelectedModel(model)
        settingsRepository.saveSelectedModelFromCatalog(true)
        _uiState.update { it.withSelectedModel(model) }
        loadModelProviders()
        loadImageEndpointParameters()
        // The open chat keeps the model picked in it, so the chat opens with that model again.
        _uiState.value.currentChatId?.let { chatId -> changeSavedChats { it.setChatModel(chatId, model) } }
    }

    /**
     * Shows [model] for the open conversation, without saving it as the model new chats start with. Does nothing when
     * it is already selected.
     */
    private fun showModel(model: OpenRouterModel?) {
        if (_uiState.value.selectedModel?.id == model?.id) {
            _uiState.update { it.copy(audioParameterValues = audioSettingsFor(model)) }
            loadImageEndpointParameters()
            return
        }
        _uiState.update { it.withSelectedModel(model) }
        loadModelProviders()
        loadImageEndpointParameters()
    }

    /** This state with [model] selected and the settings it was last used with. A null [model] clears the selection. */
    private fun MainUiState.withSelectedModel(model: OpenRouterModel?): MainUiState {
        val reasoning = reasoningSettingsFor(model)
        return copy(
            selectedModel = model,
            reasoningEnabled = reasoning.enabled,
            reasoningEffort = reasoning.effort,
            sampling = samplingSettingsFor(model),
            videoParameterValues = videoSettingsFor(model),
            imageParameterValues = imageSettingsFor(model),
            audioParameterValues = audioSettingsFor(model),
            modelProviders = emptyList(),
            providerTag = model?.let { settingsRepository.loadModelProvider(it.id) },
        )
    }

    /** Clears the selected model, so the next send asks for one. */
    fun onModelRemove() {
        settingsRepository.saveSelectedModel(null)
        _uiState.update {
            it.copy(
                selectedModel = null,
                modelProviders = emptyList(),
                videoParameterValues = emptyMap(),
                imageParameterValues = emptyMap(),
                audioParameterValues = emptyMap(),
            )
        }
    }

    /**
     * Picks [provider] for the selected model, or OpenRouter's choice when it is null, and saves its tag for that
     * model. Does nothing when no model is selected.
     */
    fun onProviderChange(provider: ModelProvider?) {
        val model = _uiState.value.selectedModel ?: return
        settingsRepository.saveModelProvider(model.id, provider?.tag)
        _uiState.update { it.copy(providerTag = provider?.tag) }
    }

    private fun loadImageEndpointParameters() {
        imageEndpointParametersJob?.cancel()
        val model = _uiState.value.selectedModel ?: return
        if (!model.supportsTextToImageGeneration || model.supportsVideoGeneration) return
        val modelId = model.id
        imageEndpointParametersJob = viewModelScope.launch {
            val endpointParameters = try {
                modelsRepository.loadImageEndpointParameters(modelId)
            } catch (error: IOException) {
                return@launch
            } catch (error: SerializationException) {
                return@launch
            }
            val savedImageValues = settingsRepository.loadModelImageSettings(modelId).values
            _uiState.update { state ->
                val selected = state.selectedModel
                if (selected == null || selected.id != modelId) return@update state
                val capabilities = selected.imageGeneration ?: return@update state
                val updatedModel = selected.copy(
                    imageGeneration = capabilities.copy(
                        singleImageOnly = endpointParameters.singleImageOnly,
                        endpointParameterRanges = endpointParameters.parameterRanges,
                        endpointDescriptors = endpointParameters.descriptors,
                    ),
                )
                val restoredEndpointValues = savedImageValues.filterKeys {
                    (it in endpointParameters.parameterRanges || it in endpointParameters.descriptors) &&
                        it in updatedModel.imageParameters
                }
                state.copy(
                    selectedModel = updatedModel,
                    imageParameterValues = state.imageParameterValues + restoredEndpointValues,
                )
            }
        }
    }

    /**
     * Loads the providers of the selected model into the provider menu. A model whose endpoints cannot be read has no
     * providers, so the menu offers only OpenRouter's choice. The result is dropped when another model was selected
     * meanwhile.
     */
    private fun loadModelProviders() {
        val modelId = _uiState.value.selectedModel?.id ?: return
        viewModelScope.launch {
            val providers = try {
                modelsRepository.loadProviders(modelId)
            } catch (error: IOException) {
                return@launch
            } catch (error: SerializationException) {
                return@launch
            }
            _uiState.update { state ->
                if (state.selectedModel?.id == modelId) state.copy(modelProviders = providers) else state
            }
        }
    }
}

/**
 * The title of a chat that the model did not name: the first message the user sent, on one line and shortened. The chat
 * title tool replaces it when the model calls it.
 */
internal fun chatTitle(messages: List<ChatMessage>): String =
    shortTitle(messages.firstOrNull { it.role == ChatRole.USER }?.content.orEmpty())
