package com.example.aichat.ui.main

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import com.example.aichat.data.audio.AudioGenerationService
import com.example.aichat.data.audio.AudioRecorder
import com.example.aichat.data.audio.AudioSpeechRequest
import com.example.aichat.data.audio.AudioSpeechResult
import com.example.aichat.data.audio.AudioTranscriptionRequest
import com.example.aichat.data.audio.AudioTranscriptionService
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatHistoryRepository
import com.example.aichat.data.chat.ChatInterruptedException
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import com.example.aichat.data.chat.ChatService
import com.example.aichat.data.chat.ChatStreamException
import com.example.aichat.data.chat.MediaRead
import com.example.aichat.data.chat.PictureSize
import com.example.aichat.data.chat.SavedChat
import com.example.aichat.data.image.ImageGenerationRequest
import com.example.aichat.data.image.ImageGenerationResult
import com.example.aichat.data.image.ImageGenerationService
import com.example.aichat.data.models.AudioGenerationCapabilities
import com.example.aichat.data.models.ImageGenerationCapabilities
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.ModalityDescriptor
import com.example.aichat.data.models.ModelProvider
import com.example.aichat.data.models.ModelReasoning
import com.example.aichat.data.models.ModelsTransport
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.models.VideoGenerationCapabilities
import com.example.aichat.data.settings.DefaultWebFetchMaxContentTokens
import com.example.aichat.data.settings.DefaultWebFetchMaxUses
import com.example.aichat.data.settings.FileParserEngine
import com.example.aichat.data.settings.MaxWebSearchResults
import com.example.aichat.data.settings.ModelAudioSettings
import com.example.aichat.data.settings.ModelImageSettings
import com.example.aichat.data.settings.ModelSamplingSettings
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.WebFetchEngine
import com.example.aichat.data.settings.WebSearchContextSize
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.data.settings.WebSearchMode
import com.example.aichat.data.settings.WebSearchModeCatalog
import com.example.aichat.data.settings.testSecretCipher
import com.example.aichat.data.video.VideoGenerationRequest
import com.example.aichat.data.video.VideoGenerationService
import com.example.aichat.data.video.VideoJob
import com.example.aichat.data.video.VideoJobStatus
import com.example.aichat.ui.audio.AudioGenerationError
import com.example.aichat.ui.components.pngBytes
import com.example.aichat.ui.components.pngDataUrl
import com.example.aichat.ui.generation.GenerationParameterErrorReason
import com.example.aichat.ui.image.ImageGenerationError
import com.example.aichat.ui.image.isImageParameterApplicable
import com.example.aichat.ui.reply.GeneratedImage
import com.example.aichat.ui.reply.GeneratedImageInfo
import com.example.aichat.ui.reply.asBlock
import com.example.aichat.ui.reply.cachedGeneratedImage
import com.example.aichat.ui.reply.generatedImageOfBlock
import com.example.aichat.ui.reply.toJson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.Base64
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class MainViewModelTest {

    private val preferences = RuntimeEnvironment.getApplication()
        .getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE)
    private val settings = SettingsRepository(preferences, testSecretCipher())
    private val chatService = FakeChatService()
    private val chatDirectory = File(RuntimeEnvironment.getApplication().filesDir, "chats")
    private val attachments = ChatAttachments(File(RuntimeEnvironment.getApplication().filesDir, "attachments"))
    private lateinit var viewModel: MainViewModel

    @Before
    fun saveKey() {
        chatDirectory.deleteRecursively()
        settings.saveOpenRouterKey("sk-test")
        viewModel = newViewModel()
    }

    /** Saves and loads run on the test thread, so each call finishes before the next line runs. */
    private fun newViewModel(
        settingsRepository: SettingsRepository = settings,
        random: Random = Random.Default,
        modelsTransport: ModelsTransport = CatalogTransport(EmptyCatalog),
        storageDispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
        readMedia: (Uri) -> MediaRead = { uri -> readyPicture("${uri.lastPathSegment}") },
        videoService: VideoGenerationService? = null,
        imageService: ImageGenerationService? = null,
        audioService: AudioGenerationService? = null,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        videoPollDelay: suspend (Long) -> Unit = {},
        transcriptionService: AudioTranscriptionService? = null,
        recordingDirectory: File? = null,
        recorderFactory: () -> AudioRecorder = { error("Unexpected recorder") },
    ) = MainViewModel(
        settingsRepository,
        chatService,
        ChatHistoryRepository(chatDirectory, attachments),
        ModelsRepository(settingsRepository, modelsTransport),
        readMedia,
        attachments,
        random,
        storageDispatcher = storageDispatcher,
        imageDispatcher = Dispatchers.Unconfined,
        videoService = videoService,
        imageService = imageService,
        audioService = audioService,
        savedStateHandle = savedStateHandle,
        videoWorkDispatcher = Dispatchers.Unconfined,
        videoPollDelay = videoPollDelay,
        transcriptionService = transcriptionService,
        recordingDirectory = recordingDirectory,
        recorderFactory = recorderFactory,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun withControlledMain(block: (TestCoroutineScheduler) -> Unit) {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            block(dispatcher.scheduler)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun newVoiceViewModel(
        recorder: AudioRecorder,
        transcriptionService: AudioTranscriptionService,
    ) = newViewModel(
        transcriptionService = transcriptionService,
        recordingDirectory = File(RuntimeEnvironment.getApplication().filesDir, "test-recordings").apply {
            deleteRecursively()
            mkdirs()
        },
        recorderFactory = { recorder },
    )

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
    fun voiceTranscriptionUsesTheMicrophoneModelAndAppendsToTheDraft() {
        val recorder = FakeAudioRecorder()
        val transcription = FakeAudioTranscriptionService().apply { result = "  from microphone  " }
        settings.saveAudioModel(OpenRouterModel(id = "microphone-model"))
        viewModel = newVoiceViewModel(recorder, transcription)
        viewModel.onInputChange("Draft")

        viewModel.onStartRecording()
        assertEquals(VoiceInputStatus.Recording, viewModel.uiState.value.voiceInput.status)
        viewModel.onStopRecording()

        assertEquals("Draft from microphone", viewModel.uiState.value.inputText)
        assertEquals(VoiceInputStatus.Idle, viewModel.uiState.value.voiceInput.status)
        val request = transcription.requests.single()
        assertEquals("sk-test", request.apiKey)
        assertEquals("microphone-model", request.modelId)
        assertEquals("m4a", request.file.extension)
        assertTrue(request.bytes.isNotEmpty())
        assertFalse(request.file.exists())
    }

    @Test
    fun recordingDoesNotStartWithoutAMicrophoneModel() {
        val recorder = FakeAudioRecorder()
        viewModel = newVoiceViewModel(recorder, FakeAudioTranscriptionService())

        viewModel.onStartRecording()

        assertEquals(ReplyError.NoMicrophoneModelSelected, viewModel.uiState.value.replyError)
        assertEquals(0, recorder.starts)
        assertEquals(VoiceInputStatus.Idle, viewModel.uiState.value.voiceInput.status)
    }

    @Test
    fun recordingBlocksRepliesAndMessageMutations() {
        val recorder = FakeAudioRecorder()
        val transcription = FakeAudioTranscriptionService()
        settings.saveAudioModel(OpenRouterModel(id = "microphone-model"))
        viewModel = newVoiceViewModel(recorder, transcription)
        viewModel.onModelSelect(CLAUDE)
        viewModel.onInputChange("Hello")
        viewModel.onSend()
        val messages = viewModel.uiState.value.messages
        viewModel.onInputChange("Draft")
        viewModel.onStartRecording()

        viewModel.onSend()
        viewModel.onNewChat()
        viewModel.onRetryReply()
        viewModel.onDeleteReply()
        viewModel.onDeleteMessage(0)
        viewModel.onEditMessage(0)

        assertEquals(1, chatService.requests.size)
        assertEquals(messages, viewModel.uiState.value.messages)
        assertEquals("Draft", viewModel.uiState.value.inputText)
        assertEquals(VoiceInputStatus.Recording, viewModel.uiState.value.voiceInput.status)
        viewModel.onHostStop()
        assertTrue(transcription.requests.isEmpty())
    }

    @Test
    fun transcriptionFailurePreservesTheDraft() {
        val recorder = FakeAudioRecorder()
        val transcription = FakeAudioTranscriptionService().apply {
            failure = IOException("broken")
        }
        settings.saveAudioModel(OpenRouterModel(id = "microphone-model"))
        viewModel = newVoiceViewModel(recorder, transcription)
        viewModel.onInputChange("Draft")
        viewModel.onStartRecording()

        viewModel.onStopRecording()

        assertEquals("Draft", viewModel.uiState.value.inputText)
        assertEquals(ReplyError.TranscriptionFailed("broken"), viewModel.uiState.value.replyError)
        assertEquals(VoiceInputStatus.Idle, viewModel.uiState.value.voiceInput.status)
    }

    @Test
    fun microphonePermissionDeniedShowsAnError() {
        viewModel.onMicrophonePermissionDenied()

        assertEquals(ReplyError.MicrophonePermissionDenied, viewModel.uiState.value.replyError)
    }

    @Test
    fun noMediaIsPickedInitially() {
        assertTrue(viewModel.uiState.value.pickedMedia.isEmpty())
    }

    @Test
    fun onMediaSelectedAddsTheMediaAfterTheMediaPickedBefore() {
        val first = Uri.parse("content://media/picker/0/item/1")
        val second = Uri.parse("content://media/picker/0/item/2")
        val third = Uri.parse("content://media/picker/0/item/3")

        viewModel.onMediaSelected(listOf(first))
        viewModel.onMediaSelected(listOf(second, third))

        assertEquals(listOf(first, second, third), viewModel.uiState.value.pickedMedia)
    }

    @Test
    fun onMediaSelectedListsAnItemOnlyOnce() {
        val first = Uri.parse("content://media/picker/0/item/1")
        val second = Uri.parse("content://media/picker/0/item/2")
        val third = Uri.parse("content://media/picker/0/item/3")

        viewModel.onMediaSelected(listOf(first, second))
        viewModel.onMediaSelected(listOf(second, third))

        assertEquals(listOf(first, second, third), viewModel.uiState.value.pickedMedia)
    }

    @Test
    fun onMediaRemovedRemovesOnlyThatItem() {
        val first = Uri.parse("content://media/picker/0/item/1")
        val second = Uri.parse("content://media/picker/0/item/2")
        val third = Uri.parse("content://media/picker/0/item/3")
        viewModel.onMediaSelected(listOf(first, second, third))

        viewModel.onMediaRemoved(second)

        assertEquals(listOf(first, third), viewModel.uiState.value.pickedMedia)
    }

    @Test
    fun addModelSheetIsClosedInitially() {
        assertFalse(viewModel.uiState.value.addModelOpen)
    }

    @Test
    fun onAddModelOpenChangeOpensAndClosesTheSheet() {
        viewModel.onAddModelOpenChange(true)
        assertTrue(viewModel.uiState.value.addModelOpen)

        viewModel.onAddModelOpenChange(false)
        assertFalse(viewModel.uiState.value.addModelOpen)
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
        assertNull(viewModel.uiState.value.selectedModel)
    }

    @Test
    fun selectingAModelSelectsIt() {
        viewModel.onModelSelect(GPT)

        assertEquals(GPT, viewModel.uiState.value.selectedModel)
    }

    @Test
    fun selectingAModelReplacesTheModelSelectedBefore() {
        viewModel.onModelSelect(CLAUDE)
        viewModel.onModelSelect(GPT)

        assertEquals(GPT, viewModel.uiState.value.selectedModel)
    }

    @Test
    fun removingTheSelectedModelClearsIt() {
        viewModel.onModelSelect(GPT)
        viewModel.onModelRemove()

        assertNull(viewModel.uiState.value.selectedModel)
    }

    @Test
    fun theSelectedModelIsSavedForTheNextLaunch() {
        viewModel.onModelSelect(GPT)
        viewModel.onModelSelect(CLAUDE)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertEquals(CLAUDE, nextLaunch.uiState.value.selectedModel)
    }

    @Test
    fun aRemovedSelectionIsNotRestoredOnTheNextLaunch() {
        viewModel.onModelSelect(GPT)
        viewModel.onModelRemove()

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertNull(nextLaunch.uiState.value.selectedModel)
    }

    @Test
    fun aSelectionSavedBeforeTheCatalogListedItsParametersTakesTheCatalogEntry() {
        settings.saveSelectedModel(GPT)
        val transport = CatalogTransport(catalogOf(GPT.copy(supportedParameters = listOf("tools"))))

        val nextLaunch = newViewModel(modelsTransport = transport)

        assertTrue(nextLaunch.uiState.value.selectedModel!!.supportsTools)
        assertTrue(SettingsRepository(preferences, testSecretCipher()).loadSelectedModel()!!.supportsTools)
    }

    @Test
    fun aSavedSelectionIsKeptWhenTheCatalogCannotBeRead() {
        settings.saveSelectedModel(GPT)

        val offline = newViewModel(modelsTransport = CatalogTransport(null))

        assertEquals(GPT, offline.uiState.value.selectedModel)
    }

    @Test
    fun aSelectionSavedBeforeTheCatalogListedItsReasoningTakesTheCatalogEntryOnlyOnce() {
        settings.saveSelectedModel(GPT.copy(supportedParameters = listOf("tools")))
        val catalog = catalogOf(GPT.copy(supportedParameters = listOf("tools"), reasoning = MANDATORY))
        val transport = CatalogTransport(catalog)

        val nextLaunch = newViewModel(modelsTransport = transport)

        assertTrue(nextLaunch.uiState.value.reasoningMandatory)
        assertTrue(SettingsRepository(preferences, testSecretCipher()).loadSelectedModel()!!.reasoningMandatory)
        val later = CatalogTransport(EmptyCatalog)
        newViewModel(modelsTransport = later)
        assertEquals(0, later.requests)
    }

    @Test
    fun theCatalogIsNotReadForASelectionTakenFromIt() {
        settings.saveSelectedModel(GPT.copy(supportedParameters = listOf("tools"), reasoning = MANDATORY))
        settings.saveSelectedModelFromCatalog(true)
        val transport = CatalogTransport(EmptyCatalog)

        newViewModel(modelsTransport = transport)

        assertEquals(0, transport.requests)
    }

    @Test
    fun subtitleSeedIsPickedWhenTheViewModelIsCreated() {
        val seededViewModel = newViewModel(random = Random(42))

        assertEquals(Random(42).nextInt(), seededViewModel.uiState.value.subtitleSeed)
    }

    @Test
    fun inputChangesKeepTheSubtitleSeed() {
        val seededViewModel = newViewModel(random = Random(42))
        val seed = seededViewModel.uiState.value.subtitleSeed

        seededViewModel.onInputChange("hello")

        assertEquals(seed, seededViewModel.uiState.value.subtitleSeed)
    }

    @Test
    fun sendingAddsTheUserMessageAndStreamsTheReplyIntoTheConversation() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hel", "lo")

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Hello", modelName = "GPT-4o")), state.messages)
        assertEquals("", state.inputText)
        assertFalse(state.replying)
        assertNull(state.replyError)
    }

    @Test
    fun eachReplyKeepsTheNameOfTheModelThatGeneratedIt() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        viewModel.onModelSelect(CLAUDE)
        chatService.reply = flowOf("Bonjour")

        viewModel.onInputChange("More")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(
            listOf("GPT-4o", "Claude Sonnet 4.5"),
            state.messages.filter { it.role == ChatRole.ASSISTANT }.map { it.modelName },
        )
        assertEquals(state.messages, savedMessagesOf(state.chats.single().id))
    }

    @Test
    fun stoppingKeepsTheTextReceivedSoFarAndSavesTheChat() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flow {
            emit("Hel")
            awaitCancellation()
        }

        viewModel.onInputChange("Hi")
        viewModel.onSend()
        assertTrue(viewModel.uiState.value.replying)

        viewModel.onStopReply()

        val state = viewModel.uiState.value
        assertEquals(listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Hel", modelName = "GPT-4o")), state.messages)
        assertFalse(state.replying)
        assertNull(state.replyError)
        assertEquals(state.messages, savedMessagesOf(state.chats.single().id))
    }

    @Test
    fun stoppingBeforeAnyTextArrivesLeavesNoEmptyReply() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flow { awaitCancellation() }

        viewModel.onInputChange("Hi")
        viewModel.onSend()
        viewModel.onStopReply()

        val state = viewModel.uiState.value
        assertEquals(listOf(USER_HI), state.messages)
        assertFalse(state.replying)
    }

    @Test
    fun stoppingWhenNoReplyIsStreamingDoesNothing() {
        viewModel.onStopReply()

        assertEquals(emptyList<ChatMessage>(), viewModel.uiState.value.messages)
        assertFalse(viewModel.uiState.value.replying)
    }

    @Test
    fun theRequestGoesToTheSelectedModelWithTheSavedKey() {
        viewModel.onModelSelect(CLAUDE)

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val request = chatService.requests.single()
        assertEquals("sk-test", request.apiKey)
        assertEquals(CLAUDE.id, request.model)
        assertEquals(listOf(USER_HI), request.messages)
    }

    @Test
    fun theRequestAllowsToolsForAModelThatListsThem() {
        viewModel.onModelSelect(GPT.copy(supportedParameters = listOf("tools")))

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertTrue(chatService.requests.single().supportsTools)
    }

    @Test
    fun theRequestOffersNoToolsToAModelThatDoesNotListThem() {
        viewModel.onModelSelect(GPT)

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertFalse(chatService.requests.single().supportsTools)
    }

    @Test
    fun theRequestAsksForWebSearchOnlyWhenItIsEnabled() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        assertFalse(chatService.requests.single().webSearch)

        viewModel.onWebSearchChange(true)
        viewModel.onInputChange("Again")
        viewModel.onSend()

        assertTrue(chatService.requests.last().webSearch)
    }

    @Test
    fun aFollowUpSendsTheWholeConversationSoFar() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        viewModel.onInputChange("More")
        viewModel.onSend()

        assertEquals(
            listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Hello", modelName = "GPT-4o"), ChatMessage(ChatRole.USER, "More")),
            chatService.requests.last().messages,
        )
    }

    @Test
    fun aFollowUpSendsExactlyTheLastTenMessagesWhenChatMemoryIsTen() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        repeat(6) { index ->
            viewModel.onInputChange("Message $index")
            viewModel.onSend()
        }
        viewModel.onChatMemoryChange(10)

        viewModel.onInputChange("Latest")
        viewModel.onSend()

        val request = chatService.requests.last()
        assertEquals(10, request.messages.size)
        assertEquals(
            listOf(
                "Hello",
                "Message 2",
                "Hello",
                "Message 3",
                "Hello",
                "Message 4",
                "Hello",
                "Message 5",
                "Hello",
                "Latest",
            ),
            request.messages.map { it.content },
        )
        val state = viewModel.uiState.value
        assertEquals(14, state.messages.size)
        assertEquals("Message 0", state.messages.first().content)
        assertEquals(state.messages, savedMessagesOf(state.chats.single().id))
    }

    @Test
    fun infiniteChatMemoryRestoresTheWholeConversation() {
        viewModel.onModelSelect(GPT)
        viewModel.onChatMemoryChange(1)
        viewModel.onInputChange("First")
        viewModel.onSend()
        viewModel.onInputChange("Second")
        viewModel.onSend()
        assertEquals(listOf("Second"), chatService.requests.last().messages.map { it.content })

        viewModel.onChatMemoryChange(null)
        viewModel.onInputChange("Third")
        viewModel.onSend()

        assertEquals(
            listOf("First", "Hello", "Second", "Hello", "Third"),
            chatService.requests.last().messages.map { it.content },
        )
    }

    @Test
    fun retryingUsesTheSameLimitedChatMemory() {
        viewModel.onModelSelect(GPT)
        viewModel.onChatMemoryChange(2)
        viewModel.onInputChange("First")
        viewModel.onSend()
        viewModel.onInputChange("Second")
        viewModel.onSend()
        val limitedRequest = chatService.requests.last().messages
        chatService.reply = flowOf("Again")

        viewModel.onRetryReply()

        assertEquals(listOf("Hello", "Second"), limitedRequest.map { it.content })
        assertEquals(limitedRequest, chatService.requests.last().messages)
    }

    @Test
    fun retryingReplacesTheLastReplyAndSavesTheNewOne() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("First")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        chatService.reply = flowOf("Second")

        viewModel.onRetryReply()

        val state = viewModel.uiState.value
        assertEquals(listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Second", modelName = "GPT-4o")), state.messages)
        assertEquals(2, chatService.requests.size)
        assertEquals(listOf(USER_HI), chatService.requests.last().messages)
        assertFalse(chatService.requests.last().nameChat)
        assertFalse(state.replying)
        assertEquals(state.messages, savedMessagesOf(state.chats.single().id))
    }

    @Test
    fun retryingAfterAFailureBeforeAnyReplyTextResendsThePrompt() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flow { throw ChatStreamException("Rate limit exceeded") }
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        chatService.reply = flowOf("Second")

        viewModel.onRetryReply()

        val state = viewModel.uiState.value
        assertEquals(listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Second", modelName = "GPT-4o")), state.messages)
        assertEquals(2, chatService.requests.size)
        assertEquals(listOf(USER_HI), chatService.requests.last().messages)
        assertNull(state.replyError)
        assertFalse(state.replying)
    }

    @Test
    fun retryingWhenTheLastMessageIsAUserWithoutAnErrorDoesNothing() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        chatService.reply = flowOf()
        viewModel.onInputChange("More")
        viewModel.onSend()
        val messages = viewModel.uiState.value.messages

        viewModel.onRetryReply()

        assertEquals(messages, viewModel.uiState.value.messages)
        assertEquals(2, chatService.requests.size)
    }

    @Test
    fun deletingTheLastReplyRemovesOnlyItAndSavesTheChat() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        viewModel.onDeleteReply()

        val state = viewModel.uiState.value
        assertEquals(listOf(USER_HI), state.messages)
        assertNull(state.replyError)
        assertEquals(state.messages, savedMessagesOf(state.chats.single().id))
        assertEquals(1, chatService.requests.size)
    }

    @Test
    fun replyActionsAreIgnoredWhileAReplyIsStreaming() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flow {
            emit("Partial")
            awaitCancellation()
        }
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val messages = viewModel.uiState.value.messages

        viewModel.onRetryReply()
        viewModel.onDeleteReply()

        assertEquals(messages, viewModel.uiState.value.messages)
        assertTrue(viewModel.uiState.value.replying)
        assertEquals(1, chatService.requests.size)
        viewModel.onStopReply()
    }

    @Test
    fun editingASentMessageLoadsItsTextIntoTheDraft() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val messages = viewModel.uiState.value.messages
        val media = Uri.parse("content://media/picker/0/item/draft")
        viewModel.onMediaSelected(listOf(media))
        viewModel.onInputChange("Draft")

        viewModel.onEditMessage(0)

        val state = viewModel.uiState.value
        assertEquals("Hi", state.inputText)
        assertEquals(0, state.editingMessageIndex)
        assertEquals(messages, state.messages)
        assertEquals(listOf(media), state.pickedMedia)
        assertEquals("Hi", settings.loadInputDrafts()[state.currentChatId])
    }

    @Test
    fun sendingAnEditedMessageReplacesItAndRegeneratesItsReply() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("First answer")
        viewModel.onInputChange("First")
        viewModel.onSend()
        chatService.reply = flowOf("Second answer")
        viewModel.onInputChange("Second")
        viewModel.onSend()
        viewModel.onEditMessage(0)
        viewModel.onInputChange("Edited first")
        chatService.reply = flowOf("Edited answer")

        viewModel.onSend()

        val edited = ChatMessage(ChatRole.USER, "Edited first")
        val expected = listOf(edited, ChatMessage(ChatRole.ASSISTANT, "Edited answer", modelName = "GPT-4o"))
        val state = viewModel.uiState.value
        assertEquals(expected, state.messages)
        assertEquals(listOf(edited), chatService.requests.last().messages)
        assertEquals(3, chatService.requests.size)
        assertFalse(chatService.requests.last().nameChat)
        assertEquals("", state.inputText)
        assertNull(state.editingMessageIndex)
        assertEquals(expected, savedMessagesOf(state.chats.single().id))
    }

    @Test
    fun anEditedSendWithoutAModelKeepsTheConversationAndEditDraft() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val messages = viewModel.uiState.value.messages
        viewModel.onModelRemove()
        viewModel.onEditMessage(0)
        viewModel.onInputChange("Edited")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.NoModelSelected, state.replyError)
        assertEquals(messages, state.messages)
        assertEquals("Edited", state.inputText)
        assertEquals(0, state.editingMessageIndex)
        assertEquals(1, chatService.requests.size)
    }

    @Test
    fun openingAnotherChatCancelsThePendingEdit() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("First answer")
        viewModel.onInputChange("First")
        viewModel.onSend()
        val firstChatId = requireNotNull(viewModel.uiState.value.currentChatId)
        viewModel.onNewChat()
        chatService.reply = flowOf("Second answer")
        viewModel.onInputChange("Second")
        viewModel.onSend()
        val secondChatId = requireNotNull(viewModel.uiState.value.currentChatId)
        viewModel.onChatSelect(firstChatId)
        viewModel.onEditMessage(0)

        viewModel.onChatSelect(secondChatId)

        assertNull(viewModel.uiState.value.editingMessageIndex)
        chatService.reply = flowOf("Follow-up answer")
        viewModel.onInputChange("Follow-up")
        viewModel.onSend()
        assertEquals(
            listOf(
                ChatMessage(ChatRole.USER, "Second"),
                ChatMessage(ChatRole.ASSISTANT, "Second answer", modelName = "GPT-4o"),
                ChatMessage(ChatRole.USER, "Follow-up"),
                ChatMessage(ChatRole.ASSISTANT, "Follow-up answer", modelName = "GPT-4o"),
            ),
            viewModel.uiState.value.messages,
        )
    }

    @Test
    fun deletingAMiddleSentMessageRemovesOnlyItAndSavesTheChat() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        listOf("First", "Second", "Third").forEach { text ->
            viewModel.onInputChange(text)
            viewModel.onSend()
        }
        val before = viewModel.uiState.value.messages

        viewModel.onDeleteMessage(2)

        val state = viewModel.uiState.value
        val expected = before.filterIndexed { index, _ -> index != 2 }
        assertEquals(expected, state.messages)
        assertEquals(expected, savedMessagesOf(state.chats.single().id))
        assertEquals(3, chatService.requests.size)
    }

    @Test
    fun retryingPreservesTheDraftWithoutDuplicatingTheSentMessage() {
        viewModel.onModelSelect(VISION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/sent")))
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val originalMessages = viewModel.uiState.value.messages
        val draftMedia = Uri.parse("content://media/picker/0/item/draft")
        viewModel.onMediaSelected(listOf(draftMedia))
        viewModel.onInputChange("Draft")
        chatService.reply = flowOf("Again")

        viewModel.onRetryReply()

        val history = originalMessages.dropLast(1)
        val state = viewModel.uiState.value
        assertEquals(history, chatService.requests.last().messages)
        assertEquals(history + ChatMessage(ChatRole.ASSISTANT, "Again", modelName = "Gemini 3 Flash"), state.messages)
        assertEquals("Draft", state.inputText)
        assertEquals(listOf(draftMedia), state.pickedMedia)
        assertEquals(2, chatService.requests.size)
        assertEquals(1, chatService.uploads.size)
        assertEquals(state.messages, savedMessagesOf(state.chats.single().id))
    }

    @Test
    fun retryingWithoutAModelKeepsTheConversationAndReportsTheProblem() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val messages = viewModel.uiState.value.messages
        viewModel.onModelRemove()

        viewModel.onRetryReply()

        assertEquals(ReplyError.NoModelSelected, viewModel.uiState.value.replyError)
        assertEquals(messages, viewModel.uiState.value.messages)
        assertEquals(1, chatService.requests.size)
    }

    @Test
    fun sentMessageActionsIgnoreInvalidIndexesAndAssistantMessages() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        viewModel.onInputChange("Draft")
        val messages = viewModel.uiState.value.messages

        listOf(-1, 1, 99).forEach { index ->
            viewModel.onEditMessage(index)
            viewModel.onDeleteMessage(index)
        }

        assertEquals("Draft", viewModel.uiState.value.inputText)
        assertEquals(messages, viewModel.uiState.value.messages)
        assertEquals(1, chatService.requests.size)
    }

    @Test
    fun sentMessageActionsAreIgnoredWhileARetryIsStreaming() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        chatService.reply = flow {
            emit("Partial")
            awaitCancellation()
        }
        viewModel.onRetryReply()
        val messages = viewModel.uiState.value.messages
        val input = viewModel.uiState.value.inputText

        viewModel.onEditMessage(0)
        viewModel.onDeleteMessage(0)
        viewModel.onRetryReply()

        assertEquals(messages, viewModel.uiState.value.messages)
        assertEquals(input, viewModel.uiState.value.inputText)
        assertTrue(viewModel.uiState.value.replying)
        assertEquals(2, chatService.requests.size)
        viewModel.onStopReply()
    }

    @Test
    fun blankInputIsNotSent() {
        viewModel.onModelSelect(GPT)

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
        viewModel.onModelSelect(GPT)

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.MissingApiKey, state.replyError)
        assertEquals("Hi", state.inputText)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun pickedImagesAreSentAsDataUrlsAfterTheTextInTheUserMessage() {
        viewModel.onModelSelect(VISION)
        val first = Uri.parse("content://media/picker/0/item/1")
        val second = Uri.parse("content://media/picker/0/item/2")
        viewModel.onMediaSelected(listOf(first, second))

        viewModel.onInputChange("What is this?")
        viewModel.onSend()

        val sent = chatService.requests.single().messages.single()
        assertEquals("What is this?", sent.content)
        assertEquals(
            listOf("data:image/png;base64,MQ==", "data:image/png;base64,Mg=="),
            sent.images.map(::dataUrlOf),
        )
        assertTrue(viewModel.uiState.value.pickedMedia.isEmpty())
    }

    @Test
    fun pickedPicturesAreUploadedAndSentByTheirFileIds() {
        viewModel.onModelSelect(VISION)
        viewModel.onMediaSelected(
            listOf(Uri.parse("content://media/picker/0/item/1"), Uri.parse("content://media/picker/0/item/2")),
        )

        viewModel.onInputChange("What is this?")
        viewModel.onSend()

        val sent = chatService.requests.single().messages.single()
        assertEquals(listOf("or_file_1", "or_file_2"), sent.imageFileIds)
        assertEquals(2, chatService.uploads.size)
        assertEquals(listOf("or_file_1", "or_file_2"), viewModel.uiState.value.messages.first().imageFileIds)
    }

    @Test
    fun aPictureIsUploadedOnceAndLaterRequestsNameItByItsFileId() {
        viewModel.onModelSelect(VISION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))
        viewModel.onInputChange("First")
        viewModel.onSend()

        viewModel.onInputChange("Second")
        viewModel.onSend()

        assertEquals(1, chatService.uploads.size)
        val second = chatService.requests[1].messages
        assertEquals(listOf("or_file_1"), second.first { it.images.isNotEmpty() }.imageFileIds)
    }

    @Test
    fun picturesOutsideChatMemoryAreNotUploaded() {
        viewModel.onModelSelect(VISION)
        chatService.uploadFails = true
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/old")))
        viewModel.onInputChange("First")
        viewModel.onSend()
        chatService.uploadFails = false
        viewModel.onChatMemoryChange(1)

        viewModel.onInputChange("Second")
        viewModel.onSend()

        assertTrue(chatService.uploads.isEmpty())
        assertEquals(listOf("Second"), chatService.requests.last().messages.map { it.content })
        val state = viewModel.uiState.value
        assertEquals(4, state.messages.size)
        assertEquals(listOf(null), state.messages.first().imageFileIds)
        assertEquals(state.messages, savedMessagesOf(state.chats.single().id))
    }

    @Test
    fun uploadedPictureIdsAreMergedIntoTheFullHistoryWithLimitedChatMemory() {
        viewModel.onModelSelect(VISION)
        viewModel.onInputChange("First")
        viewModel.onSend()
        viewModel.onChatMemoryChange(1)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/new")))

        viewModel.onInputChange("Second")
        viewModel.onSend()

        assertEquals(1, chatService.uploads.size)
        val state = viewModel.uiState.value
        assertEquals(4, state.messages.size)
        assertEquals("First", state.messages.first().content)
        val currentUser = state.messages[2]
        assertEquals("Second", currentUser.content)
        assertEquals(listOf("or_file_1"), currentUser.imageFileIds)
        assertEquals(listOf(currentUser), chatService.requests.last().messages)
        assertEquals(state.messages, savedMessagesOf(state.chats.single().id))
    }

    @Test
    fun withZeroDataRetentionPicturesAreNotUploadedAndAreSentAsTheirData() {
        viewModel.onModelSelect(VISION)
        viewModel.onZeroDataRetentionChange(true)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("What is this?")
        viewModel.onSend()

        assertTrue(chatService.uploads.isEmpty())
        val sent = chatService.requests.single().messages.single()
        assertTrue(sent.imageFileIds.isEmpty())
        assertEquals(listOf("data:image/png;base64,MQ=="), sent.images.map(::dataUrlOf))
    }

    @Test
    fun aPictureThatCannotBeUploadedIsSentAsItsDataAndTheSendStillHappens() {
        viewModel.onModelSelect(VISION)
        chatService.uploadFails = true
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("What is this?")
        viewModel.onSend()

        val sent = chatService.requests.single().messages.single()
        assertEquals(listOf(null), sent.imageFileIds)
        assertEquals(listOf("data:image/png;base64,MQ=="), sent.images.map(::dataUrlOf))
        assertEquals("Hello", viewModel.uiState.value.messages.last().content)
    }

    @Test
    fun aPickedPictureIsDecodedBeforeItsMessageIsAdded() {
        val picture = pngDataUrl(width = 5, height = 7)
        viewModel = newViewModel(readMedia = { ready(picture) })
        viewModel.onModelSelect(VISION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("What is this?")
        viewModel.onSend()

        val sent = viewModel.uiState.value.messages.first()
        assertNotNull(cachedSentImage(sent.images.single()))
        assertEquals(listOf(PictureSize(5, 7)), sent.imageSizes)
    }

    @Test
    fun aVideoIsSentWithThePreviewThatTheInputShowsForIt() {
        val preview = pngBytes(width = 16, height = 9)
        viewModel = newViewModel(readMedia = { ready("data:video/mp4;base64,AAAA", preview = preview) })
        viewModel.onModelSelect(VIDEO)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("What happens?")
        viewModel.onSend()

        val sent = viewModel.uiState.value.messages.first()
        assertEquals(listOf("data:video/mp4;base64,AAAA"), sent.videos.map(::dataUrlOf))
        assertEquals(
            listOf("data:image/jpeg;base64,${Base64.getEncoder().encodeToString(preview)}"),
            sent.videoPreviews.map { dataUrlOf(requireNotNull(it)) },
        )
        assertEquals(listOf(PictureSize(16, 9)), sent.videoSizes)
        assertNotNull(cachedSentImage(requireNotNull(sent.videoPreviews.single())))
    }

    @Test
    fun aVideoWithoutAPreviewIsSentWithoutOne() {
        viewModel = newViewModel(readMedia = { ready("data:video/mp4;base64,AAAA") })
        viewModel.onModelSelect(VIDEO)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("What happens?")
        viewModel.onSend()

        val sent = viewModel.uiState.value.messages.first()
        assertEquals(listOf("data:video/mp4;base64,AAAA"), sent.videos.map(::dataUrlOf))
        assertEquals(listOf(null), sent.videoPreviews)
        assertEquals(listOf(null), sent.videoSizes)
    }

    @Test
    fun aGeneratedImageIsDecodedWhenItsBlockArrivesInTheReply() {
        val image = GeneratedImage(pngDataUrl(width = 6, height = 4))
        chatService.reply = flowOf("\n\n```$GeneratedImageInfo\n${image.toJson()}\n```\n\n")

        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()

        assertNotNull(cachedGeneratedImage(image))
        assertTrue(viewModel.uiState.value.messages.last().content.contains("```$GeneratedImageInfo"))
    }

    @Test
    fun aGeneratedImageIsSavedWithTheSizeOfItsDecodedPicture() {
        val image = GeneratedImage(pngDataUrl(width = 6, height = 4))
        chatService.reply = flowOf(GeneratedImage(image.url).asBlock())

        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()

        assertEquals(
            GeneratedImage(image.url, width = 6, height = 4),
            generatedImageOfBlock(viewModel.uiState.value.messages.last().content),
        )
    }

    @Test
    fun pickedImagesAreNotSentToAModelThatCannotReadThem() {
        viewModel.onModelSelect(GPT)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("What is this?")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.ImagesNotSupported, state.replyError)
        assertEquals("What is this?", state.inputText)
        assertEquals(1, state.pickedMedia.size)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun pickedVideosAreSentAfterThePicturesOfTheUserMessage() {
        viewModel = newViewModel(readMedia = { uri ->
            if (uri.lastPathSegment == "clip") {
                ready("data:video/mp4;base64,Y2xpcA==")
            } else {
                ready("data:image/png;base64,cGhvdG8=")
            }
        })
        viewModel.onModelSelect(VIDEO)
        viewModel.onMediaSelected(
            listOf(Uri.parse("content://media/picker/0/item/clip"), Uri.parse("content://media/picker/0/item/photo")),
        )

        viewModel.onInputChange("What happens?")
        viewModel.onSend()

        val sent = chatService.requests.single().messages.single()
        assertEquals(listOf("data:image/png;base64,cGhvdG8="), sent.images.map(::dataUrlOf))
        assertEquals(listOf("data:video/mp4;base64,Y2xpcA=="), sent.videos.map(::dataUrlOf))
        assertTrue(viewModel.uiState.value.pickedMedia.isEmpty())
    }

    @Test
    fun pickedVideosAreNotSentToAModelThatCannotReadThem() {
        viewModel = newViewModel(readMedia = { ready("data:video/mp4;base64,Y2xpcA==") })
        viewModel.onModelSelect(VISION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("What happens?")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.VideosNotSupported, state.replyError)
        assertEquals("What happens?", state.inputText)
        assertEquals(1, state.pickedMedia.size)
        assertFalse(state.replying)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun aVideoLargerThanTheLimitKeepsTheTextAndSendsNothing() {
        viewModel = newViewModel(readMedia = { MediaRead.VideoTooLarge })
        viewModel.onModelSelect(VIDEO)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("What happens?")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.VideoTooLarge, state.replyError)
        assertEquals("What happens?", state.inputText)
        assertEquals(1, state.pickedMedia.size)
        assertFalse(state.replying)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun aPickedAudioFileIsSentWithItsName() {
        viewModel = newViewModel(readMedia = { ready("data:audio/wav;base64,AAAA", name = "interview.wav") })
        viewModel.onModelSelect(AUDIO)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("Summarize this")
        viewModel.onSend()

        val sent = viewModel.uiState.value.messages.first()
        assertEquals(listOf("data:audio/wav;base64,AAAA"), sent.audios.map(::dataUrlOf))
        assertEquals(listOf("interview.wav"), sent.audioNames)
        assertTrue(sent.images.isEmpty())
        assertTrue(viewModel.uiState.value.pickedMedia.isEmpty())
    }

    @Test
    fun pickedAudioIsNotSentToAModelThatCannotReadIt() {
        viewModel = newViewModel(readMedia = { ready("data:audio/mpeg;base64,AAAA", name = "song.mp3") })
        viewModel.onModelSelect(VIDEO)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("Summarize this")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.AudioNotSupported, state.replyError)
        assertEquals("Summarize this", state.inputText)
        assertEquals(1, state.pickedMedia.size)
        assertFalse(state.replying)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun aPickedDocumentIsSentWithItsName() {
        viewModel = newViewModel(readMedia = { ready("data:application/pdf;base64,AAAA", name = "report.pdf") })
        viewModel.onModelSelect(FILE_MODEL)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("Summarize this")
        viewModel.onSend()

        val sent = viewModel.uiState.value.messages.first()
        assertEquals(listOf("data:application/pdf;base64,AAAA"), sent.files.map(::dataUrlOf))
        assertEquals(listOf("report.pdf"), sent.fileNames)
        assertTrue(sent.images.isEmpty())
        assertTrue(sent.audios.isEmpty())
        assertTrue(viewModel.uiState.value.pickedMedia.isEmpty())
    }

    @Test
    fun aPickedDocumentIsNotSentToAModelThatCannotReadFiles() {
        viewModel = newViewModel(readMedia = { ready("data:application/pdf;base64,AAAA", name = "report.pdf") })
        viewModel.onModelSelect(VISION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("Summarize this")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.FilesNotSupported, state.replyError)
        assertEquals("Summarize this", state.inputText)
        assertEquals(1, state.pickedMedia.size)
        assertFalse(state.replying)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun aDocumentLargerThanTheLimitKeepsTheTextAndSendsNothing() {
        viewModel = newViewModel(readMedia = { MediaRead.FileTooLarge })
        viewModel.onModelSelect(FILE_MODEL)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("Summarize this")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.FileTooLarge, state.replyError)
        assertEquals("Summarize this", state.inputText)
        assertEquals(1, state.pickedMedia.size)
        assertFalse(state.replying)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun anAudioFileLargerThanTheLimitKeepsTheTextAndSendsNothing() {
        viewModel = newViewModel(readMedia = { MediaRead.AudioTooLarge })
        viewModel.onModelSelect(AUDIO)
        viewModel.onMediaSelected(listOf(Uri.parse("content://media/picker/0/item/1")))

        viewModel.onInputChange("Summarize this")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.AudioTooLarge, state.replyError)
        assertEquals("Summarize this", state.inputText)
        assertEquals(1, state.pickedMedia.size)
        assertFalse(state.replying)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun anUnreadableImageKeepsTheTextAndThePickedItemsAndSendsNothing() {
        val unreadable = Uri.parse("content://media/picker/0/item/9")
        viewModel = newViewModel(readMedia = { MediaRead.Unreadable })
        viewModel.onModelSelect(VISION)
        viewModel.onMediaSelected(listOf(unreadable))

        viewModel.onInputChange("What is this?")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.UnreadableImage, state.replyError)
        assertEquals("What is this?", state.inputText)
        assertEquals(listOf(unreadable), state.pickedMedia)
        assertTrue(state.messages.isEmpty())
        assertFalse(state.replying)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun anInterruptedReplyKeepsTheTextReceivedAndSaysSo() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flow {
            emit("Par")
            throw ChatInterruptedException()
        }

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Par", modelName = "GPT-4o")), state.messages)
        assertEquals(ReplyError.Interrupted, state.replyError)
        assertFalse(state.replying)
    }

    @Test
    fun aFailedReplyReportsTheMessageAndLeavesNoEmptyReply() {
        viewModel.onModelSelect(GPT)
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
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf()

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertEquals(listOf(USER_HI), viewModel.uiState.value.messages)
        assertNull(viewModel.uiState.value.replyError)
    }

    @Test
    fun sendingIsIgnoredWhileAReplyIsStreaming() {
        viewModel.onModelSelect(GPT)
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

    @Test
    fun theChatHistoryIsClosedInitiallyAndOpensAndCloses() {
        assertFalse(viewModel.uiState.value.chatsOpen)

        viewModel.onChatsOpenChange(true)
        assertTrue(viewModel.uiState.value.chatsOpen)

        viewModel.onChatsOpenChange(false)
        assertFalse(viewModel.uiState.value.chatsOpen)
    }

    @Test
    fun theServerToolsSheetIsClosedInitiallyAndOpensAndCloses() {
        assertFalse(viewModel.uiState.value.chatSettingsOpen)

        viewModel.onChatSettingsOpenChange(true)
        assertTrue(viewModel.uiState.value.chatSettingsOpen)

        viewModel.onChatSettingsOpenChange(false)
        assertFalse(viewModel.uiState.value.chatSettingsOpen)
    }

    @Test
    fun theRequestAsksForShellOnlyWhenItIsEnabled() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        assertFalse(chatService.requests.single().shell)

        viewModel.onShellChange(true)
        viewModel.onInputChange("Again")
        viewModel.onSend()

        assertTrue(chatService.requests.last().shell)
    }

    @Test
    fun webSearchIsOffInitiallyAndCanBeTurnedOnAndOff() {
        assertFalse(viewModel.uiState.value.webSearchEnabled)

        viewModel.onWebSearchChange(true)
        assertTrue(viewModel.uiState.value.webSearchEnabled)

        viewModel.onWebSearchChange(false)
        assertFalse(viewModel.uiState.value.webSearchEnabled)
    }

    @Test
    fun shellIsOffInitiallyAndCanBeTurnedOnAndOff() {
        assertFalse(viewModel.uiState.value.shellEnabled)

        viewModel.onShellChange(true)
        assertTrue(viewModel.uiState.value.shellEnabled)

        viewModel.onShellChange(false)
        assertFalse(viewModel.uiState.value.shellEnabled)
    }

    @Test
    fun shellChoiceIsSavedForTheNextLaunch() {
        viewModel.onShellChange(true)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertTrue(nextLaunch.uiState.value.shellEnabled)
    }

    @Test
    fun chatMemoryIsInfiniteInitiallyAndCanBeChanged() {
        assertNull(viewModel.uiState.value.chatMemory)

        viewModel.onChatMemoryChange(10)
        assertEquals(10, viewModel.uiState.value.chatMemory)

        viewModel.onChatMemoryChange(null)
        assertNull(viewModel.uiState.value.chatMemory)
    }

    @Test
    fun chatMemoryChoiceIsSavedForTheNextLaunch() {
        viewModel.onChatMemoryChange(10)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertEquals(10, nextLaunch.uiState.value.chatMemory)
    }

    @Test
    fun modelSettingsAreOffExceptStreamingAndCanBeChanged() {
        val state = viewModel.uiState.value
        assertFalse(state.modelSettingsOpen)
        assertFalse(state.zeroDataRetentionEnabled)
        assertTrue(state.streamingEnabled)
        assertFalse(state.reasoningEnabled)

        viewModel.onModelSettingsOpenChange(true)
        viewModel.onZeroDataRetentionChange(true)
        viewModel.onStreamingChange(false)
        viewModel.onReasoningChange(true)

        val changed = viewModel.uiState.value
        assertTrue(changed.modelSettingsOpen)
        assertTrue(changed.zeroDataRetentionEnabled)
        assertFalse(changed.streamingEnabled)
        assertTrue(changed.reasoningEnabled)
    }

    @Test
    fun theRequestCarriesTheModelSettings() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        chatService.requests.last().let {
            assertFalse(it.zeroDataRetention)
            assertTrue(it.streaming)
            assertFalse(it.reasoning)
        }

        viewModel.onZeroDataRetentionChange(true)
        viewModel.onStreamingChange(false)
        viewModel.onReasoningChange(true)
        viewModel.onInputChange("Again")
        viewModel.onSend()

        chatService.requests.last().let {
            assertTrue(it.zeroDataRetention)
            assertFalse(it.streaming)
            assertTrue(it.reasoning)
        }
    }

    @Test
    fun aModelThatReasonsOnEveryRequestIsSentWithReasoningOnEvenWhenTheSettingIsOff() {
        viewModel.onModelSelect(GPT.copy(reasoning = MANDATORY))
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertTrue(chatService.requests.last().reasoning)
        assertFalse(viewModel.uiState.value.reasoningEnabled)
    }

    @Test
    fun theRequestCarriesThePickedReasoningEffortWhenReasoningIsOn() {
        viewModel.onModelSelect(GPT.copy(reasoning = EFFORTS))
        viewModel.onReasoningChange(true)
        viewModel.onReasoningEffortChange("low")
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertEquals("low", chatService.requests.last().reasoningEffort)
        assertEquals("low", viewModel.uiState.value.activeReasoningEffort)
    }

    @Test
    fun theRequestLeavesTheReasoningEffortOutWhenReasoningIsOff() {
        viewModel.onModelSelect(GPT.copy(reasoning = EFFORTS))
        viewModel.onReasoningEffortChange("low")
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertNull(chatService.requests.last().reasoningEffort)
    }

    @Test
    fun aMandatoryModelIsSentItsDefaultEffortEvenWhenReasoningIsOff() {
        viewModel.onModelSelect(GPT.copy(reasoning = EFFORTS.copy(mandatory = true)))
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertEquals("medium", chatService.requests.last().reasoningEffort)
    }

    @Test
    fun aPickedEffortTheModelDoesNotListFallsBackToItsDefault() {
        viewModel.onModelSelect(GPT.copy(reasoning = EFFORTS))
        viewModel.onReasoningEffortChange("max")

        assertEquals("medium", viewModel.uiState.value.activeReasoningEffort)
    }

    @Test
    fun theReasoningEffortOfAModelIsSavedForTheNextLaunch() {
        viewModel.onModelSelect(GPT.copy(reasoning = EFFORTS))
        viewModel.onReasoningEffortChange("high")

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertEquals("high", nextLaunch.uiState.value.reasoningEffort)
    }

    @Test
    fun aNewModelStartsWithReasoningOnlyWhenTheApiSaysSo() {
        viewModel.onModelSelect(GPT.copy(reasoning = ModelReasoning(defaultEnabled = true)))
        assertTrue(viewModel.uiState.value.reasoningEnabled)

        viewModel.onModelSelect(GPT.copy(reasoning = ModelReasoning(defaultEnabled = null)))
        assertFalse(viewModel.uiState.value.reasoningEnabled)
    }

    @Test
    fun theSamplingSettingsOfTheSelectedModelAreSentWithTheRequest() {
        viewModel.onModelSelect(GPT.copy(supportedParameters = listOf("temperature", "seed")))
        viewModel.onSamplingChange(ModelSamplingSettings(temperature = 0.7f, seed = 42))
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertEquals(ModelSamplingSettings(temperature = 0.7f, seed = 42), chatService.requests.last().sampling)
    }

    @Test
    fun aSendWithNoSamplingSettingsSendsNone() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertEquals(ModelSamplingSettings(), chatService.requests.last().sampling)
    }

    @Test
    fun theSamplingSettingsOfEachModelAreKeptSeparately() {
        viewModel.onModelSelect(GPT)
        viewModel.onSamplingChange(ModelSamplingSettings(temperature = 0.2f))
        viewModel.onModelSelect(CLAUDE)
        assertEquals(ModelSamplingSettings(), viewModel.uiState.value.sampling)

        viewModel.onSamplingChange(ModelSamplingSettings(topK = 40))
        viewModel.onModelSelect(GPT)

        assertEquals(ModelSamplingSettings(temperature = 0.2f), viewModel.uiState.value.sampling)
    }

    @Test
    fun theSamplingSettingsOfAModelAreSavedForTheNextLaunch() {
        viewModel.onModelSelect(GPT)
        viewModel.onSamplingChange(ModelSamplingSettings(topP = 0.9f))

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertEquals(ModelSamplingSettings(topP = 0.9f), nextLaunch.uiState.value.sampling)
    }

    @Test
    fun theSamplingParametersAreTheOnesTheSelectedModelLists() {
        viewModel.onModelSelect(GPT.copy(supportedParameters = listOf("top_p", "tools")))

        assertEquals(listOf("top_p", "tools"), viewModel.uiState.value.samplingParameters)
    }

    @Test
    fun aNewModelStartsWithTheDefaultEffortOfTheApi() {
        viewModel.onModelSelect(GPT.copy(reasoning = EFFORTS))

        assertNull(viewModel.uiState.value.reasoningEffort)
        assertEquals("medium", viewModel.uiState.value.activeReasoningEffort)
    }

    @Test
    fun eachModelKeepsItsOwnReasoningSettings() {
        val first = GPT.copy(reasoning = EFFORTS)
        val second = OpenRouterModel("anthropic/claude-sonnet-4.5", "Claude", reasoning = ModelReasoning())
        viewModel.onModelSelect(first)
        viewModel.onReasoningChange(true)
        viewModel.onReasoningEffortChange("low")

        viewModel.onModelSelect(second)
        assertFalse(viewModel.uiState.value.reasoningEnabled)
        assertNull(viewModel.uiState.value.reasoningEffort)

        viewModel.onModelSelect(first)
        assertTrue(viewModel.uiState.value.reasoningEnabled)
        assertEquals("low", viewModel.uiState.value.reasoningEffort)
    }

    @Test
    fun aRemovedModelGetsItsLastReasoningSettingsWhenItIsSelectedAgain() {
        viewModel.onModelSelect(GPT.copy(reasoning = EFFORTS))
        viewModel.onReasoningChange(true)
        viewModel.onReasoningEffortChange("low")
        viewModel.onModelRemove()

        viewModel.onModelSelect(GPT.copy(reasoning = EFFORTS))

        assertTrue(viewModel.uiState.value.reasoningEnabled)
        assertEquals("low", viewModel.uiState.value.reasoningEffort)
    }

    @Test
    fun theReasoningSettingsOfEachModelAreSavedForTheNextLaunch() {
        viewModel.onModelSelect(GPT)
        viewModel.onReasoningChange(true)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertTrue(nextLaunch.uiState.value.reasoningEnabled)
    }

    @Test
    fun modelSettingsChoicesAreSavedForTheNextLaunch() {
        viewModel.onZeroDataRetentionChange(true)
        viewModel.onStreamingChange(false)
        viewModel.onModelSelect(GPT)
        viewModel.onReasoningChange(true)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertTrue(nextLaunch.uiState.value.zeroDataRetentionEnabled)
        assertFalse(nextLaunch.uiState.value.streamingEnabled)
        assertTrue(nextLaunch.uiState.value.reasoningEnabled)
    }

    @Test
    fun reasoningIsMandatoryOnlyWhileTheSelectedModelSaysSo() {
        viewModel.onModelSelect(GPT.copy(reasoning = MANDATORY))
        assertTrue(viewModel.uiState.value.reasoningMandatory)

        viewModel.onModelSelect(GPT.copy(reasoning = ModelReasoning(mandatory = false)))
        assertFalse(viewModel.uiState.value.reasoningMandatory)
    }

    @Test
    fun theRequestAsksForDateTimeOnlyWhenItIsEnabled() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        assertFalse(chatService.requests.single().datetime)

        viewModel.onDateTimeChange(true)
        viewModel.onInputChange("Again")
        viewModel.onSend()

        assertTrue(chatService.requests.last().datetime)
    }

    @Test
    fun dateTimeIsOffInitiallyAndCanBeTurnedOnAndOff() {
        assertFalse(viewModel.uiState.value.datetimeEnabled)

        viewModel.onDateTimeChange(true)
        assertTrue(viewModel.uiState.value.datetimeEnabled)

        viewModel.onDateTimeChange(false)
        assertFalse(viewModel.uiState.value.datetimeEnabled)
    }

    @Test
    fun dateTimeChoiceIsSavedForTheNextLaunch() {
        viewModel.onDateTimeChange(true)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertTrue(nextLaunch.uiState.value.datetimeEnabled)
    }

    @Test
    fun theDateTimeZoneIsDeviceUntilOneIsChosenAndIsSentWithTheRequest() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        assertNull(chatService.requests.single().dateTimeZone)

        viewModel.onDateTimeZoneSelect("America/New_York")
        viewModel.onInputChange("Again")
        viewModel.onSend()

        assertEquals("America/New_York", chatService.requests.last().dateTimeZone)
        assertEquals("America/New_York", viewModel.uiState.value.dateTimeZone)
    }

    @Test
    fun theDateTimeZoneChoiceIsSavedForTheNextLaunch() {
        viewModel.onDateTimeZoneSelect("Europe/Paris")

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertEquals("Europe/Paris", nextLaunch.uiState.value.dateTimeZone)
    }

    @Test
    fun choosingTheDeviceTimeZoneClearsTheSavedZone() {
        viewModel.onDateTimeZoneSelect("Europe/Paris")

        viewModel.onDateTimeZoneSelect(null)

        assertNull(viewModel.uiState.value.dateTimeZone)
        assertNull(newViewModel(SettingsRepository(preferences, testSecretCipher())).uiState.value.dateTimeZone)
    }

    @Test
    fun theDateTimeSettingsDialogOpensAndCloses() {
        assertFalse(viewModel.uiState.value.dateTimeSettingsOpen)

        viewModel.onDateTimeSettingsOpenChange(true)
        assertTrue(viewModel.uiState.value.dateTimeSettingsOpen)

        viewModel.onDateTimeSettingsOpenChange(false)
        assertFalse(viewModel.uiState.value.dateTimeSettingsOpen)
    }

    @Test
    fun webSearchChoiceIsSavedForTheNextLaunch() {
        viewModel.onWebSearchChange(true)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertTrue(nextLaunch.uiState.value.webSearchEnabled)
    }

    @Test
    fun theWebSearchEngineModeContextSizeAndLimitsStartAtDefaultsAndAreSavedForTheNextLaunch() {
        assertEquals(WebSearchEngine.Exa, viewModel.uiState.value.webSearchEngine)
        assertEquals(WebSearchMode.Auto, viewModel.uiState.value.webSearchMode)
        assertEquals(WebSearchMode.Auto, viewModel.uiState.value.activeWebSearchMode)
        assertEquals(WebSearchContextSize.Medium, viewModel.uiState.value.webSearchContextSize)
        assertEquals(5, viewModel.uiState.value.webSearchMaxSearches)
        assertEquals(5, viewModel.uiState.value.webSearchMaxResults)
        assertEquals(50, viewModel.uiState.value.webSearchTotalResultsLimit)

        viewModel.onWebSearchEngineChange(WebSearchEngine.Parallel)
        viewModel.onWebSearchModeChange(WebSearchMode.Advanced)
        viewModel.onWebSearchContextSizeChange(WebSearchContextSize.High)
        viewModel.onWebSearchMaxSearchesChange(3)
        viewModel.onWebSearchMaxResultsChange(9)
        viewModel.onWebSearchTotalResultsLimitChange(75)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))
        assertEquals(WebSearchEngine.Parallel, nextLaunch.uiState.value.webSearchEngine)
        assertEquals(WebSearchMode.Advanced, nextLaunch.uiState.value.webSearchMode)
        assertEquals(WebSearchMode.Advanced, nextLaunch.uiState.value.activeWebSearchMode)
        assertEquals(WebSearchContextSize.High, nextLaunch.uiState.value.webSearchContextSize)
        assertEquals(3, nextLaunch.uiState.value.webSearchMaxSearches)
        assertEquals(9, nextLaunch.uiState.value.webSearchMaxResults)
        assertEquals(75, nextLaunch.uiState.value.webSearchTotalResultsLimit)
    }

    @Test
    fun webSearchModeUsesTheSelectedEnginesDefaultWhenTheSavedModeIsUnsupported() {
        assertEquals(WebSearchMode.Auto, viewModel.uiState.value.activeWebSearchMode)

        viewModel.onWebSearchEngineChange(WebSearchEngine.Parallel)
        assertEquals(WebSearchMode.Basic, viewModel.uiState.value.activeWebSearchMode)

        viewModel.onWebSearchModeChange(WebSearchMode.Turbo)
        assertEquals(WebSearchMode.Turbo, viewModel.uiState.value.activeWebSearchMode)

        viewModel.onWebSearchEngineChange(WebSearchEngine.Exa)
        assertEquals(WebSearchMode.Auto, viewModel.uiState.value.activeWebSearchMode)

        WebSearchEngine.entries.filter { it != WebSearchEngine.Exa && it != WebSearchEngine.Parallel }
            .forEach { engine ->
                viewModel.onWebSearchEngineChange(engine)
                assertNull(viewModel.uiState.value.activeWebSearchMode)
            }
    }

    @Test
    fun openingWebSearchSettingsFetchesAndCachesRuntimeModes() {
        val transport = EndpointsTransport(null, RuntimeWebSearchModes)
        viewModel = newViewModel(modelsTransport = transport)

        viewModel.onWebSearchSettingsOpenChange(true)

        assertEquals(
            listOf(WebSearchMode.Auto, WebSearchMode("ultra-deep")),
            viewModel.uiState.value.webSearchModeOptions,
        )
        assertEquals(WebSearchMode.Auto, viewModel.uiState.value.activeWebSearchMode)

        viewModel.onWebSearchSettingsOpenChange(false)
        viewModel.onWebSearchSettingsOpenChange(true)
        assertEquals(listOf(WebSearchToolUrl), transport.modeRequests)
    }

    @Test
    fun aSavedRuntimeModeSurvivesFallbackAndResolvesAfterRetry() {
        val runtimeMode = WebSearchMode("ultra-deep")
        settings.saveWebSearchMode(runtimeMode)
        val transport = EndpointsTransport(null)
        viewModel = newViewModel(modelsTransport = transport)
        assertEquals(runtimeMode, viewModel.uiState.value.webSearchMode)
        assertEquals(WebSearchMode.Auto, viewModel.uiState.value.activeWebSearchMode)

        viewModel.onWebSearchSettingsOpenChange(true)
        assertEquals(WebSearchMode.Auto, viewModel.uiState.value.activeWebSearchMode)
        assertEquals(runtimeMode, viewModel.uiState.value.webSearchMode)

        transport.modesBody = RuntimeWebSearchModes
        viewModel.onWebSearchSettingsOpenChange(false)
        viewModel.onWebSearchSettingsOpenChange(true)
        assertEquals(runtimeMode, viewModel.uiState.value.activeWebSearchMode)
        assertEquals(2, transport.modeRequests.size)
    }

    @Test
    fun aRuntimeModeAndItsCatalogAreSent() {
        val runtimeMode = WebSearchMode("ultra-deep")
        viewModel = newViewModel(modelsTransport = EndpointsTransport(null, RuntimeWebSearchModes))
        viewModel.onWebSearchSettingsOpenChange(true)
        viewModel.onWebSearchModeChange(runtimeMode)
        viewModel.onModelSelect(GPT)
        viewModel.onWebSearchChange(true)
        viewModel.onInputChange("Hi")

        viewModel.onSend()

        val request = chatService.requests.single()
        assertEquals(runtimeMode, request.webSearchMode)
        assertEquals(viewModel.uiState.value.webSearchModeCatalog, request.webSearchModeCatalog)
    }

    @Test
    fun aNegativeMaxSearchesIsIgnored() {
        viewModel.onWebSearchMaxSearchesChange(3)

        viewModel.onWebSearchMaxSearchesChange(-1)

        assertEquals(3, viewModel.uiState.value.webSearchMaxSearches)
        assertEquals(3, settings.loadWebSearchMaxSearches())
    }

    @Test
    fun zeroMaxSearchesIsAccepted() {
        viewModel.onWebSearchMaxSearchesChange(0)

        assertEquals(0, viewModel.uiState.value.webSearchMaxSearches)
        assertEquals(0, settings.loadWebSearchMaxSearches())
    }

    @Test
    fun aMaxResultsOutsideTheAllowedRangeIsIgnored() {
        viewModel.onWebSearchMaxResultsChange(8)

        viewModel.onWebSearchMaxResultsChange(-1)
        viewModel.onWebSearchMaxResultsChange(MaxWebSearchResults + 1)

        assertEquals(8, viewModel.uiState.value.webSearchMaxResults)
        assertEquals(8, settings.loadWebSearchMaxResults())
    }

    @Test
    fun zeroResultsPerSearchIsAccepted() {
        viewModel.onWebSearchMaxResultsChange(0)

        assertEquals(0, viewModel.uiState.value.webSearchMaxResults)
        assertEquals(0, settings.loadWebSearchMaxResults())
    }

    @Test
    fun aNegativeTotalResultsLimitIsIgnored() {
        viewModel.onWebSearchTotalResultsLimitChange(75)

        viewModel.onWebSearchTotalResultsLimitChange(-1)

        assertEquals(75, viewModel.uiState.value.webSearchTotalResultsLimit)
        assertEquals(75, settings.loadWebSearchTotalResultsLimit())
    }

    @Test
    fun theSendUsesTheChosenEngineModeContextSizeAndLimits() {
        viewModel.onModelSelect(GPT)
        viewModel.onWebSearchChange(true)
        viewModel.onWebSearchEngineChange(WebSearchEngine.Parallel)
        viewModel.onWebSearchModeChange(WebSearchMode.Turbo)
        viewModel.onWebSearchContextSizeChange(WebSearchContextSize.High)
        viewModel.onWebSearchMaxSearchesChange(3)
        viewModel.onWebSearchMaxResultsChange(12)
        viewModel.onWebSearchTotalResultsLimitChange(75)
        viewModel.onInputChange("Hi")

        viewModel.onSend()

        val request = chatService.requests.single()
        assertEquals(WebSearchEngine.Parallel, request.webSearchEngine)
        assertEquals(WebSearchMode.Turbo, request.webSearchMode)
        assertEquals(WebSearchContextSize.High, request.webSearchContextSize)
        assertEquals(3, request.webSearchMaxSearches)
        assertEquals(12, request.webSearchMaxResults)
        assertEquals(75, request.webSearchTotalResultsLimit)
    }

    @Test
    fun webFetchIsOffInitiallyAndCanBeTurnedOnAndOff() {
        assertFalse(viewModel.uiState.value.webFetchEnabled)

        viewModel.onWebFetchChange(true)
        assertTrue(viewModel.uiState.value.webFetchEnabled)

        viewModel.onWebFetchChange(false)
        assertFalse(viewModel.uiState.value.webFetchEnabled)
    }

    @Test
    fun webFetchChoiceAndEngineAreSavedForTheNextLaunch() {
        assertEquals(WebFetchEngine.Exa, viewModel.uiState.value.webFetchEngine)

        viewModel.onWebFetchChange(true)
        viewModel.onWebFetchEngineChange(WebFetchEngine.OpenRouter)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))
        assertTrue(nextLaunch.uiState.value.webFetchEnabled)
        assertEquals(WebFetchEngine.OpenRouter, nextLaunch.uiState.value.webFetchEngine)
    }

    @Test
    fun theSendUsesTheWebFetchSettings() {
        viewModel.onModelSelect(GPT)
        viewModel.onWebFetchChange(true)
        viewModel.onWebFetchEngineChange(WebFetchEngine.Parallel)
        viewModel.onInputChange("Hi")

        viewModel.onSend()

        val request = chatService.requests.single()
        assertTrue(request.webFetch)
        assertEquals(WebFetchEngine.Parallel, request.webFetchEngine)
    }

    @Test
    fun theWebFetchLimitsStartAtTheDefaultsAndAreSavedForTheNextLaunch() {
        assertEquals(DefaultWebFetchMaxUses, viewModel.uiState.value.webFetchMaxUses)
        assertEquals(DefaultWebFetchMaxContentTokens, viewModel.uiState.value.webFetchMaxContentTokens)

        viewModel.onWebFetchMaxUsesChange(3)
        viewModel.onWebFetchMaxContentTokensChange(20000)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))
        assertEquals(3, nextLaunch.uiState.value.webFetchMaxUses)
        assertEquals(20000, nextLaunch.uiState.value.webFetchMaxContentTokens)
    }

    @Test
    fun aWebFetchLimitBelowOneIsIgnored() {
        viewModel.onWebFetchMaxUsesChange(4)
        viewModel.onWebFetchMaxContentTokensChange(5000)

        viewModel.onWebFetchMaxUsesChange(0)
        viewModel.onWebFetchMaxContentTokensChange(-1)

        assertEquals(4, viewModel.uiState.value.webFetchMaxUses)
        assertEquals(5000, viewModel.uiState.value.webFetchMaxContentTokens)
    }

    @Test
    fun theSendUsesTheWebFetchLimits() {
        viewModel.onModelSelect(GPT)
        viewModel.onWebFetchChange(true)
        viewModel.onWebFetchMaxUsesChange(3)
        viewModel.onWebFetchMaxContentTokensChange(20000)
        viewModel.onInputChange("Hi")

        viewModel.onSend()

        val request = chatService.requests.single()
        assertEquals(3, request.webFetchMaxUses)
        assertEquals(20000, request.webFetchMaxContentTokens)
    }

    @Test
    fun theWebFetchRequestIsOffWhenWebFetchIsOff() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")

        viewModel.onSend()

        assertFalse(chatService.requests.single().webFetch)
    }

    @Test
    fun theWebFetchSettingsDialogOpensAndCloses() {
        assertFalse(viewModel.uiState.value.webFetchSettingsOpen)

        viewModel.onWebFetchSettingsOpenChange(true)
        assertTrue(viewModel.uiState.value.webFetchSettingsOpen)

        viewModel.onWebFetchSettingsOpenChange(false)
        assertFalse(viewModel.uiState.value.webFetchSettingsOpen)
    }

    @Test
    fun openingTheWebFetchDialogFindsNativeFetchForTheSelectedModel() {
        val transport = EndpointsTransport(EndpointsWithNativeFetch)
        viewModel = newViewModel(modelsTransport = transport)
        viewModel.onModelSelect(GPT)

        viewModel.onWebFetchSettingsOpenChange(true)

        assertTrue(viewModel.uiState.value.nativeWebFetchAvailable)
        assertFalse(viewModel.uiState.value.nativeWebSearchAvailable)
    }

    @Test
    fun nativeFetchIsNotAvailableWhenNoEndpointOfTheModelRunsIt() {
        viewModel = newViewModel(modelsTransport = EndpointsTransport(EndpointsWithoutNativeSearch))
        viewModel.onModelSelect(GPT)

        viewModel.onWebFetchSettingsOpenChange(true)

        assertFalse(viewModel.uiState.value.nativeWebFetchAvailable)
    }

    @Test
    fun aFailedNativeFetchCheckCountsAsNotAvailable() {
        viewModel = newViewModel(modelsTransport = EndpointsTransport(null))
        viewModel.onModelSelect(GPT)

        viewModel.onWebFetchSettingsOpenChange(true)

        assertFalse(viewModel.uiState.value.nativeWebFetchAvailable)
    }

    @Test
    fun aFileParserEngineIsSavedForTheNextLaunchAndSentWithTheRequest() {
        viewModel.onModelSelect(GPT)
        viewModel.onFileParserEngineChange(FileParserEngine.MistralOcr)
        viewModel.onInputChange("Hi")

        viewModel.onSend()

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))
        assertEquals(FileParserEngine.MistralOcr, nextLaunch.uiState.value.fileParserEngine)
        assertEquals(FileParserEngine.MistralOcr, chatService.requests.single().fileParserEngine)
    }

    @Test
    fun nativeFileParsingIsOfferedOnlyForAModelThatAcceptsFiles() {
        viewModel.onModelSelect(GPT)
        assertFalse(FileParserEngine.Native in viewModel.uiState.value.fileParserEngineOptions)

        viewModel.onModelSelect(FILE_MODEL)
        assertTrue(FileParserEngine.Native in viewModel.uiState.value.fileParserEngineOptions)
    }

    @Test
    fun theNativeEngineIsNotSentForAModelThatDoesNotAcceptFilesAndIsUsedAgainForOneThatDoes() {
        viewModel.onModelSelect(FILE_MODEL)
        viewModel.onFileParserEngineChange(FileParserEngine.Native)

        viewModel.onModelSelect(GPT)
        assertEquals(FileParserEngine.Automatic, viewModel.uiState.value.activeFileParserEngine)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        assertEquals(FileParserEngine.Automatic, chatService.requests.single().fileParserEngine)

        viewModel.onModelSelect(FILE_MODEL)
        assertEquals(FileParserEngine.Native, viewModel.uiState.value.activeFileParserEngine)
    }

    @Test
    fun theWebSearchSettingsDialogOpensAndCloses() {
        assertFalse(viewModel.uiState.value.webSearchSettingsOpen)

        viewModel.onWebSearchSettingsOpenChange(true)
        assertTrue(viewModel.uiState.value.webSearchSettingsOpen)

        viewModel.onWebSearchSettingsOpenChange(false)
        assertFalse(viewModel.uiState.value.webSearchSettingsOpen)
    }

    @Test
    fun openingTheDialogFindsNativeSearchForTheSelectedModel() {
        val transport = EndpointsTransport(EndpointsWithNativeSearch)
        viewModel = newViewModel(modelsTransport = transport)
        viewModel.onModelSelect(GPT)

        viewModel.onWebSearchSettingsOpenChange(true)

        // Selecting the model loads its providers, and opening the dialog checks native search.
        val endpoint = "https://openrouter.ai/api/v1/models/openai/gpt-4o/endpoints"
        assertEquals(listOf(endpoint, endpoint), transport.endpointRequests)
        assertTrue(viewModel.uiState.value.nativeWebSearchAvailable)
    }

    @Test
    fun theProvidersOfTheSelectedModelAreLoadedFromItsEndpoints() {
        viewModel = newViewModel(modelsTransport = EndpointsTransport(EndpointsWithProviders))

        viewModel.onModelSelect(GPT)

        assertEquals(
            listOf(ModelProvider("Google", "google-vertex/global"), ModelProvider("Anthropic", "anthropic")),
            viewModel.uiState.value.modelProviders,
        )
    }

    @Test
    fun aProviderPickedForTheModelIsTheOnlyProviderOfItsRequests() {
        viewModel = newViewModel(modelsTransport = EndpointsTransport(EndpointsWithProviders))
        viewModel.onModelSelect(GPT)
        viewModel.onProviderChange(ANTHROPIC_PROVIDER)
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertEquals("anthropic", chatService.requests.last().providerTag)
    }

    @Test
    fun automaticSendsNoProvider() {
        viewModel = newViewModel(modelsTransport = EndpointsTransport(EndpointsWithProviders))
        viewModel.onModelSelect(GPT)
        viewModel.onProviderChange(ANTHROPIC_PROVIDER)
        viewModel.onProviderChange(null)
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertNull(chatService.requests.last().providerTag)
    }

    @Test
    fun aPickedProviderIsSavedForTheModelAndRestoredOnTheNextLaunch() {
        viewModel = newViewModel(modelsTransport = EndpointsTransport(EndpointsWithProviders))
        viewModel.onModelSelect(GPT)
        viewModel.onProviderChange(ANTHROPIC_PROVIDER)

        val nextLaunch = newViewModel(
            SettingsRepository(preferences, testSecretCipher()),
            modelsTransport = EndpointsTransport(EndpointsWithProviders),
        )

        assertEquals("anthropic", nextLaunch.uiState.value.activeModelProvider?.tag)
    }

    @Test
    fun aPickedProviderTheModelNoLongerListsIsNotSent() {
        viewModel = newViewModel(modelsTransport = EndpointsTransport(EndpointsWithProviders))
        viewModel.onModelSelect(GPT)
        viewModel.onProviderChange(ModelProvider("Azure", "azure/global"))

        assertNull(viewModel.uiState.value.activeModelProvider)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        assertNull(chatService.requests.last().providerTag)
    }

    @Test
    fun aModelWhoseEndpointsCannotBeReadHasNoProviders() {
        viewModel = newViewModel(modelsTransport = EndpointsTransport(null))

        viewModel.onModelSelect(GPT)

        assertTrue(viewModel.uiState.value.modelProviders.isEmpty())
        assertNull(viewModel.uiState.value.activeModelProvider)
    }

    @Test
    fun removingTheModelClearsItsProviders() {
        viewModel = newViewModel(modelsTransport = EndpointsTransport(EndpointsWithProviders))
        viewModel.onModelSelect(GPT)

        viewModel.onModelRemove()

        assertTrue(viewModel.uiState.value.modelProviders.isEmpty())
    }

    @Test
    fun nativeSearchIsNotAvailableWhenNoEndpointOfTheModelRunsIt() {
        viewModel = newViewModel(modelsTransport = EndpointsTransport(EndpointsWithoutNativeSearch))
        viewModel.onModelSelect(GPT)

        viewModel.onWebSearchSettingsOpenChange(true)

        assertFalse(viewModel.uiState.value.nativeWebSearchAvailable)
    }

    @Test
    fun aFailedNativeSearchCheckCountsAsNotAvailable() {
        viewModel = newViewModel(modelsTransport = EndpointsTransport(null))
        viewModel.onModelSelect(GPT)

        viewModel.onWebSearchSettingsOpenChange(true)

        assertFalse(viewModel.uiState.value.nativeWebSearchAvailable)
    }

    @Test
    fun openingTheDialogWithNoModelSelectedOnlyFetchesTheModeCatalog() {
        val transport = EndpointsTransport(EndpointsWithNativeSearch)
        viewModel = newViewModel(modelsTransport = transport)

        viewModel.onWebSearchSettingsOpenChange(true)

        assertEquals(emptyList<String>(), transport.endpointRequests)
        assertEquals(listOf(WebSearchToolUrl), transport.modeRequests)
        assertFalse(viewModel.uiState.value.nativeWebSearchAvailable)
    }

    @Test
    fun sendingSavesTheChatAndListsItWithItsTitle() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val state = viewModel.uiState.value
        val chat = state.chats.single()
        assertEquals("Hi", chat.title)
        assertEquals(listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Hello", modelName = "GPT-4o")), savedMessagesOf(chat.id))
        assertEquals(chat.id, state.currentChatId)
    }

    @Test
    fun theTitleIsTheFirstMessageOnOneLineAndShortened() {
        viewModel.onModelSelect(GPT)

        viewModel.onInputChange("  Hi\n   there  ")
        viewModel.onSend()
        assertEquals("Hi there", viewModel.uiState.value.chats.single().title)

        viewModel.onNewChat()
        viewModel.onInputChange("word ".repeat(30))
        viewModel.onSend()
        val longTitle = viewModel.uiState.value.chats.first().title
        assertEquals(60, longTitle.length)
        assertTrue(longTitle.endsWith("…"))
    }

    @Test
    fun theTitleTheModelGivesTheFirstMessageOfAChatIsSavedAsItsTitle() {
        viewModel.onModelSelect(GPT_WITH_TOOLS)
        chatService.titleToName = "Trip budget"

        viewModel.onInputChange("How much does a week in Lisbon cost?")
        viewModel.onSend()

        assertTrue(chatService.requests.single().nameChat)
        assertEquals("Trip budget", viewModel.uiState.value.chats.single().title)
    }

    @Test
    fun aFollowUpIsNotOfferedTheChatTitleToolAndKeepsTheTitleFromTheFirstMessage() {
        viewModel.onModelSelect(GPT_WITH_TOOLS)
        chatService.titleToName = "Trip budget"
        viewModel.onInputChange("How much does a week in Lisbon cost?")
        viewModel.onSend()

        chatService.titleToName = "Something else"
        viewModel.onInputChange("And in Porto?")
        viewModel.onSend()

        assertEquals(listOf(true, false), chatService.requests.map { it.nameChat })
        assertEquals("Trip budget", viewModel.uiState.value.chats.single().title)
    }

    @Test
    fun aModelWithoutToolSupportKeepsTheFirstMessageAsTheTitle() {
        viewModel.onModelSelect(GPT)
        chatService.titleToName = "Trip budget"

        viewModel.onInputChange("Hi there")
        viewModel.onSend()

        assertEquals("Hi there", viewModel.uiState.value.chats.single().title)
    }

    @Test
    fun savedChatsAreLoadedOnTheNextLaunch() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val nextLaunch = newViewModel()

        assertEquals(viewModel.uiState.value.chats, nextLaunch.uiState.value.chats)
        assertEquals(1, nextLaunch.uiState.value.chats.size)
    }

    @Test
    fun aFollowUpUpdatesTheSameChatAndMovesItToTheTop() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val firstChatId = viewModel.uiState.value.chats.single().id

        viewModel.onNewChat()
        chatService.reply = flowOf("Yo")
        viewModel.onInputChange("Other")
        viewModel.onSend()
        assertEquals(2, viewModel.uiState.value.chats.size)

        viewModel.onChatSelect(firstChatId)
        chatService.reply = flowOf("Again")
        viewModel.onInputChange("More")
        viewModel.onSend()

        val chats = viewModel.uiState.value.chats
        assertEquals(listOf(firstChatId, chats[1].id), chats.map { it.id })
        assertEquals(4, savedMessagesOf(chats.first().id).size)
        assertEquals("More", chatService.requests.last().messages.last().content)
    }

    @Test
    fun newChatStartsAnEmptyConversationThatIsSavedAsAnotherChat() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val firstChatId = viewModel.uiState.value.currentChatId

        viewModel.onNewChat()
        assertTrue(viewModel.uiState.value.messages.isEmpty())
        assertNull(viewModel.uiState.value.currentChatId)

        viewModel.onInputChange("Other")
        viewModel.onSend()

        assertNotEquals(firstChatId, viewModel.uiState.value.currentChatId)
        assertEquals(2, viewModel.uiState.value.chats.size)
    }

    @Test
    fun selectingAChatOpensItsConversation() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val saved = viewModel.uiState.value.chats.single()
        viewModel.onNewChat()

        viewModel.onChatSelect(saved.id)

        assertEquals(savedMessagesOf(saved.id), viewModel.uiState.value.messages)
        assertEquals(saved.id, viewModel.uiState.value.currentChatId)
    }

    @Test
    fun newChatAndChatSelectAreIgnoredWhileAReplyStreamsIn() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val savedId = viewModel.uiState.value.chats.single().id
        chatService.reply = flow {
            emit("Partial")
            awaitCancellation()
        }
        viewModel.onNewChat()
        viewModel.onInputChange("Second")
        viewModel.onSend()
        val streamingId = viewModel.uiState.value.currentChatId

        viewModel.onNewChat()
        viewModel.onChatSelect(savedId)

        assertTrue(viewModel.uiState.value.replying)
        assertEquals(streamingId, viewModel.uiState.value.currentChatId)
        assertEquals("Second", viewModel.uiState.value.messages.first { it.role == ChatRole.USER }.content)
    }

    @Test
    fun openingAChatSelectsTheModelItWasLastSentTo() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val gptChatId = viewModel.uiState.value.chats.single().id
        viewModel.onNewChat()
        viewModel.onModelSelect(CLAUDE)
        viewModel.onInputChange("Second")
        viewModel.onSend()
        val claudeChatId = viewModel.uiState.value.chats.first { it.id != gptChatId }.id

        viewModel.onChatSelect(gptChatId)
        assertEquals(GPT, viewModel.uiState.value.selectedModel)
        viewModel.onChatSelect(claudeChatId)
        assertEquals(CLAUDE, viewModel.uiState.value.selectedModel)
    }

    @Test
    fun aNewChatStartsWithTheModelSelectedLastEvenAfterAnOldChatWasOpened() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val gptChatId = viewModel.uiState.value.chats.single().id
        viewModel.onNewChat()
        viewModel.onModelSelect(CLAUDE)

        viewModel.onChatSelect(gptChatId)
        assertEquals(GPT, viewModel.uiState.value.selectedModel)
        viewModel.onNewChat()

        assertEquals(CLAUDE, viewModel.uiState.value.selectedModel)
        assertEquals(CLAUDE, settings.loadSelectedModel())
    }

    @Test
    fun aChatWithoutARecordedModelOpensWithTheModelSelectedLast() {
        viewModel.onModelSelect(CLAUDE)
        ChatHistoryRepository(chatDirectory, attachments).saveChat(SavedChat("old", "Old", listOf(USER_HI)))

        viewModel.onChatSelect("old")

        assertEquals(CLAUDE, viewModel.uiState.value.selectedModel)
    }

    @Test
    fun eachChatKeepsItsTextInTheInputBarAndANewChatKeepsItsOwn() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val chatId = viewModel.uiState.value.chats.single().id
        viewModel.onInputChange("Draft in chat")
        viewModel.onNewChat()
        assertEquals("", viewModel.uiState.value.inputText)
        viewModel.onInputChange("Draft in new chat")

        viewModel.onChatSelect(chatId)
        assertEquals("Draft in chat", viewModel.uiState.value.inputText)
        viewModel.onNewChat()

        assertEquals("Draft in new chat", viewModel.uiState.value.inputText)
    }

    @Test
    fun sendingClearsTheTextSoANewChatStartsEmpty() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        viewModel.onNewChat()

        assertEquals("", viewModel.uiState.value.inputText)
    }

    @Test
    fun deletingTheOpenChatKeepsItsTextInTheInputBar() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val chatId = viewModel.uiState.value.chats.single().id
        viewModel.onInputChange("Still here")

        viewModel.onChatDelete(chatId)

        assertNull(viewModel.uiState.value.currentChatId)
        assertEquals("Still here", viewModel.uiState.value.inputText)
    }

    @Test
    fun theOpenChatWithItsModelAndTextIsShownAfterARestart() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val chatId = viewModel.uiState.value.chats.single().id
        viewModel.onModelSelect(CLAUDE)
        viewModel.onInputChange("Still typing")

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertEquals(chatId, nextLaunch.uiState.value.currentChatId)
        assertEquals(listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Hello", modelName = "GPT-4o")), nextLaunch.uiState.value.messages)
        assertEquals(CLAUDE, nextLaunch.uiState.value.selectedModel)
        assertEquals("Still typing", nextLaunch.uiState.value.inputText)
    }

    @Test
    fun aRestartOpensTheChatWithItsOwnModelRatherThanTheModelSelectedLast() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val chatId = viewModel.uiState.value.chats.single().id
        viewModel.onNewChat()
        viewModel.onModelSelect(CLAUDE)
        viewModel.onChatSelect(chatId)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertEquals(chatId, nextLaunch.uiState.value.currentChatId)
        assertEquals(GPT, nextLaunch.uiState.value.selectedModel)
    }

    @Test
    fun theTextOfTheNewChatIsShownAfterARestart() {
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Typed before closing")

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertNull(nextLaunch.uiState.value.currentChatId)
        assertEquals("Typed before closing", nextLaunch.uiState.value.inputText)
    }

    @Test
    fun eachChatKeepsItsTextAfterARestart() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val chatId = viewModel.uiState.value.chats.single().id
        viewModel.onInputChange("Draft in chat")
        viewModel.onNewChat()
        viewModel.onInputChange("Draft in new chat")

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))
        assertEquals("Draft in new chat", nextLaunch.uiState.value.inputText)
        nextLaunch.onChatSelect(chatId)

        assertEquals("Draft in chat", nextLaunch.uiState.value.inputText)
    }

    @Test
    fun aChatDeletedBeforeTheRestartLeavesANewChatWithItsText() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val chatId = viewModel.uiState.value.chats.single().id
        viewModel.onInputChange("Still here")
        viewModel.onChatDelete(chatId)

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertNull(nextLaunch.uiState.value.currentChatId)
        assertEquals("Still here", nextLaunch.uiState.value.inputText)
    }

    @Test
    fun aMissingOpenChatOpensANewChatWithItsText() {
        settings.saveOpenChatId("gone")
        settings.saveInputDrafts(mapOf("gone" to "Orphan", "" to "New chat text"))

        val nextLaunch = newViewModel(SettingsRepository(preferences, testSecretCipher()))

        assertNull(nextLaunch.uiState.value.currentChatId)
        assertEquals("New chat text", nextLaunch.uiState.value.inputText)
        assertNull(settings.loadOpenChatId())
    }

    @Test
    fun anInterruptedReplySavesTheTextReceived() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flow {
            emit("Par")
            throw ChatInterruptedException()
        }

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        val chat = viewModel.uiState.value.chats.single()
        assertEquals(listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Par", modelName = "GPT-4o")), savedMessagesOf(chat.id))
    }

    @Test
    fun aFailedReplySavesOnlyTheUserMessage() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flow { throw ChatStreamException("Rate limit exceeded") }

        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertEquals(listOf(USER_HI), savedMessagesOf(viewModel.uiState.value.chats.single().id))
    }

    @Test
    fun aRenamedChatKeepsItsTitleWhenItIsSavedAgain() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val chatId = viewModel.uiState.value.chats.single().id

        viewModel.onChatRename(chatId, "  Mine  ")
        viewModel.onInputChange("More")
        viewModel.onSend()

        assertEquals("Mine", viewModel.uiState.value.chats.single().title)
    }

    @Test
    fun aBlankNameDoesNotRenameTheChat() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val chatId = viewModel.uiState.value.chats.single().id

        viewModel.onChatRename(chatId, "   ")

        assertEquals("Hi", viewModel.uiState.value.chats.single().title)
    }

    @Test
    fun pinningAChatListsItFirst() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val firstId = viewModel.uiState.value.chats.single().id
        viewModel.onNewChat()
        viewModel.onInputChange("Other")
        viewModel.onSend()
        assertEquals(firstId, viewModel.uiState.value.chats.last().id)

        viewModel.onChatPinChange(firstId, true)

        val chats = viewModel.uiState.value.chats
        assertEquals(firstId, chats.first().id)
        assertTrue(chats.first().pinned)
    }

    @Test
    fun deletingTheOpenChatClearsTheConversation() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val chatId = viewModel.uiState.value.chats.single().id

        viewModel.onChatDelete(chatId)

        val state = viewModel.uiState.value
        assertTrue(state.chats.isEmpty())
        assertTrue(state.messages.isEmpty())
        assertNull(state.currentChatId)
        assertTrue(newViewModel().uiState.value.chats.isEmpty())
    }

    @Test
    fun deletingAnotherChatKeepsTheOpenConversation() {
        viewModel.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")
        viewModel.onInputChange("Hi")
        viewModel.onSend()
        val deletedId = viewModel.uiState.value.chats.single().id
        viewModel.onNewChat()
        viewModel.onInputChange("Other")
        viewModel.onSend()
        val openId = viewModel.uiState.value.currentChatId

        viewModel.onChatDelete(deletedId)

        val state = viewModel.uiState.value
        assertEquals(listOf(openId), state.chats.map { it.id })
        assertEquals(openId, state.currentChatId)
        assertEquals("Other", state.messages.first().content)
    }

    @Test
    fun aSendThatIsNotMadeDoesNotCreateAChat() {
        viewModel.onInputChange("Hi")
        viewModel.onSend()

        assertTrue(viewModel.uiState.value.chats.isEmpty())
        assertNull(viewModel.uiState.value.currentChatId)
    }

    @Test
    fun aChatThatCannotBeWrittenStaysInTheConversationButIsNotListed() {
        // A directory where the index should be makes every read and write fail.
        chatDirectory.deleteRecursively()
        File(chatDirectory, "index.json").mkdirs()
        val unsaved = newViewModel()
        unsaved.onModelSelect(GPT)
        chatService.reply = flowOf("Hello")

        unsaved.onInputChange("Hi")
        unsaved.onSend()

        assertEquals(listOf(USER_HI, ChatMessage(ChatRole.ASSISTANT, "Hello", modelName = "GPT-4o")), unsaved.uiState.value.messages)
        assertTrue(unsaved.uiState.value.chats.isEmpty())
    }

    @Test
    fun videoSendUsesTheSelectedParametersAndPersistsTheGeneratedMessage() {
        val service = FakeVideoGenerationService()
        val viewModel = newViewModel(videoService = service)
        viewModel.onModelSelect(VIDEO_GENERATION)
        viewModel.onVideoParameterChange("duration", "8")
        viewModel.onInputChange("A fox in the snow")

        viewModel.onSend()

        assertEquals(1, service.submissions.size)
        val request = service.submissions.single().first
        assertEquals(VIDEO_GENERATION.id, request.model)
        assertEquals("A fox in the snow", request.prompt)
        assertEquals(JsonPrimitive(8), request.parameters["duration"])
        val messages = viewModel.uiState.value.messages
        assertEquals(2, messages.size)
        assertEquals(ChatRole.USER, messages[0].role)
        assertEquals(ChatRole.ASSISTANT, messages[1].role)
        assertEquals(1, messages[1].generatedVideos.size)
        assertEquals(messages, savedMessagesOf(viewModel.uiState.value.currentChatId!!))
        assertFalse(viewModel.uiState.value.replying)
    }

    @Test
    fun videoSendRejectsPickedMediaWithoutSubmitting() {
        val service = FakeVideoGenerationService()
        val viewModel = newViewModel(videoService = service)
        viewModel.onModelSelect(VIDEO_GENERATION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://picked/image")))
        viewModel.onInputChange("A fox")

        viewModel.onSend()

        assertEquals(0, service.submissions.size)
        assertEquals(ReplyError.VideoMediaNotSupported, viewModel.uiState.value.replyError)
        assertEquals("A fox", viewModel.uiState.value.inputText)
        assertEquals(0, viewModel.uiState.value.messages.size)
    }

    @Test
    fun invalidVideoParametersKeepTheDraftAndDoNotSubmit() {
        val service = FakeVideoGenerationService()
        val viewModel = newViewModel(videoService = service)
        viewModel.onModelSelect(VIDEO_GENERATION)
        viewModel.onVideoParameterChange("duration", "9")
        viewModel.onInputChange("A fox")

        viewModel.onSend()

        assertEquals(0, service.submissions.size)
        assertTrue(viewModel.uiState.value.replyError is ReplyError.VideoGeneration)
        assertEquals("A fox", viewModel.uiState.value.inputText)
    }

    @Test
    fun retryingAGeneratedVideoReplacesTheAssistantMessage() {
        val service = FakeVideoGenerationService()
        val viewModel = newViewModel(videoService = service)
        viewModel.onModelSelect(VIDEO_GENERATION)
        viewModel.onInputChange("A fox")
        viewModel.onSend()
        val firstReference = viewModel.uiState.value.messages.last().generatedVideos.single()

        viewModel.onRetryReply()

        assertEquals(2, service.submissions.size)
        assertEquals(2, viewModel.uiState.value.messages.size)
        val secondReference = viewModel.uiState.value.messages.last().generatedVideos.single()
        assertNotEquals(firstReference, secondReference)
        assertNull(attachments.read(firstReference))
    }

    @Test
    fun aStoppedVideoJobCannotReplaceAnEditedTextReply() {
        val service = FakeVideoGenerationService()
        service.job = service.job.copy(status = VideoJobStatus.in_progress, unsignedUrls = emptyList())
        val viewModel = newViewModel(
            videoService = service,
            videoPollDelay = { awaitCancellation() },
        )
        viewModel.onModelSelect(VIDEO_GENERATION)
        viewModel.onInputChange("Original prompt")
        viewModel.onSend()
        viewModel.onStopReply()
        viewModel.onEditMessage(0)
        viewModel.onInputChange("Edited prompt")
        viewModel.onModelSelect(GPT)
        viewModel.onSend()

        viewModel.onRetryReply()

        assertEquals(1, service.submissions.size)
        assertEquals("Hello", viewModel.uiState.value.messages.last().content)
        assertEquals(0, viewModel.uiState.value.messages.last().generatedVideos.size)
    }

    @Test
    fun aFailedVideoTransferCanBeRetriedAfterTheChatIsRestored() {
        val service = FakeVideoGenerationService()
        var deleteChat = true
        service.downloadBlock = { output ->
            if (deleteChat) {
                deleteChat = false
                chatDirectory.deleteRecursively()
            }
            output.write(byteArrayOf(1, 2, 3, 4))
        }
        val viewModel = newViewModel(videoService = service)
        viewModel.onModelSelect(VIDEO_GENERATION)
        viewModel.onInputChange("A fox")
        viewModel.onSend()
        val chatId = viewModel.uiState.value.currentChatId!!

        assertFalse(viewModel.uiState.value.replying)
        assertTrue(viewModel.uiState.value.replyError is ReplyError.VideoGeneration)
        assertEquals(1, viewModel.uiState.value.messages.size)

        ChatHistoryRepository(chatDirectory, attachments).saveChat(
            SavedChat(
                id = chatId,
                title = "Video",
                model = VIDEO_GENERATION,
                messages = listOf(ChatMessage(ChatRole.USER, "A fox")),
            ),
        )
        viewModel.onRetryReply()

        assertFalse(viewModel.uiState.value.replying)
        assertEquals(2, viewModel.uiState.value.messages.size)
        assertEquals(1, viewModel.uiState.value.messages.last().generatedVideos.size)
        assertNull(viewModel.uiState.value.replyError)
    }

    @Test
    fun requiredInputVideoModelsAreNotSubmittedAsTextOnlyJobs() {
        val service = FakeVideoGenerationService()
        val viewModel = newViewModel(videoService = service)
        val requiredInputModel = VIDEO_GENERATION.copy(
            videoGeneration = VIDEO_GENERATION.videoGeneration!!.copy(
                requiredInputModalities = listOf("text", "image"),
            ),
        )
        viewModel.onModelSelect(requiredInputModel)
        viewModel.onInputChange("A fox")

        viewModel.onSend()

        assertEquals(0, service.submissions.size)
        assertEquals(ReplyError.VideoMediaNotSupported, viewModel.uiState.value.replyError)
    }

    @Test
    fun requiredInputModelCannotRetryAVideoThroughTheChatEndpoint() {
        val service = FakeVideoGenerationService()
        val viewModel = newViewModel(videoService = service)
        viewModel.onModelSelect(VIDEO_GENERATION)
        viewModel.onInputChange("A fox")
        viewModel.onSend()
        val generatedMessage = viewModel.uiState.value.messages.last()
        chatService.requests.clear()
        viewModel.onModelSelect(
            VIDEO_GENERATION.copy(
                videoGeneration = VIDEO_GENERATION.videoGeneration!!.copy(
                    requiredInputModalities = listOf("text", "image"),
                ),
            ),
        )

        viewModel.onRetryReply()

        assertEquals(ReplyError.VideoMediaNotSupported, viewModel.uiState.value.replyError)
        assertEquals(generatedMessage, viewModel.uiState.value.messages.last())
        assertEquals(0, chatService.requests.size)
        assertEquals(1, service.submissions.size)
    }

    @Test
    fun imageSendUsesTheDedicatedServiceWithTheExactTypedRequest() {
        val service = FakeImageGenerationService()
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onImageParameterChange("size", "1024x1024")
        viewModel.onImageParameterChange("seed", "42")
        viewModel.onImageParameterChange("guidance", "2.5")
        viewModel.onInputChange("  Draw a cat  ")

        viewModel.onSend()

        val call = service.calls.single()
        assertEquals("sk-test", call.first)
        assertEquals(IMAGE_GENERATION.id, call.second.model)
        assertEquals("Draw a cat", call.second.prompt)
        assertEquals(
            mapOf(
                "size" to JsonPrimitive("1024x1024"),
                "seed" to JsonPrimitive(42),
                "guidance" to JsonPrimitive(2.5),
            ),
            call.second.parameters,
        )
        assertTrue(chatService.requests.isEmpty())
        assertTrue(chatService.uploads.isEmpty())
        assertNull(viewModel.uiState.value.replyError)
    }

    @Test
    fun singleImageEndpointsHideCountAndOmitItsSavedValue() {
        val model = imageGenerationWithCount()
        settings.saveModelImageSettings(
            model.id,
            ModelImageSettings(mapOf("n" to "3", "seed" to "42")),
        )
        val transport = ImageEndpointsTransport {
            """{"endpoints":[
                {"supported_parameters":{"n":{"type":"range","min":1,"max":1}}},
                {"supported_parameters":{"n":{"type":"range","min":1,"max":1}}}
            ]}"""
        }
        val service = FakeImageGenerationService()
        viewModel = newViewModel(modelsTransport = transport, imageService = service)

        viewModel.onModelSelect(model)

        assertEquals(
            listOf("size", "seed", "guidance"),
            viewModel.uiState.value.selectedModel?.imageParameters?.keys?.toList(),
        )
        assertEquals(
            listOf("https://openrouter.ai/api/v1/images/models/test/dedicated-image/endpoints"),
            transport.imageRequests,
        )

        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()

        assertEquals(mapOf("seed" to JsonPrimitive(42)), service.calls.single().second.parameters)
    }

    @Test
    fun multipleImageEndpointsKeepCountAndSendItsSavedValue() {
        val model = imageGenerationWithCount()
        settings.saveModelImageSettings(
            model.id,
            ModelImageSettings(mapOf("n" to "3", "seed" to "42")),
        )
        val transport = ImageEndpointsTransport {
            """{"endpoints":[
                {"supported_parameters":{"n":{"type":"range","min":1,"max":1}}},
                {"supported_parameters":{"n":{"type":"range","min":1,"max":4}}}
            ]}"""
        }
        val service = FakeImageGenerationService()
        viewModel = newViewModel(modelsTransport = transport, imageService = service)

        viewModel.onModelSelect(model)

        assertEquals(true, "n" in viewModel.uiState.value.selectedModel?.imageParameters.orEmpty())

        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()

        assertEquals(
            mapOf("seed" to JsonPrimitive(42), "n" to JsonPrimitive(3)),
            service.calls.single().second.parameters,
        )
    }

    @Test
    fun failedImageEndpointReadLeavesCountVisible() {
        val model = imageGenerationWithCount()
        val transport = ImageEndpointsTransport { throw IOException("offline") }
        viewModel = newViewModel(modelsTransport = transport)

        viewModel.onModelSelect(model)

        assertEquals(true, "n" in viewModel.uiState.value.selectedModel?.imageParameters.orEmpty())
        assertNull(viewModel.uiState.value.selectedModel?.imageGeneration?.singleImageOnly)
    }

    @Test
    fun restoredImageModelLoadsSingleImageEndpointState() {
        val model = imageGenerationWithCount()
        settings.saveSelectedModel(model)
        settings.saveSelectedModelFromCatalog(true)
        val transport = ImageEndpointsTransport {
            """{"endpoints":[
                {"supported_parameters":{"n":{"type":"range","min":1,"max":1}}}
            ]}"""
        }

        viewModel = newViewModel(modelsTransport = transport)

        assertEquals(true, viewModel.uiState.value.selectedModel?.imageGeneration?.singleImageOnly)
        assertEquals(false, "n" in viewModel.uiState.value.selectedModel?.imageParameters.orEmpty())
        assertEquals(
            listOf("https://openrouter.ai/api/v1/images/models/test/dedicated-image/endpoints"),
            transport.imageRequests,
        )
    }

    @Test
    fun imageEndpointRangesSetBoundsAndRestoreCompression() {
        val model = imageGenerationWithCount()
        settings.saveModelImageSettings(
            model.id,
            ModelImageSettings(
                mapOf("n" to "3", "output_format" to "jpeg", "output_compression" to "65"),
            ),
        )
        val transport = ImageEndpointsTransport {
            """{"endpoints":[
                {"supported_parameters":{
                    $ImageOutputFormatParameterJson,
                    "n":{"type":"range","min":1,"max":4},
                    "output_compression":{"type":"range","min":0,"max":100}
                }},
                {"supported_parameters":{
                    $ImageOutputFormatParameterJson,
                    "n":{"type":"range","min":1,"max":4},
                    "output_compression":{"type":"range","min":0,"max":100}
                }}
            ]}"""
        }
        val service = FakeImageGenerationService()
        viewModel = newViewModel(modelsTransport = transport, imageService = service)

        viewModel.onModelSelect(model)

        val parameters = viewModel.uiState.value.selectedModel?.imageParameters.orEmpty()
        assertEquals(ParameterDescriptor(type = "integer", min = 1.0, max = 4.0), parameters["n"])
        assertEquals(
            ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
            parameters["output_compression"],
        )
        assertEquals("65", viewModel.uiState.value.imageParameterValues["output_compression"])
        assertEquals("jpeg", viewModel.uiState.value.imageParameterValues["output_format"])

        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()

        assertEquals(
            mapOf(
                "n" to JsonPrimitive(3),
                "output_format" to JsonPrimitive("jpeg"),
                "output_compression" to JsonPrimitive(65),
            ),
            service.calls.single().second.parameters,
        )
    }

    @Test
    fun mixedOutputFormatDescriptorsCannotActivateFramesFromSavedValues() {
        val model = imageGenerationWithCount()
        settings.saveModelImageSettings(
            model.id,
            ModelImageSettings(
                mapOf(
                    "output_format" to "gif",
                    "frame_count" to "8",
                    "frame_duration_ms" to "100",
                ),
            ),
        )
        val transport = ImageEndpointsTransport {
            """{"endpoints":[
                {"supported_parameters":{
                    "output_format":{"type":"enum","values":["gif"]},
                    "frame_count":{"type":"range","min":2,"max":64},
                    "frame_duration_ms":{"type":"range","min":20,"max":2000}
                }},
                {"supported_parameters":{
                    "output_format":{"type":"enum","values":["png","gif"]},
                    "frame_count":{"type":"range","min":2,"max":64},
                    "frame_duration_ms":{"type":"range","min":20,"max":2000}
                }}
            ]}"""
        }
        val service = FakeImageGenerationService()
        viewModel = newViewModel(modelsTransport = transport, imageService = service)

        viewModel.onModelSelect(model)
        viewModel.onImageParameterChange("seed", "42")

        val state = viewModel.uiState.value
        val parameters = state.selectedModel?.imageParameters.orEmpty()
        assertTrue("output_format" !in parameters)
        assertEquals("gif", state.imageParameterValues["output_format"])
        assertTrue(!isImageParameterApplicable("frame_count", parameters, state.imageParameterValues))
        assertTrue(
            !isImageParameterApplicable("frame_duration_ms", parameters, state.imageParameterValues),
        )

        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()

        assertEquals(mapOf("seed" to JsonPrimitive(42L)), service.calls.single().second.parameters)
    }

    @Test
    fun compressionOnlyEndpointKeepsLegacyVisibilityAndRequest() {
        val model = imageGenerationWithCount()
        settings.saveModelImageSettings(
            model.id,
            ModelImageSettings(mapOf("output_compression" to "65")),
        )
        val transport = ImageEndpointsTransport {
            """{"endpoints":[{"supported_parameters":{
                "output_compression":{"type":"range","min":0,"max":100}
            }}]}"""
        }
        val service = FakeImageGenerationService()
        viewModel = newViewModel(modelsTransport = transport, imageService = service)

        viewModel.onModelSelect(model)

        val state = viewModel.uiState.value
        val parameters = state.selectedModel?.imageParameters.orEmpty()
        assertTrue("output_format" !in parameters)
        assertEquals("65", state.imageParameterValues["output_compression"])
        assertTrue(isImageParameterApplicable("output_compression", parameters, state.imageParameterValues))

        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()

        assertEquals(
            mapOf("output_compression" to JsonPrimitive(65L)),
            service.calls.single().second.parameters,
        )
    }

    @Test
    fun gifEndpointDescriptorsRestoreAndSendFrameParameters() {
        val model = imageGenerationWithCount()
        settings.saveModelImageSettings(
            model.id,
            ModelImageSettings(
                mapOf(
                    "output_format" to "gif",
                    "frame_count" to "8",
                    "frame_duration_ms" to "100",
                ),
            ),
        )
        val transport = ImageEndpointsTransport {
            """{"endpoints":[{"supported_parameters":{
                $ImageOutputFormatParameterJson,
                "frame_count":{"type":"range","min":2,"max":64},
                "frame_duration_ms":{"type":"range","min":20,"max":2000}
            }}]}"""
        }
        val service = FakeImageGenerationService()
        viewModel = newViewModel(modelsTransport = transport, imageService = service)

        viewModel.onModelSelect(model)

        val state = viewModel.uiState.value
        val parameters = state.selectedModel?.imageParameters.orEmpty()
        assertEquals(ImageOutputFormatDescriptor, parameters["output_format"])
        assertEquals(ParameterDescriptor(type = "integer", min = 2.0, max = 64.0), parameters["frame_count"])
        assertEquals(
            ParameterDescriptor(type = "integer", min = 20.0, max = 2_000.0),
            parameters["frame_duration_ms"],
        )
        assertEquals("gif", state.imageParameterValues["output_format"])
        assertEquals("8", state.imageParameterValues["frame_count"])
        assertEquals("100", state.imageParameterValues["frame_duration_ms"])

        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()

        assertEquals(
            mapOf(
                "output_format" to JsonPrimitive("gif"),
                "frame_count" to JsonPrimitive(8),
                "frame_duration_ms" to JsonPrimitive(100),
            ),
            service.calls.single().second.parameters,
        )
    }

    @Test
    fun restoredImageModelRestoresEndpointOnlyCompression() {
        val model = imageGenerationWithCount()
        settings.saveSelectedModel(model)
        settings.saveSelectedModelFromCatalog(true)
        settings.saveModelImageSettings(
            model.id,
            ModelImageSettings(mapOf("output_format" to "jpeg", "output_compression" to "65")),
        )
        val transport = ImageEndpointsTransport {
            """{"endpoints":[{"supported_parameters":{
                $ImageOutputFormatParameterJson,
                "output_compression":{"type":"range","min":0,"max":100}
            }}]}"""
        }

        viewModel = newViewModel(modelsTransport = transport)

        assertEquals("65", viewModel.uiState.value.imageParameterValues["output_compression"])
        assertEquals("jpeg", viewModel.uiState.value.imageParameterValues["output_format"])
        assertEquals(
            ImageOutputFormatDescriptor,
            viewModel.uiState.value.selectedModel?.imageParameters?.get("output_format"),
        )
        assertEquals(
            ParameterDescriptor(type = "integer", min = 0.0, max = 100.0),
            viewModel.uiState.value.selectedModel?.imageParameters?.get("output_compression"),
        )
    }

    @Test
    fun editingBeforeImageEndpointsArrivePreservesSavedEndpointOnlyValues() {
        val model = imageGenerationWithCount()
        settings.saveModelImageSettings(
            model.id,
            ModelImageSettings(
                mapOf("n" to "3", "output_format" to "jpeg", "output_compression" to "65"),
            ),
        )
        val endpointResponse = CompletableDeferred<String>()
        val transport = ImageEndpointsTransport { endpointResponse.await() }
        viewModel = newViewModel(modelsTransport = transport)
        viewModel.onModelSelect(model)
        assertNull(viewModel.uiState.value.imageParameterValues["output_compression"])
        assertNull(viewModel.uiState.value.imageParameterValues["output_format"])

        viewModel.onImageParameterChange("seed", "42")

        val saved = settings.loadModelImageSettings(model.id).values
        assertEquals("3", saved["n"])
        assertEquals("jpeg", saved["output_format"])
        assertEquals("65", saved["output_compression"])
        assertEquals("42", saved["seed"])

        endpointResponse.complete(
            """{"endpoints":[{"supported_parameters":{
                $ImageOutputFormatParameterJson,
                "n":{"type":"range","min":1,"max":4},
                "output_compression":{"type":"range","min":0,"max":100}
            }}]}""",
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("65", viewModel.uiState.value.imageParameterValues["output_compression"])
        assertEquals("jpeg", viewModel.uiState.value.imageParameterValues["output_format"])
        assertEquals("42", viewModel.uiState.value.imageParameterValues["seed"])
    }

    @Test
    fun failedEndpointFetchKeepsCatalogFilteredValuesOutOfLaterEdits() {
        val model = imageGenerationWithCount()
        settings.saveModelImageSettings(
            model.id,
            ModelImageSettings(
                mapOf("n" to "11", "output_format" to "jpeg", "output_compression" to "65"),
            ),
        )
        val transport = ImageEndpointsTransport { throw IOException("offline") }
        val service = FakeImageGenerationService()
        viewModel = newViewModel(modelsTransport = transport, imageService = service)
        viewModel.onModelSelect(model)
        assertNull(viewModel.uiState.value.imageParameterValues["n"])
        assertNull(viewModel.uiState.value.imageParameterValues["output_format"])

        viewModel.onImageParameterChange("seed", "42")

        assertNull(viewModel.uiState.value.imageParameterValues["n"])
        assertEquals("jpeg", viewModel.uiState.value.imageParameterValues["output_format"])
        assertNull(settings.loadModelImageSettings(model.id).values["n"])
        assertEquals("jpeg", settings.loadModelImageSettings(model.id).values["output_format"])
        assertEquals("65", settings.loadModelImageSettings(model.id).values["output_compression"])

        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()

        assertNull(viewModel.uiState.value.replyError)
        val parameters = service.calls.single().second.parameters
        assertFalse(parameters.containsKey("n"))
        assertFalse(parameters.containsKey("output_format"))
        assertFalse(parameters.containsKey("output_compression"))
        assertEquals(JsonPrimitive(42L), parameters["seed"])
    }

    @Test
    fun mixedEndpointCountRangesKeepCatalogFallbackWithoutResurrectingFilteredValues() {
        val model = imageGenerationWithCount()
        settings.saveModelImageSettings(
            model.id,
            ModelImageSettings(
                mapOf("n" to "11", "output_format" to "jpeg", "output_compression" to "65"),
            ),
        )
        val transport = ImageEndpointsTransport {
            """{"endpoints":[
                {"supported_parameters":{
                    $ImageOutputFormatParameterJson,
                    "n":{"type":"range","min":1,"max":4},
                    "output_compression":{"type":"range","min":0,"max":100}
                }},
                {"supported_parameters":{
                    $ImageOutputFormatParameterJson,
                    "n":{"type":"range","min":1,"max":8},
                    "output_compression":{"type":"range","min":0,"max":100}
                }}
            ]}"""
        }
        val service = FakeImageGenerationService()
        viewModel = newViewModel(modelsTransport = transport, imageService = service)
        viewModel.onModelSelect(model)

        viewModel.onImageParameterChange("seed", "42")

        val state = viewModel.uiState.value
        assertNull(state.imageParameterValues["n"])
        assertEquals("jpeg", state.imageParameterValues["output_format"])
        assertEquals("65", state.imageParameterValues["output_compression"])
        assertEquals(10.0, state.selectedModel?.imageParameters?.get("n")?.max)
        assertNull(settings.loadModelImageSettings(model.id).values["n"])

        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()

        assertNull(viewModel.uiState.value.replyError)
        val parameters = service.calls.single().second.parameters
        assertFalse(parameters.containsKey("n"))
        assertEquals(JsonPrimitive("jpeg"), parameters["output_format"])
        assertEquals(JsonPrimitive(65L), parameters["output_compression"])
        assertEquals(JsonPrimitive(42L), parameters["seed"])
    }

    @Test
    fun endpointCompressionRangeRejectsSavedOutOfRangeValue() {
        val model = imageGenerationWithCount()
        settings.saveModelImageSettings(
            model.id,
            ModelImageSettings(mapOf("output_format" to "jpeg", "output_compression" to "5")),
        )
        val transport = ImageEndpointsTransport {
            """{"endpoints":[{"supported_parameters":{
                $ImageOutputFormatParameterJson,
                "output_compression":{"type":"range","min":10,"max":20}
            }}]}"""
        }
        val service = FakeImageGenerationService()
        viewModel = newViewModel(modelsTransport = transport, imageService = service)
        viewModel.onModelSelect(model)
        viewModel.onInputChange("Draw a cat")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals("5", state.imageParameterValues["output_compression"])
        assertEquals(
            ReplyError.ImageGeneration(
                ImageGenerationError.InvalidParameter(
                    parameter = "output_compression",
                    reason = GenerationParameterErrorReason.Range,
                    min = 10.0,
                    max = 20.0,
                ),
            ),
            state.replyError,
        )
        assertEquals("Draw a cat", state.inputText)
        assertTrue(service.calls.isEmpty())
    }

    @Test
    fun invalidImageEditCannotSendPreviousValidValue() {
        val model = imageGenerationWithCount()
        val service = FakeImageGenerationService()
        viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(model)
        viewModel.onImageParameterChange("n", "2")
        viewModel.onImageParameterChange("n", "11")
        viewModel.onInputChange("Draw a cat")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals("11", state.imageParameterValues["n"])
        assertEquals(
            ReplyError.ImageGeneration(
                ImageGenerationError.InvalidParameter(
                    parameter = "n",
                    reason = GenerationParameterErrorReason.Range,
                    min = 1.0,
                    max = 10.0,
                ),
            ),
            state.replyError,
        )
        assertTrue(service.calls.isEmpty())
    }

    @Test
    fun imageSendSavesMultipleImagesInOrderAndReloadsTheChatHistory() {
        val first = pngDataUrl(width = 1, height = 1)
        val second = pngDataUrl(width = 2, height = 3)
        val service = FakeImageGenerationService().apply {
            results = listOf(ImageGenerationResult(first), ImageGenerationResult(second))
        }
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onInputChange("Draw two cats")

        viewModel.onSend()

        val content = GeneratedImage(first, width = 1, height = 1).asBlock() +
            GeneratedImage(second, width = 2, height = 3).asBlock()
        val expected = listOf(
            ChatMessage(ChatRole.USER, "Draw two cats"),
            ChatMessage(ChatRole.ASSISTANT, content, modelName = "Dedicated Image"),
        )
        val state = viewModel.uiState.value
        assertEquals(expected, state.messages)
        assertEquals(expected, savedMessagesOf(state.chats.single().id))
        assertFalse(state.replying)

        val reloaded = newViewModel(imageService = service)

        assertEquals(expected, reloaded.uiState.value.messages)
        assertEquals(state.chats, reloaded.uiState.value.chats)
    }

    @Test
    fun imageParametersAreKeptPerModelAndRestoredAfterRecreation() {
        val viewModel = newViewModel()
        val otherModel = IMAGE_GENERATION.copy(id = "test/other-image", name = "Test: Other Image")
        val firstValues = mapOf("size" to "1024x1024", "seed" to "42")
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onImageParameterChange("size", "1024x1024")
        viewModel.onImageParameterChange("seed", "42")
        viewModel.onImageParameterChange("undeclared", "ignored")
        assertEquals(firstValues, viewModel.uiState.value.imageParameterValues)

        viewModel.onModelSelect(otherModel)
        assertTrue(viewModel.uiState.value.imageParameterValues.isEmpty())
        viewModel.onImageParameterChange("guidance", "4.5")
        viewModel.onModelSelect(IMAGE_GENERATION)
        assertEquals(firstValues, viewModel.uiState.value.imageParameterValues)
        assertEquals(ModelImageSettings(firstValues), settings.loadModelImageSettings(IMAGE_GENERATION.id))

        val recreated = newViewModel(SettingsRepository(preferences, testSecretCipher()))
        assertEquals(firstValues, recreated.uiState.value.imageParameterValues)
        recreated.onModelSelect(otherModel)
        assertEquals(mapOf("guidance" to "4.5"), recreated.uiState.value.imageParameterValues)
        assertEquals(
            ModelImageSettings(mapOf("guidance" to "4.5")),
            settings.loadModelImageSettings(otherModel.id),
        )
    }

    @Test
    fun invalidAndUndeclaredImageParametersAreFilteredWhenSettingsAreRestored() {
        settings.saveModelImageSettings(
            IMAGE_GENERATION.id,
            ModelImageSettings(
                mapOf(
                    "size" to " 1024x1024 ",
                    "seed" to "not-an-integer",
                    "guidance" to "99",
                    "undeclared" to "ignored",
                ),
            ),
        )
        settings.saveSelectedModel(IMAGE_GENERATION)
        settings.saveSelectedModelFromCatalog(true)
        val service = FakeImageGenerationService()
        val restored = newViewModel(imageService = service)
        assertEquals(mapOf("size" to "1024x1024"), restored.uiState.value.imageParameterValues)
        restored.onInputChange("Draw a cat")

        restored.onSend()

        assertEquals(
            mapOf("size" to JsonPrimitive("1024x1024")),
            service.calls.single().second.parameters,
        )
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun retryingAnImageReplyCallsOnlyTheImageServiceAgain() {
        val first = pngDataUrl(width = 1, height = 1)
        val second = pngDataUrl(width = 2, height = 2)
        val service = FakeImageGenerationService().apply {
            results = listOf(ImageGenerationResult(first))
        }
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onImageParameterChange("seed", "42")
        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()
        service.results = listOf(ImageGenerationResult(second))

        viewModel.onRetryReply()

        assertEquals(2, service.calls.size)
        assertEquals(service.calls.first().second, service.calls.last().second)
        assertTrue(chatService.requests.isEmpty())
        val messages = viewModel.uiState.value.messages
        assertEquals(2, messages.size)
        assertEquals(
            GeneratedImage(second, width = 2, height = 2).asBlock(),
            messages.last().content,
        )
        assertEquals("Dedicated Image", messages.last().modelName)
        assertEquals(messages, savedMessagesOf(viewModel.uiState.value.currentChatId!!))
        assertNull(viewModel.uiState.value.replyError)
    }

    @Test
    fun imageSendRejectsPickedAttachmentsWithoutARequest() {
        val service = FakeImageGenerationService()
        val viewModel = newViewModel(imageService = service)
        val picked = Uri.parse("content://picked/image")
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onMediaSelected(listOf(picked))
        viewModel.onInputChange("Edit this image")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.ImageMediaNotSupported, state.replyError)
        assertEquals("Edit this image", state.inputText)
        assertEquals(listOf(picked), state.pickedMedia)
        assertTrue(state.messages.isEmpty())
        assertTrue(service.calls.isEmpty())
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun imageModelRequiringReferencesIsRejectedWithoutARequest() {
        val service = FakeImageGenerationService()
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(imageModelRequiringReferences())
        viewModel.onInputChange("Draw a cat")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.ImageMediaNotSupported, state.replyError)
        assertEquals("Draw a cat", state.inputText)
        assertTrue(state.messages.isEmpty())
        assertTrue(service.calls.isEmpty())
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun requiredReferenceImageModelCannotRetryThroughChat() {
        val service = FakeImageGenerationService()
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()
        val generatedMessage = viewModel.uiState.value.messages.last()
        viewModel.onModelSelect(imageModelRequiringReferences())

        viewModel.onRetryReply()

        assertEquals(ReplyError.ImageMediaNotSupported, viewModel.uiState.value.replyError)
        assertEquals(generatedMessage, viewModel.uiState.value.messages.last())
        assertEquals(1, service.calls.size)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun invalidImageParameterKeepsTheInputAndReportsImageGenerationError() {
        val service = FakeImageGenerationService()
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onImageParameterChange("seed", "not-an-integer")
        viewModel.onInputChange("Draw a cat")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(
            ReplyError.ImageGeneration(
                ImageGenerationError.InvalidParameter(
                    parameter = "seed",
                    reason = GenerationParameterErrorReason.Integer,
                ),
            ),
            state.replyError,
        )
        assertEquals("Draw a cat", state.inputText)
        assertTrue(state.messages.isEmpty())
        assertFalse(state.replying)
        assertTrue(service.calls.isEmpty())
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun imageSendWithoutAServiceReportsUnavailableAndKeepsTheInput() {
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onInputChange("Draw a cat")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.ImageGenerationUnavailable, state.replyError)
        assertEquals("Draw a cat", state.inputText)
        assertTrue(state.messages.isEmpty())
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun imageServiceIOExceptionRemovesTheEmptyPlaceholderAndReportsFailure() {
        val service = FakeImageGenerationService().apply {
            failure = IOException("network down")
        }
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onInputChange("Draw a cat")

        viewModel.onSend()

        val state = viewModel.uiState.value
        val expected = listOf(ChatMessage(ChatRole.USER, "Draw a cat"))
        assertEquals(expected, state.messages)
        assertEquals(ReplyError.Failed("network down"), state.replyError)
        assertFalse(state.replying)
        assertEquals("", state.inputText)
        assertEquals(expected, savedMessagesOf(state.chats.single().id))
        assertEquals(1, service.calls.size)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun undecodableImageDataReportsFailureInsteadOfSavingABlankReply() {
        val service = FakeImageGenerationService().apply {
            results = listOf(ImageGenerationResult("data:image/svg+xml;base64,PHN2Zz48L3N2Zz4="))
        }
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onInputChange("Draw a cat")

        viewModel.onSend()

        val state = viewModel.uiState.value
        val expected = listOf(ChatMessage(ChatRole.USER, "Draw a cat"))
        assertEquals(expected, state.messages)
        assertEquals(ReplyError.Failed("Unsupported image media type: image/svg+xml"), state.replyError)
        assertEquals(expected, savedMessagesOf(state.chats.single().id))
    }

    @Test
    fun invalidImageBase64ReportsFailureInsteadOfSavingABlankReply() {
        val service = FakeImageGenerationService().apply {
            results = listOf(ImageGenerationResult("data:image/png;base64,%%%"))
        }
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onInputChange("Draw a cat")

        viewModel.onSend()

        val state = viewModel.uiState.value
        val expected = listOf(ChatMessage(ChatRole.USER, "Draw a cat"))
        assertEquals(expected, state.messages)
        assertEquals(ReplyError.Failed("Unsupported or invalid image data"), state.replyError)
        assertEquals(expected, savedMessagesOf(state.chats.single().id))
    }

    @Test
    fun stoppingImageGenerationBeforeTheFirstResultLeavesNoEmptyReply() {
        val service = FakeImageGenerationService().apply {
            generateBlock = { awaitCancellation() }
        }
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()
        assertTrue(viewModel.uiState.value.replying)

        viewModel.onStopReply()

        val state = viewModel.uiState.value
        val expected = listOf(ChatMessage(ChatRole.USER, "Draw a cat"))
        assertEquals(expected, state.messages)
        assertEquals(expected, savedMessagesOf(state.chats.single().id))
        assertFalse(state.replying)
    }

    @Test
    fun stoppingAnImageRetryRestoresThePreviousReply() {
        val service = FakeImageGenerationService()
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()
        val previousMessages = viewModel.uiState.value.messages
        service.generateBlock = { awaitCancellation() }
        viewModel.onRetryReply()
        assertTrue(viewModel.uiState.value.replying)

        viewModel.onStopReply()

        val state = viewModel.uiState.value
        assertEquals(previousMessages, state.messages)
        assertEquals(previousMessages, savedMessagesOf(state.chats.single().id))
        assertEquals(2, service.calls.size)
        assertFalse(state.replying)
    }

    @Test
    fun failedImageRetrySaveRestoresThePreviousReplyWithoutCallingTheService() {
        var failSaves = false
        var saveAttempts = 0
        val storageDispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                if (failSaves) {
                    saveAttempts++
                    if (saveAttempts == 2) File(chatDirectory, "index.json").deleteRecursively()
                }
                block.run()
            }
        }
        val service = FakeImageGenerationService()
        val viewModel = newViewModel(imageService = service, storageDispatcher = storageDispatcher)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()
        val previousMessages = viewModel.uiState.value.messages
        chatDirectory.deleteRecursively()
        File(chatDirectory, "index.json").mkdirs()
        failSaves = true

        viewModel.onRetryReply()

        val state = viewModel.uiState.value
        assertEquals(previousMessages, state.messages)
        assertEquals(ReplyError.ChatSaveFailed, state.replyError)
        assertEquals(previousMessages, savedMessagesOf(state.chats.single().id))
        assertEquals(1, service.calls.size)
        assertEquals(2, saveAttempts)
        assertFalse(state.replying)
    }

    @Test
    fun dualCapabilityModelDoesNotRetryAnImageThroughTheImageService() {
        val service = FakeImageGenerationService()
        val viewModel = newViewModel(imageService = service)
        viewModel.onModelSelect(IMAGE_GENERATION)
        viewModel.onInputChange("Draw a cat")
        viewModel.onSend()
        val dualModel = dualCapabilityModel()
        viewModel.onModelSelect(dualModel)

        viewModel.onRetryReply()

        assertEquals(1, service.calls.size)
        assertEquals(dualModel.id, chatService.requests.single().model)
        assertEquals("Hello", viewModel.uiState.value.messages.last().content)
    }

    @Test
    fun dualCapabilityModelDoesNotFetchOrEditImageParameters() {
        val transport = ImageEndpointsTransport { """{"endpoints":[]}""" }
        val viewModel = newViewModel(modelsTransport = transport)
        val model = dualCapabilityModel()

        viewModel.onModelSelect(model)
        viewModel.onImageParameterChange("seed", "99")

        assertTrue(transport.imageRequests.isEmpty())
        assertTrue(viewModel.uiState.value.imageParameterValues.isEmpty())
    }

    @Test
    fun ordinaryImageOutputModelWithoutDedicatedCapabilitiesStillUsesChat() {
        val service = FakeImageGenerationService()
        val viewModel = newViewModel(imageService = service)
        val model = IMAGE_GENERATION.copy(imageGeneration = null)
        viewModel.onModelSelect(model)
        viewModel.onInputChange("Draw a cat")

        viewModel.onSend()

        assertTrue(service.calls.isEmpty())
        assertEquals(model.id, chatService.requests.single().model)
        assertEquals("Hello", viewModel.uiState.value.messages.last().content)
        assertNull(viewModel.uiState.value.replyError)
    }

    @Test
    fun speechSendUsesDedicatedServiceAndPersistsPlayableAudio() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val service = FakeAudioGenerationService().apply {
            speechResult = AudioSpeechResult(bytes, "audio/mpeg")
        }
        val viewModel = newViewModel(audioService = service)
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onAudioParameterChange("voice", "alloy")
        viewModel.onAudioParameterChange("speed", "1.5")
        viewModel.onInputChange("  Read this  ")

        viewModel.onSend()

        val call = service.speechCalls.single()
        assertEquals("sk-test", call.first)
        assertEquals(SPEECH_GENERATION.id, call.second.model)
        assertEquals("Read this", call.second.input)
        assertEquals(
            mapOf("voice" to JsonPrimitive("alloy"), "speed" to JsonPrimitive(1.5)),
            call.second.parameters,
        )
        assertTrue(service.transcriptionCalls.isEmpty())
        assertTrue(chatService.requests.isEmpty())
        val messages = viewModel.uiState.value.messages
        assertEquals(ChatMessage(ChatRole.USER, "Read this"), messages.first())
        val assistant = messages.last()
        assertEquals(ChatRole.ASSISTANT, assistant.role)
        assertEquals("", assistant.content)
        val reference = assistant.generatedAudios.single()
        assertArrayEquals(bytes, attachments.read(reference))
        assertEquals("data:audio/mpeg;base64,AQIDBA==", dataUrlOf(reference))
        assertEquals(messages, savedMessagesOf(viewModel.uiState.value.currentChatId!!))

        val reloaded = newViewModel(audioService = service)

        assertEquals(messages, reloaded.uiState.value.messages)
        assertArrayEquals(bytes, attachments.read(reloaded.uiState.value.messages.last().generatedAudios.single()))
    }

    @Test
    fun transcriptionSendUsesExactAudioPromptAndParameters() {
        val bytes = byteArrayOf(9, 8, 7)
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(
            audioService = service,
            readMedia = {
                ready(
                    "data:audio/mpeg;base64,${Base64.getEncoder().encodeToString(bytes)}",
                    name = "original clip.mp3",
                )
            },
        )
        viewModel.onModelSelect(TRANSCRIPTION)
        viewModel.onAudioParameterChange("language", "en")
        viewModel.onMediaSelected(listOf(Uri.parse("content://picked/audio")))
        viewModel.onInputChange("  Transcribe exactly  ")

        viewModel.onSend()

        val call = service.transcriptionCalls.single()
        assertEquals("sk-test", call.first)
        val request = call.second
        assertEquals(TRANSCRIPTION.id, request.model)
        assertEquals("Transcribe exactly", request.prompt)
        assertArrayEquals(bytes, request.audio.bytes)
        assertEquals("audio/mpeg", request.audio.mimeType)
        assertEquals("mp3", request.audio.format)
        assertEquals("original clip.mp3", request.audio.name)
        assertEquals(
            mapOf("language" to JsonPrimitive("en")),
            request.parameters,
        )
        assertTrue(service.speechCalls.isEmpty())
        assertTrue(chatService.requests.isEmpty())
        val messages = viewModel.uiState.value.messages
        val user = messages.first()
        assertEquals("Transcribe exactly", user.content)
        assertEquals(listOf("original clip.mp3"), user.audioNames)
        assertArrayEquals(bytes, attachments.read(user.audios.single()))
        assertEquals("Transcribed text", messages.last().content)
        assertEquals(messages, savedMessagesOf(viewModel.uiState.value.currentChatId!!))
    }

    @Test
    fun audioOnlyTranscriptionSendNeedsNoPrompt() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(
            audioService = service,
            readMedia = { ready("data:audio/wav;base64,AQID", name = "clip.wav") },
        )
        viewModel.onModelSelect(TRANSCRIPTION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://picked/audio")))

        viewModel.onSend()

        val request = service.transcriptionCalls.single().second
        assertEquals("", request.prompt)
        assertEquals("wav", request.audio.format)
        assertEquals("clip.wav", request.audio.name)
        assertEquals("", viewModel.uiState.value.messages.first().content)
        assertEquals("Transcribed text", viewModel.uiState.value.messages.last().content)
        assertEquals("clip.wav", viewModel.uiState.value.chats.single().title)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun transcriptionTakesPriorityWhenModelAlsoGeneratesSpeech() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(
            audioService = service,
            readMedia = { ready("data:audio/wav;base64,AQID", name = "clip.wav") },
        )
        viewModel.onModelSelect(dualAudioModel())
        viewModel.onMediaSelected(listOf(Uri.parse("content://picked/audio")))
        viewModel.onInputChange("Transcribe")

        viewModel.onSend()

        assertEquals(1, service.transcriptionCalls.size)
        assertTrue(service.speechCalls.isEmpty())
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun transcriptionSendRejectsWrongAttachmentCountsAndTypes() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(audioService = service)
        val first = Uri.parse("content://picked/first")
        val second = Uri.parse("content://picked/second")
        viewModel.onModelSelect(TRANSCRIPTION)
        viewModel.onInputChange("Transcribe")

        viewModel.onSend()

        assertEquals(ReplyError.TranscriptionMediaNotSupported, viewModel.uiState.value.replyError)
        viewModel.onMediaSelected(listOf(first, second))
        viewModel.onSend()
        assertEquals(ReplyError.TranscriptionMediaNotSupported, viewModel.uiState.value.replyError)
        viewModel.onMediaRemoved(second)
        viewModel.onSend()

        assertEquals(ReplyError.TranscriptionMediaNotSupported, viewModel.uiState.value.replyError)
        assertEquals("Transcribe", viewModel.uiState.value.inputText)
        assertEquals(listOf(first), viewModel.uiState.value.pickedMedia)
        assertTrue(service.transcriptionCalls.isEmpty())
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun speechSendRejectsAttachmentsWithoutARequest() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(audioService = service)
        val picked = Uri.parse("content://picked/image")
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onMediaSelected(listOf(picked))
        viewModel.onInputChange("Read this")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.SpeechMediaNotSupported, state.replyError)
        assertEquals("Read this", state.inputText)
        assertEquals(listOf(picked), state.pickedMedia)
        assertTrue(state.messages.isEmpty())
        assertTrue(service.speechCalls.isEmpty())
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun refreshRestoresDedicatedAudioMetadataAndFilteredSettings() {
        val speechModelsUrl = "https://openrouter.ai/api/v1/audio/speech/models"
        val requests = mutableListOf<String>()
        val transport = object : ModelsTransport {
            override suspend fun get(url: String, bearerToken: String?): String {
                requests += url
                return when (url) {
                    speechModelsUrl -> """
                        {"data":[{
                          "id":"test/dedicated-speech",
                          "name":"Refreshed speech",
                          "input_modalities":[{"type":"text"}],
                          "output_modalities":[{
                            "type":"speech",
                            "supported_parameters":{
                              "voice":{"type":"enum","values":["alloy","verse"]},
                              "speed":{"type":"number","min":0.25,"max":4.0}
                            }
                          }]
                        }]}
                    """.trimIndent()
                    "https://openrouter.ai/api/v1/audio/transcriptions/models",
                    "https://openrouter.ai/api/v1/images/models",
                    "https://openrouter.ai/api/v1/videos/models" -> EmptyCatalog
                    else -> """
                        {"data":[{
                          "id":"test/dedicated-speech",
                          "name":"Saved speech",
                          "architecture":{
                            "input_modalities":["text"],
                            "output_modalities":["speech"]
                          },
                          "endpoints":["/api/v1/audio/speech"]
                        }]}
                    """.trimIndent()
                }
            }
        }
        settings.saveSelectedModel(SPEECH_GENERATION.copy(audioGeneration = null))
        settings.saveSelectedModelFromCatalog(false)
        settings.saveModelAudioSettings(
            SPEECH_GENERATION.id,
            ModelAudioSettings(
                mapOf("voice" to " alloy ", "speed" to "99", "undeclared" to "ignored"),
            ),
        )

        val viewModel = newViewModel(
            settingsRepository = settings,
            modelsTransport = transport,
        )

        val selected = viewModel.uiState.value.selectedModel
        assertNotNull(selected?.audioGeneration)
        assertEquals(true, selected?.supportsTextToSpeechGeneration)
        assertEquals(mapOf("voice" to "alloy"), viewModel.uiState.value.audioParameterValues)
        assertNotNull(settings.loadSelectedModel()?.audioGeneration)
        assertTrue(requests.contains(speechModelsUrl))
    }

    @Test
    fun audioParametersAreFilteredSavedPerModelAndClearedOnRemove() {
        settings.saveModelAudioSettings(
            SPEECH_GENERATION.id,
            ModelAudioSettings(
                mapOf("voice" to " alloy ", "speed" to "99", "undeclared" to "ignored"),
            ),
        )
        settings.saveSelectedModel(SPEECH_GENERATION)
        settings.saveSelectedModelFromCatalog(true)
        val service = FakeAudioGenerationService()
        val restored = newViewModel(audioService = service)
        assertEquals(mapOf("voice" to "alloy"), restored.uiState.value.audioParameterValues)
        restored.onAudioParameterChange("speed", "1.25")
        restored.onAudioParameterChange("undeclared", "ignored")
        val expected = mapOf("voice" to "alloy", "speed" to "1.25")
        assertEquals(expected, restored.uiState.value.audioParameterValues)
        assertEquals(ModelAudioSettings(expected), settings.loadModelAudioSettings(SPEECH_GENERATION.id))
        val other = SPEECH_GENERATION.copy(id = "test/other-speech")

        restored.onModelSelect(other)

        assertTrue(restored.uiState.value.audioParameterValues.isEmpty())
        restored.onAudioParameterChange("voice", "verse")
        restored.onModelSelect(SPEECH_GENERATION)
        assertEquals(expected, restored.uiState.value.audioParameterValues)
        val recreated = newViewModel(
            SettingsRepository(preferences, testSecretCipher()),
            audioService = service,
        )
        assertEquals(expected, recreated.uiState.value.audioParameterValues)
        recreated.onModelRemove()
        assertTrue(recreated.uiState.value.audioParameterValues.isEmpty())
        recreated.onModelSelect(GPT)
        recreated.onAudioParameterChange("voice", "alloy")
        assertTrue(recreated.uiState.value.audioParameterValues.isEmpty())
    }

    @Test
    fun audioParameterChangesAreRejectedWhileReplying() {
        val service = FakeAudioGenerationService().apply {
            speechBlock = { awaitCancellation() }
        }
        val viewModel = newViewModel(audioService = service)
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onInputChange("Read this")
        viewModel.onSend()
        assertTrue(viewModel.uiState.value.replying)

        viewModel.onAudioParameterChange("voice", "alloy")

        assertTrue(viewModel.uiState.value.audioParameterValues.isEmpty())
        assertTrue(settings.loadModelAudioSettings(SPEECH_GENERATION.id).values.isEmpty())
        viewModel.onStopReply()
        assertEquals(listOf(ChatMessage(ChatRole.USER, "Read this")), viewModel.uiState.value.messages)
        assertFalse(viewModel.uiState.value.replying)
    }

    @Test
    fun invalidAudioParameterKeepsInputAndReportsAudioGenerationError() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(audioService = service)
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onAudioParameterChange("speed", "99")
        viewModel.onInputChange("Read this")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(
            ReplyError.AudioGeneration(
                AudioGenerationError.InvalidParameter(
                    parameter = "speed",
                    reason = GenerationParameterErrorReason.Range,
                    min = 0.25,
                    max = 4.0,
                ),
            ),
            state.replyError,
        )
        assertEquals("Read this", state.inputText)
        assertTrue(state.messages.isEmpty())
        assertTrue(service.speechCalls.isEmpty())
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun audioSendWithoutServiceReportsUnavailable() {
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onInputChange("Read this")

        viewModel.onSend()

        assertEquals(ReplyError.AudioGenerationUnavailable, viewModel.uiState.value.replyError)
        assertEquals("Read this", viewModel.uiState.value.inputText)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun retryingSpeechUsesOnlyAudioServiceAndDeletesReplacedAttachment() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(audioService = service)
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onAudioParameterChange("voice", "alloy")
        viewModel.onInputChange("Read this")
        viewModel.onSend()
        val firstRequest = service.speechCalls.single().second
        val firstReference = viewModel.uiState.value.messages.last().generatedAudios.single()
        val secondBytes = byteArrayOf(5, 6, 7)
        service.speechResult = AudioSpeechResult(secondBytes, "audio/wav")

        viewModel.onRetryReply()

        assertEquals(2, service.speechCalls.size)
        assertEquals(firstRequest, service.speechCalls.last().second)
        assertTrue(chatService.requests.isEmpty())
        val messages = viewModel.uiState.value.messages
        assertEquals(2, messages.size)
        assertEquals("", messages.last().content)
        val secondReference = messages.last().generatedAudios.single()
        assertNotEquals(firstReference, secondReference)
        assertNull(attachments.read(firstReference))
        assertArrayEquals(secondBytes, attachments.read(secondReference))
        assertEquals("audio/wav", attachments.labelOf(secondReference))
        assertEquals(messages, savedMessagesOf(viewModel.uiState.value.currentChatId!!))
    }

    @Test
    fun retryingTranscriptionReloadsSavedAudioAndNeverUsesChat() {
        val bytes = byteArrayOf(9, 8, 7)
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(
            audioService = service,
            readMedia = {
                ready(
                    "data:audio/mpeg;base64,${Base64.getEncoder().encodeToString(bytes)}",
                    name = "original clip.mp3",
                )
            },
        )
        viewModel.onModelSelect(TRANSCRIPTION)
        viewModel.onAudioParameterChange("language", "en")
        viewModel.onMediaSelected(listOf(Uri.parse("content://picked/audio")))
        viewModel.onInputChange("Transcribe exactly")
        viewModel.onSend()
        val firstRequest = service.transcriptionCalls.single().second
        val savedReference = viewModel.uiState.value.messages.first().audios.single()
        service.transcriptionResult = "Second transcription"

        viewModel.onRetryReply()

        assertEquals(2, service.transcriptionCalls.size)
        val secondRequest = service.transcriptionCalls.last().second
        assertEquals(firstRequest.model, secondRequest.model)
        assertEquals(firstRequest.prompt, secondRequest.prompt)
        assertEquals(firstRequest.parameters, secondRequest.parameters)
        assertArrayEquals(bytes, secondRequest.audio.bytes)
        assertEquals("audio/mpeg", secondRequest.audio.mimeType)
        assertEquals("mp3", secondRequest.audio.format)
        assertEquals("original clip.mp3", secondRequest.audio.name)
        assertTrue(chatService.requests.isEmpty())
        val messages = viewModel.uiState.value.messages
        assertEquals(savedReference, messages.first().audios.single())
        assertEquals("Second transcription", messages.last().content)
        assertEquals(messages, savedMessagesOf(viewModel.uiState.value.currentChatId!!))
    }

    @Test
    fun retryingTranscriptionWithMissingAudioRestoresPreviousReply() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(
            audioService = service,
            readMedia = { ready("data:audio/wav;base64,AQID", name = "clip.wav") },
        )
        viewModel.onModelSelect(TRANSCRIPTION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://picked/audio")))
        viewModel.onSend()
        val previousMessages = viewModel.uiState.value.messages
        attachments.delete(previousMessages.first().audios)

        viewModel.onRetryReply()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.UnreadableImage, state.replyError)
        assertEquals(previousMessages, state.messages)
        assertEquals(previousMessages, savedMessagesOf(state.currentChatId!!))
        assertEquals(1, service.transcriptionCalls.size)
        assertTrue(chatService.requests.isEmpty())
        assertFalse(state.replying)
    }

    @Test
    fun retryingTranscriptionWithWrongSavedMediaDoesNotCallServices() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(audioService = service)
        viewModel.onModelSelect(VISION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://picked/image")))
        viewModel.onInputChange("Look")
        viewModel.onSend()
        val previousMessages = viewModel.uiState.value.messages
        chatService.requests.clear()
        viewModel.onModelSelect(TRANSCRIPTION)

        viewModel.onRetryReply()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.TranscriptionMediaNotSupported, state.replyError)
        assertEquals(previousMessages, state.messages)
        assertTrue(service.transcriptionCalls.isEmpty())
        assertTrue(service.speechCalls.isEmpty())
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun blankTranscriptionRemovesPlaceholderAndPersistsOnlyUserAudio() {
        val service = FakeAudioGenerationService().apply {
            transcriptionResult = "  \n "
        }
        val viewModel = newViewModel(
            audioService = service,
            readMedia = { ready("data:audio/wav;base64,AQID", name = "clip.wav") },
        )
        viewModel.onModelSelect(TRANSCRIPTION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://picked/audio")))
        viewModel.onInputChange("Transcribe")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.EmptyTranscription, state.replyError)
        assertEquals(1, state.messages.size)
        assertEquals(ChatRole.USER, state.messages.single().role)
        assertEquals("Transcribe", state.messages.single().content)
        assertArrayEquals(byteArrayOf(1, 2, 3), attachments.read(state.messages.single().audios.single()))
        assertEquals(state.messages, savedMessagesOf(state.currentChatId!!))
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun speechIOExceptionRemovesPlaceholderAndPersistsOnlyUser() {
        val service = FakeAudioGenerationService().apply {
            speechFailure = IOException("network down")
        }
        val viewModel = newViewModel(audioService = service)
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onInputChange("Read this")

        viewModel.onSend()

        val state = viewModel.uiState.value
        val expected = listOf(ChatMessage(ChatRole.USER, "Read this"))
        assertEquals(expected, state.messages)
        assertEquals(ReplyError.Failed("network down"), state.replyError)
        assertEquals(expected, savedMessagesOf(state.currentChatId!!))
        assertEquals("", state.inputText)
        assertFalse(state.replying)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun transcriptionIOExceptionRemovesPlaceholderAndKeepsUserAudio() {
        val service = FakeAudioGenerationService().apply {
            transcriptionFailure = IOException("network down")
        }
        val viewModel = newViewModel(
            audioService = service,
            readMedia = { ready("data:audio/wav;base64,AQID", name = "clip.wav") },
        )
        viewModel.onModelSelect(TRANSCRIPTION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://picked/audio")))
        viewModel.onInputChange("Transcribe")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.Failed("network down"), state.replyError)
        assertEquals(1, state.messages.size)
        assertEquals(ChatRole.USER, state.messages.single().role)
        assertArrayEquals(byteArrayOf(1, 2, 3), attachments.read(state.messages.single().audios.single()))
        assertEquals(state.messages, savedMessagesOf(state.currentChatId!!))
        assertFalse(state.replying)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun failedSpeechRetryRestoresPreviousReplyAndAttachment() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(audioService = service)
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onInputChange("Read this")
        viewModel.onSend()
        val previousMessages = viewModel.uiState.value.messages
        val reference = previousMessages.last().generatedAudios.single()
        service.speechFailure = IOException("retry failed")

        viewModel.onRetryReply()

        val state = viewModel.uiState.value
        assertEquals(previousMessages, state.messages)
        assertEquals(ReplyError.Failed("retry failed"), state.replyError)
        assertEquals(previousMessages, savedMessagesOf(state.currentChatId!!))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), attachments.read(reference))
        assertEquals(2, service.speechCalls.size)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun cancelledTranscriptionRetryRestoresPreviousReply() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(
            audioService = service,
            readMedia = { ready("data:audio/wav;base64,AQID", name = "clip.wav") },
        )
        viewModel.onModelSelect(TRANSCRIPTION)
        viewModel.onMediaSelected(listOf(Uri.parse("content://picked/audio")))
        viewModel.onSend()
        val previousMessages = viewModel.uiState.value.messages
        service.transcriptionBlock = { awaitCancellation() }
        viewModel.onRetryReply()
        assertTrue(viewModel.uiState.value.replying)

        viewModel.onStopReply()

        val state = viewModel.uiState.value
        assertEquals(previousMessages, state.messages)
        assertEquals(previousMessages, savedMessagesOf(state.currentChatId!!))
        assertEquals(2, service.transcriptionCalls.size)
        assertFalse(state.replying)
        assertTrue(chatService.requests.isEmpty())
    }

    @Test
    fun deletingSpeechReplyDeletesItsGeneratedAudio() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(audioService = service)
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onInputChange("Read this")
        viewModel.onSend()
        val reference = viewModel.uiState.value.messages.last().generatedAudios.single()

        viewModel.onDeleteReply()

        val state = viewModel.uiState.value
        assertEquals(listOf(ChatMessage(ChatRole.USER, "Read this")), state.messages)
        assertNull(attachments.read(reference))
        assertEquals(state.messages, savedMessagesOf(state.currentChatId!!))
    }

    @Test
    fun speechSaveFailureRestoresInputAndDoesNotCallService() {
        chatDirectory.deleteRecursively()
        File(chatDirectory, "index.json").mkdirs()
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(audioService = service)
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onInputChange("Read this")

        viewModel.onSend()

        val state = viewModel.uiState.value
        assertEquals(ReplyError.ChatSaveFailed, state.replyError)
        assertEquals("Read this", state.inputText)
        assertTrue(state.messages.isEmpty())
        assertNull(state.currentChatId)
        assertTrue(state.chats.isEmpty())
        assertTrue(service.speechCalls.isEmpty())
        assertFalse(state.replying)
    }

    @Test
    fun speechFinalSaveFailureRestoresUserMessageAndDeletesNewAudio() {
        val dispatcher = FinalSaveFailureDispatcher()
        val service = FakeAudioGenerationService().apply {
            speechBlock = { dispatcher.armed = true }
        }
        val viewModel = newViewModel(audioService = service, storageDispatcher = dispatcher)
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onInputChange("Read this")

        viewModel.onSend()

        val state = viewModel.uiState.value
        val expected = listOf(ChatMessage(ChatRole.USER, "Read this"))
        assertEquals(expected, state.messages)
        assertEquals(expected, savedMessagesOf(state.currentChatId!!))
        assertEquals(ReplyError.ChatSaveFailed, state.replyError)
        assertTrue(attachmentFiles().isEmpty())
        assertFalse(state.replying)
    }

    @Test
    fun speechRetryFinalSaveFailureRestoresPreviousAudio() {
        val dispatcher = FinalSaveFailureDispatcher()
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(audioService = service, storageDispatcher = dispatcher)
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onInputChange("Read this")
        viewModel.onSend()
        val previousMessages = viewModel.uiState.value.messages
        val previousReference = previousMessages.last().generatedAudios.single()
        val previousFiles = attachmentFiles()
        service.speechBlock = { dispatcher.armed = true }

        viewModel.onRetryReply()

        val state = viewModel.uiState.value
        assertEquals(previousMessages, state.messages)
        assertEquals(previousMessages, savedMessagesOf(state.currentChatId!!))
        assertEquals(ReplyError.ChatSaveFailed, state.replyError)
        assertEquals(previousFiles, attachmentFiles())
        assertTrue(attachments.read(previousReference) != null)
        assertEquals(2, service.speechCalls.size)
        assertFalse(state.replying)
    }

    @Test
    fun cancellationAfterSpeechAttachmentSaveDeletesUnreferencedAudio() {
        withControlledMain { scheduler ->
            lateinit var viewModel: MainViewModel
            val dispatcher = CancelStorageDispatcher(cancelOperation = 1) { viewModel.onStopReply() }
            val service = FakeAudioGenerationService().apply {
                speechBlock = { dispatcher.armed = true }
            }
            viewModel = newViewModel(audioService = service, storageDispatcher = dispatcher)
            viewModel.onModelSelect(SPEECH_GENERATION)
            viewModel.onInputChange("Read this")

            viewModel.onSend()
            scheduler.advanceUntilIdle()

            val state = viewModel.uiState.value
            val expected = listOf(ChatMessage(ChatRole.USER, "Read this"))
            assertEquals(expected, state.messages)
            assertEquals(expected, savedMessagesOf(state.currentChatId!!))
            assertTrue(attachmentFiles().isEmpty())
            assertFalse(state.replying)
        }
    }

    @Test
    fun cancellationDuringTranscriptionAttachmentSavePreservesDraftAndDeletesFile() {
        withControlledMain { scheduler ->
            lateinit var viewModel: MainViewModel
            val dispatcher = CancelStorageDispatcher(cancelOperation = 2) { viewModel.onStopReply() }.apply {
                armed = true
            }
            val service = FakeAudioGenerationService()
            viewModel = newViewModel(
                audioService = service,
                storageDispatcher = dispatcher,
                readMedia = {
                    ready(
                        "data:audio/mpeg;base64,${Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3))}",
                        name = "clip.mp3",
                    )
                },
            )
            viewModel.onModelSelect(TRANSCRIPTION)
            viewModel.onMediaSelected(listOf(Uri.parse("content://picked/audio")))
            viewModel.onInputChange("Transcribe")

            viewModel.onSend()
            scheduler.advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Transcribe", state.inputText)
            assertEquals(1, state.pickedMedia.size)
            assertTrue(state.messages.isEmpty())
            assertTrue(attachmentFiles().isEmpty())
            assertTrue(service.transcriptionCalls.isEmpty())
            assertFalse(state.replying)
        }
    }

    @Test
    fun audioRequestUsesSelectedProviderAndZeroDataRetention() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(
            audioService = service,
            modelsTransport = EndpointsTransport(EndpointsWithProviders),
        )
        viewModel.onModelSelect(SPEECH_GENERATION)
        viewModel.onProviderChange(ANTHROPIC_PROVIDER)
        viewModel.onZeroDataRetentionChange(true)
        viewModel.onInputChange("Read this")

        viewModel.onSend()

        val expected = buildJsonObject {
            put("zdr", true)
            put("only", JsonArray(listOf(JsonPrimitive(ANTHROPIC_PROVIDER.tag))))
        }
        assertEquals(expected, service.speechCalls.single().second.provider)
    }

    @Test
    fun unsupportedAudioModelsNeverFallBackToChat() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(audioService = service)
        val music = GPT.copy(
            id = "test/music",
            architecture = ModelArchitecture(
                inputModalities = listOf("text"),
                outputModalities = listOf("audio"),
            ),
            endpoints = listOf("/api/v1/responses"),
        )
        val realtime = SPEECH_GENERATION.copy(
            id = "test/realtime",
            endpoints = listOf("/api/v1/audio/speech", "/api/v1/realtime"),
        )
        val wrongSpeechEndpoint = SPEECH_GENERATION.copy(
            id = "test/wrong-speech-endpoint",
            endpoints = listOf("/api/v1/batches"),
        )
        val wrongTranscriptionEndpoint = TRANSCRIPTION.copy(
            id = "test/wrong-transcription-endpoint",
            endpoints = listOf("/api/v1/batches"),
        )

        listOf(music, realtime, wrongSpeechEndpoint, wrongTranscriptionEndpoint).forEach { model ->
            viewModel.onModelSelect(model)
            viewModel.onInputChange("Hi")
            viewModel.onSend()

            assertEquals(ReplyError.AudioModelNotSupported, viewModel.uiState.value.replyError)
        }
        assertTrue(chatService.requests.isEmpty())
        assertTrue(service.speechCalls.isEmpty())
        assertTrue(service.transcriptionCalls.isEmpty())
    }

    @Test
    fun ordinaryModelStillUsesChatWithAudioServiceAvailable() {
        val service = FakeAudioGenerationService()
        val viewModel = newViewModel(audioService = service)
        viewModel.onModelSelect(GPT)
        viewModel.onInputChange("Hi")

        viewModel.onSend()

        assertEquals(GPT.id, chatService.requests.single().model)
        assertEquals("Hello", viewModel.uiState.value.messages.last().content)
        assertTrue(service.speechCalls.isEmpty())
        assertTrue(service.transcriptionCalls.isEmpty())
    }

    private fun imageModelRequiringReferences(): OpenRouterModel {
        val capabilities = requireNotNull(IMAGE_GENERATION.imageGeneration)
        return IMAGE_GENERATION.copy(
            imageGeneration = capabilities.copy(
                supportedParameters = capabilities.supportedParameters + (
                    "input_references" to ParameterDescriptor(type = "integer", min = 1.0)
                ),
            ),
        )
    }

    /** The messages saved for chat [id], read back from storage. */
    private fun savedMessagesOf(id: String): List<ChatMessage> =
        requireNotNull(ChatHistoryRepository(chatDirectory, attachments).loadChat(id)).messages

    private fun attachmentFiles(): Set<String> =
        File(RuntimeEnvironment.getApplication().filesDir, "attachments").listFiles()
            ?.map { it.name }?.toSet().orEmpty()

    /** A picked picture whose bytes are the data URL's base64 payload of [name], as a PNG label. */
    private fun readyPicture(name: String): MediaRead.Ready =
        MediaRead.Ready(label = "image/png", bytes = name.toByteArray())

    /** A picked item read from the base64 data URL [dataUrl], with its optional [preview] and [name]. */
    private fun ready(dataUrl: String, preview: ByteArray? = null, name: String? = null): MediaRead.Ready {
        val label = dataUrl.substring("data:".length, dataUrl.indexOf(";base64,"))
        val payload = dataUrl.substringAfter(";base64,")
        return MediaRead.Ready(
            label = label,
            bytes = java.util.Base64.getDecoder().decode(payload),
            preview = preview,
            name = name,
        )
    }

    /** The data URL of the attachment [reference] as it is sent to the model. */
    private fun dataUrlOf(reference: String): String = requireNotNull(attachments.dataUrl(reference))

    private class FakeVideoGenerationService : VideoGenerationService {
        val submissions = mutableListOf<Pair<VideoGenerationRequest, String>>()
        var job = VideoJob(
            id = "video-job",
            pollingUrl = "https://openrouter.ai/api/v1/videos/video-job",
            status = VideoJobStatus.completed,
            unsignedUrls = listOf("https://cdn.example.test/video.mp4"),
        )
        var submitBlock: ((VideoGenerationRequest, String) -> VideoJob)? = null
        var statusBlock: (() -> VideoJob)? = null
        var downloadBlock: ((OutputStream) -> Unit)? = null

        override suspend fun submit(
            apiKey: String,
            request: VideoGenerationRequest,
            idempotencyKey: String,
        ): VideoJob {
            submissions += request to idempotencyKey
            return submitBlock?.invoke(request, idempotencyKey) ?: job
        }

        override suspend fun status(apiKey: String, pollingUrl: String): VideoJob =
            statusBlock?.invoke() ?: job

        override suspend fun download(apiKey: String, contentUrl: String, output: OutputStream) {
            val block = downloadBlock
            if (block != null) block.invoke(output) else output.write(byteArrayOf(1, 2, 3, 4))
        }
    }

    private class FakeImageGenerationService : ImageGenerationService {
        val calls = mutableListOf<Pair<String, ImageGenerationRequest>>()
        var results = listOf(ImageGenerationResult(pngDataUrl(width = 1, height = 1)))
        var failure: IOException? = null
        var generateBlock: (suspend () -> Unit)? = null

        override suspend fun generate(
            apiKey: String,
            request: ImageGenerationRequest,
        ): List<ImageGenerationResult> {
            calls += apiKey to request
            failure?.let { throw it }
            generateBlock?.invoke()
            return results
        }
    }

    private inner class FinalSaveFailureDispatcher : CoroutineDispatcher() {
        var armed = false
        private var operations = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (armed) operations++
            if (armed && operations == 2) {
                File(chatDirectory, "index.json").deleteRecursively()
                File(chatDirectory, "index.json").mkdirs()
            }
            block.run()
            if (armed && operations == 2) {
                File(chatDirectory, "index.json").deleteRecursively()
                armed = false
            }
        }
    }

    private class CancelStorageDispatcher(
        private val cancelOperation: Int,
        private val onCancel: () -> Unit,
    ) : CoroutineDispatcher() {
        var armed = false
        private var operations = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (armed) operations++
            if (armed && operations == cancelOperation) {
                armed = false
                onCancel()
            }
            block.run()
        }
    }

    private class FakeAudioGenerationService : AudioGenerationService {
        val speechCalls = mutableListOf<Pair<String, AudioSpeechRequest>>()
        val transcriptionCalls = mutableListOf<Pair<String, AudioTranscriptionRequest>>()
        var speechResult = AudioSpeechResult(byteArrayOf(1, 2, 3, 4), "audio/mpeg")
        var transcriptionResult = "Transcribed text"
        var speechFailure: IOException? = null
        var transcriptionFailure: IOException? = null
        var speechBlock: (suspend () -> Unit)? = null
        var transcriptionBlock: (suspend () -> Unit)? = null

        override suspend fun generateSpeech(
            apiKey: String,
            request: AudioSpeechRequest,
        ): AudioSpeechResult {
            speechCalls += apiKey to request
            speechFailure?.let { throw it }
            speechBlock?.invoke()
            return speechResult
        }

        override suspend fun transcribe(
            apiKey: String,
            request: AudioTranscriptionRequest,
        ): String {
            transcriptionCalls += apiKey to request
            transcriptionFailure?.let { throw it }
            transcriptionBlock?.invoke()
            return transcriptionResult
        }
    }

    private class FakeAudioRecorder : AudioRecorder {
        var starts = 0
        var startResult = true
        var stopResult: Long? = 1_000L

        override fun start(file: File): Boolean {
            starts++
            if (startResult) file.writeBytes(byteArrayOf(1, 2, 3, 4))
            return startResult
        }

        override fun stop(): Long? = stopResult

        override fun maxAmplitude(): Int = 0

        override fun release(): Boolean = true
    }

    private data class TranscriptionRequest(
        val apiKey: String,
        val modelId: String,
        val file: File,
        val bytes: ByteArray,
    )

    private class FakeAudioTranscriptionService : AudioTranscriptionService {
        var result = "Transcribed"
        var failure: IOException? = null
        val requests = mutableListOf<TranscriptionRequest>()

        override suspend fun transcribe(apiKey: String, modelId: String, file: File): String {
            requests += TranscriptionRequest(apiKey, modelId, file, file.readBytes())
            failure?.let { throw it }
            return result
        }
    }

    private class FakeChatService : ChatService {
        var reply: Flow<String> = flowOf("Hello")

        /** The title the model gives with its chat title tool. It is passed on only to models that support tools. */
        var titleToName: String? = null
        val requests = mutableListOf<Request>()

        /** The references of the pictures uploaded, in order. The n-th picture is given the file id `or_file_n`. */
        val uploads = mutableListOf<String>()

        /** Whether an upload fails, so its picture keeps no file id. */
        var uploadFails = false

        override suspend fun uploadPicture(apiKey: String, reference: String): String? {
            if (uploadFails) return null
            uploads += reference
            return "or_file_${uploads.size}"
        }

        override fun streamReply(
            apiKey: String,
            model: String,
            messages: List<ChatMessage>,
            supportsTools: Boolean,
            webSearch: Boolean,
            webSearchEngine: WebSearchEngine,
            webSearchMode: WebSearchMode?,
            webSearchModeCatalog: WebSearchModeCatalog,
            webSearchContextSize: WebSearchContextSize,
            webSearchMaxSearches: Int,
            webSearchMaxResults: Int,
            webSearchTotalResultsLimit: Int,
            webFetch: Boolean,
            webFetchEngine: WebFetchEngine,
            webFetchMaxUses: Int,
            webFetchMaxContentTokens: Int,
            shell: Boolean,
            datetime: Boolean,
            dateTimeZone: String?,
            nameChat: Boolean,
            onChatTitle: (String) -> Unit,
            zeroDataRetention: Boolean,
            streaming: Boolean,
            reasoning: Boolean,
            reasoningEffort: String?,
            sampling: ModelSamplingSettings,
            fileParserEngine: FileParserEngine,
            providerTag: String?,
        ): Flow<String> {
            requests += Request(
                apiKey,
                model,
                messages,
                supportsTools,
                webSearch,
                webSearchEngine,
                webSearchMode,
                webSearchModeCatalog,
                webSearchContextSize,
                webSearchMaxSearches,
                webSearchMaxResults,
                webSearchTotalResultsLimit,
                webFetch,
                webFetchEngine,
                webFetchMaxUses,
                webFetchMaxContentTokens,
                shell,
                datetime,
                dateTimeZone,
                nameChat,
                zeroDataRetention,
                streaming,
                reasoning,
                reasoningEffort,
                sampling,
                fileParserEngine,
                providerTag,
            )
            if (nameChat && supportsTools) titleToName?.let(onChatTitle)
            return reply
        }

        data class Request(
            val apiKey: String,
            val model: String,
            val messages: List<ChatMessage>,
            val supportsTools: Boolean,
            val webSearch: Boolean,
            val webSearchEngine: WebSearchEngine,
            val webSearchMode: WebSearchMode?,
            val webSearchModeCatalog: WebSearchModeCatalog,
            val webSearchContextSize: WebSearchContextSize,
            val webSearchMaxSearches: Int,
            val webSearchMaxResults: Int,
            val webSearchTotalResultsLimit: Int,
            val webFetch: Boolean,
            val webFetchEngine: WebFetchEngine,
            val webFetchMaxUses: Int,
            val webFetchMaxContentTokens: Int,
            val shell: Boolean,
            val datetime: Boolean,
            val dateTimeZone: String?,
            val nameChat: Boolean,
            val zeroDataRetention: Boolean,
            val streaming: Boolean,
            val reasoning: Boolean,
            val reasoningEffort: String?,
            val sampling: ModelSamplingSettings,
            val fileParserEngine: FileParserEngine,
            val providerTag: String?,
        )
    }

    private class ImageEndpointsTransport(
        private val imageResponse: suspend (String) -> String,
    ) : ModelsTransport {
        val imageRequests = mutableListOf<String>()

        override suspend fun get(url: String, bearerToken: String?): String = when {
            url.contains("/images/models/") -> {
                imageRequests += url
                imageResponse(url)
            }
            url.endsWith("/endpoints") -> EndpointsWithProviders
            else -> EmptyCatalog
        }
    }

    /** Serves [body] as the catalog, or fails as if offline when it is null, and counts the catalog requests. */
    private class CatalogTransport(private val body: String?) : ModelsTransport {
        var requests = 0

        override suspend fun get(url: String, bearerToken: String?): String {
            // The providers of the selected model are read from its endpoints, which these tests do not count.
            if (url == WebSearchToolUrl || url.endsWith("/endpoints")) throw IOException("offline")
            requests++
            return body ?: throw IOException("offline")
        }
    }

    /** Answers endpoint and mode-catalog URLs independently. */
    private class EndpointsTransport(
        private val endpointsBody: String?,
        var modesBody: String? = null,
    ) : ModelsTransport {
        val endpointRequests = mutableListOf<String>()
        val modeRequests = mutableListOf<String>()

        override suspend fun get(url: String, bearerToken: String?): String {
            if (url == WebSearchToolUrl) {
                modeRequests += url
                return modesBody ?: throw IOException("offline")
            }
            if (!url.endsWith("/endpoints")) return EmptyCatalog
            endpointRequests += url
            return endpointsBody ?: throw IOException("offline")
        }
    }

    private companion object {
        val GPT = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o")
        val GPT_WITH_TOOLS = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o", listOf("tools"))
        val VISION = OpenRouterModel(
            "google/gemini-3-flash-preview",
            "Google: Gemini 3 Flash",
            architecture = ModelArchitecture(listOf("text", "image")),
        )
        val FILE_MODEL = OpenRouterModel(
            "google/gemini-2.5-pro",
            "Google: Gemini 2.5 Pro",
            architecture = ModelArchitecture(listOf("text", "image", "file")),
        )
        val VIDEO = OpenRouterModel(
            "google/gemini-2.5-flash",
            "Google: Gemini 2.5 Flash",
            architecture = ModelArchitecture(listOf("text", "image", "video")),
        )
        val VIDEO_GENERATION = OpenRouterModel(
            id = "google/veo-3.1",
            name = "Google: Veo 3.1",
            architecture = ModelArchitecture(outputModalities = listOf("video")),
            endpoints = listOf("/api/v1/videos"),
            videoGeneration = VideoGenerationCapabilities(
                outputModalities = listOf(
                    ModalityDescriptor(
                        type = "video",
                        supportedParameters = mapOf(
                            "duration" to ParameterDescriptor(
                                type = "enum",
                                values = listOf(JsonPrimitive(4), JsonPrimitive(8)),
                                default = JsonPrimitive(4),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val IMAGE_GENERATION = OpenRouterModel(
            id = "test/dedicated-image",
            name = "Test: Dedicated Image",
            architecture = ModelArchitecture(
                inputModalities = listOf("text"),
                outputModalities = listOf("image"),
            ),
            endpoints = listOf("/api/v1/images"),
            imageGeneration = ImageGenerationCapabilities(
                inputModalities = listOf(ModalityDescriptor(type = "text")),
                outputModalities = listOf(
                    ModalityDescriptor(
                        type = "image",
                        supportedParameters = mapOf(
                            "size" to ParameterDescriptor(
                                type = "enum",
                                values = listOf(JsonPrimitive("512x512"), JsonPrimitive("1024x1024")),
                                default = JsonPrimitive("1024x1024"),
                            ),
                            "seed" to ParameterDescriptor(type = "integer", min = 0.0, max = 1_000.0),
                            "guidance" to ParameterDescriptor(type = "number", min = 1.0, max = 10.0),
                        ),
                    ),
                ),
                supportedParameters = mapOf(
                    "input_references" to ParameterDescriptor(type = "integer", min = 0.0),
                ),
            ),
        )
        val SPEECH_GENERATION = OpenRouterModel(
            id = "test/dedicated-speech",
            name = "Test: Dedicated Speech",
            architecture = ModelArchitecture(
                inputModalities = listOf("text"),
                outputModalities = listOf("speech"),
            ),
            endpoints = listOf("/api/v1/audio/speech"),
            audioGeneration = AudioGenerationCapabilities(
                inputModalities = listOf(ModalityDescriptor(type = "text")),
                outputModalities = listOf(
                    ModalityDescriptor(
                        type = "speech",
                        supportedParameters = mapOf(
                            "voice" to ParameterDescriptor(
                                type = "enum",
                                values = listOf(JsonPrimitive("alloy"), JsonPrimitive("verse")),
                            ),
                            "speed" to ParameterDescriptor(type = "number", min = 0.25, max = 4.0),
                        ),
                    ),
                ),
            ),
        )
        val TRANSCRIPTION = OpenRouterModel(
            id = "test/dedicated-transcription",
            name = "Test: Dedicated Transcription",
            architecture = ModelArchitecture(
                inputModalities = listOf("audio"),
                outputModalities = listOf("transcription"),
            ),
            endpoints = listOf("/api/v1/audio/transcriptions"),
            audioGeneration = AudioGenerationCapabilities(
                inputModalities = listOf(ModalityDescriptor(type = "audio")),
                outputModalities = listOf(
                    ModalityDescriptor(
                        type = "transcription",
                        supportedParameters = mapOf(
                            "response_format" to ParameterDescriptor(
                                type = "enum",
                                values = listOf(JsonPrimitive("json"), JsonPrimitive("verbose_json")),
                            ),
                            "language" to ParameterDescriptor(
                                type = "enum",
                                values = listOf(JsonPrimitive("en"), JsonPrimitive("es")),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val AUDIO = OpenRouterModel(
            "openai/gpt-audio",
            "OpenAI: GPT Audio",
            architecture = ModelArchitecture(listOf("text", "audio")),
        )
        val CLAUDE = OpenRouterModel("anthropic/claude-sonnet-4.5", "Anthropic: Claude Sonnet 4.5")
        val ANTHROPIC_PROVIDER = ModelProvider("Anthropic", "anthropic")
        val MANDATORY = ModelReasoning(mandatory = true)
        val EFFORTS = ModelReasoning(supportedEfforts = listOf("high", "medium", "low"), defaultEffort = "medium")
        val USER_HI = ChatMessage(ChatRole.USER, "Hi")
        const val WebSearchToolUrl = "https://openrouter.ai/api/v1/tools/openrouter:web_search"
        const val RuntimeWebSearchModes = """{"data":{"engines":[{"id":"exa","default_mode":"auto","pricing":[{"mode":"auto"},{"mode":null},{"mode":"ultra-deep"},{"mode":"ultra-deep"}]}]}}"""
        const val EmptyCatalog = """{"data": []}"""
        const val ImageOutputFormatParameterJson =
            """"output_format":{"type":"enum","values":["png","jpeg","webp","gif"]}"""
        val ImageOutputFormatDescriptor = ParameterDescriptor(
            type = "enum",
            values = listOf(
                JsonPrimitive("png"),
                JsonPrimitive("jpeg"),
                JsonPrimitive("webp"),
                JsonPrimitive("gif"),
            ),
        )
        const val EndpointsWithNativeSearch =
            """{"data": {"endpoints": [{"native_tools": {"openrouter:web_search": {"type": "web_search"}}}]}}"""
        const val EndpointsWithNativeFetch =
            """{"data": {"endpoints": [{"native_tools": {"openrouter:web_fetch": {"type": "web_fetch"}}}]}}"""
        const val EndpointsWithoutNativeSearch =
            """{"data": {"endpoints": [{"native_tools": {"openrouter:apply_patch": {"type": "apply_patch"}}}]}}"""
        const val EndpointsWithProviders = """{"data": {"endpoints": [
            {"provider_name": "Google", "tag": "google-vertex/global"},
            {"provider_name": "Anthropic", "tag": "anthropic"}
        ]}}"""

        fun dualCapabilityModel(): OpenRouterModel = IMAGE_GENERATION.copy(
            id = "test/dual",
            architecture = IMAGE_GENERATION.architecture.copy(
                outputModalities = listOf("image", "video"),
            ),
            endpoints = listOf("/api/v1/images", "/api/v1/videos"),
            videoGeneration = VIDEO_GENERATION.videoGeneration,
        )

        fun dualAudioModel(): OpenRouterModel {
            val speech = requireNotNull(SPEECH_GENERATION.audioGeneration)
            val transcription = requireNotNull(TRANSCRIPTION.audioGeneration)
            return SPEECH_GENERATION.copy(
                id = "test/dual-audio",
                architecture = ModelArchitecture(
                    inputModalities = listOf("text", "audio"),
                    outputModalities = listOf("speech", "transcription"),
                ),
                endpoints = listOf("/api/v1/audio/speech", "/api/v1/audio/transcriptions"),
                audioGeneration = AudioGenerationCapabilities(
                    inputModalities = speech.inputModalities + transcription.inputModalities,
                    outputModalities = speech.outputModalities + transcription.outputModalities,
                ),
            )
        }

        fun imageGenerationWithCount(): OpenRouterModel {
            val capabilities = requireNotNull(IMAGE_GENERATION.imageGeneration)
            val parameters = IMAGE_GENERATION.imageParameters +
                ("n" to ParameterDescriptor(type = "integer", min = 1.0, max = 10.0))
            return IMAGE_GENERATION.copy(
                imageGeneration = capabilities.copy(
                    outputModalities = listOf(
                        ModalityDescriptor(type = "image", supportedParameters = parameters),
                    ),
                ),
            )
        }

        fun catalogOf(vararg models: OpenRouterModel): String = models.joinToString(
            prefix = """{"data": [""",
            postfix = "]}",
        ) { model ->
            val parameters = model.supportedParameters.joinToString { "\"$it\"" }
            val reasoning = model.reasoning?.let { """, "reasoning": {"mandatory": ${it.mandatory}}""" }.orEmpty()
            """{"id": "${model.id}", "name": "${model.name}", "supported_parameters": [$parameters]$reasoning}"""
        }
    }
}

