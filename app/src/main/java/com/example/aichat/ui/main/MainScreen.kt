package com.example.aichat.ui.main

import android.app.Activity
import android.content.ClipData
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aichat.R
import com.example.aichat.data.audio.AudioGenerationService
import com.example.aichat.data.audio.AudioTranscriptionService
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatHistoryRepository
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import com.example.aichat.data.chat.ChatService
import com.example.aichat.data.chat.MaxAudioMegabytes
import com.example.aichat.data.chat.MaxFileMegabytes
import com.example.aichat.data.chat.MaxVideoMegabytes
import com.example.aichat.data.chat.MediaRead
import com.example.aichat.data.image.ImageGenerationService
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.video.VideoGenerationService
import com.example.aichat.ui.audio.audioGenerationErrorText
import com.example.aichat.ui.components.AdaptiveContent
import com.example.aichat.ui.image.imageGenerationErrorText
import com.example.aichat.ui.reply.AssistantReply
import com.example.aichat.ui.reply.prewarmReply
import com.example.aichat.ui.theme.AIChatTheme
import com.example.aichat.ui.video.VideoGenerationProgress
import com.example.aichat.ui.video.VideoGenerationRunnerState
import com.example.aichat.ui.video.videoGenerationErrorText
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.File

// Touch target for the header buttons. Matches the 48dp minimum touch target.
private val HeaderButtonSize = 48.dp

// Gap between the menu button and the model button, between the model button and the new chat button, and between
// the trailing header buttons.
private val HeaderTitleGap = 12.dp
private val HeaderModelGap = 12.dp
private val HeaderActionGap = 12.dp

// Lowest point the header may take, so its buttons keep a readable touch target.
private val HeaderMinHeight = 56.dp

// Opacity of the header and input bar backgrounds at their outer edge.
private const val BarBackgroundAlpha = 1f

// Number of color stops that approximate the bar fade curve.
private const val BarFadeSteps = 20

// Fade curve for the header and input bar, from transparent at the content edge to opaque at the outer edge.
private val BarFadeEasing = CubicBezierEasing(0.4f, 0f, 0.4f, 1f)

// Space between the header and the input bar's gesture-bar inset.
private val InputBarBottomSpacing = 12.dp

// Inset of the input bar from the screen edge. Together with the header's inset, this lines the input bar up
// with the reference layout.
private val InputBarSideInset = 25.dp

// Widest the input bar may grow, including its side inset. The bar stays at this width on expanded windows while the
// rest of the screen fills the window. It equals the old 640dp content cap less the main content's 18dp side padding.
private val InputBarMaxWidth = 604.dp

// Space between messages, and the widest a message bubble may grow before it wraps.
private val MessageSpacing = 12.dp
private val MaxBubbleWidth = 480.dp
private val ConversationBottomSpacing = 16.dp

// Space between the pictures of a user message and the text bubble below them.
private val MessageImagesGap = 8.dp

@Composable
fun MainScreen(
    modelsRepository: ModelsRepository,
    settingsRepository: SettingsRepository,
    chatService: ChatService,
    chatHistoryRepository: ChatHistoryRepository,
    chatAttachments: ChatAttachments,
    readMedia: (Uri) -> MediaRead,
    onOpenSettings: () -> Unit,
    transcriptionService: AudioTranscriptionService? = null,
    recordingDirectory: File? = null,
    microphonePermissionGranted: () -> Boolean = { true },
    videoService: VideoGenerationService? = null,
    imageService: ImageGenerationService? = null,
    audioService: AudioGenerationService? = null,
    viewModel: MainViewModel = viewModel {
        MainViewModel(
            settingsRepository,
            chatService,
            chatHistoryRepository,
            modelsRepository,
            readMedia,
            chatAttachments,
            videoService = videoService,
            imageService = imageService,
            audioService = audioService,
            savedStateHandle = createSavedStateHandle(),
            transcriptionService = transcriptionService,
            recordingDirectory = recordingDirectory,
            microphonePermissionGranted = microphonePermissionGranted,
        )
    },
    audioPlaybackViewModel: AudioPlaybackViewModel? = null,
) {
    val context = LocalContext.current
    val audioPlayback = audioPlaybackViewModel ?: viewModel {
        AudioPlaybackViewModel(context.applicationContext, createSavedStateHandle())
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        val activity = context as? Activity
        if (activity == null || !activity.isChangingConfigurations) viewModel.onHostStop()
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalChatAttachments provides chatAttachments) {
        MainContent(
            uiState = uiState,
            onInputChange = viewModel::onInputChange,
            onMediaSelected = viewModel::onMediaSelected,
            onMediaRemove = viewModel::onMediaRemoved,
            onSend = viewModel::onSend,
            onStop = viewModel::onStopReply,
            onStartRecording = viewModel::onStartRecording,
            onStopRecording = viewModel::onStopRecording,
            onMicrophonePermissionDenied = viewModel::onMicrophonePermissionDenied,
            onRetryReply = viewModel::onRetryReply,
            onDeleteReply = viewModel::onDeleteReply,
            onEditMessage = viewModel::onEditMessage,
            onDeleteMessage = viewModel::onDeleteMessage,
            onAddModelOpenChange = viewModel::onAddModelOpenChange,
            onModelMenuOpenChange = viewModel::onModelMenuOpenChange,
            onModelRemove = viewModel::onModelRemove,
            onChatsOpenChange = viewModel::onChatsOpenChange,
            onChatSettingsOpenChange = viewModel::onChatSettingsOpenChange,
            onModelSettingsOpenChange = viewModel::onModelSettingsOpenChange,
            onNewChat = viewModel::onNewChat,
            onOpenSettings = onOpenSettings,
            audioPlayback = audioPlayback,
        )
    }
    if (uiState.addModelOpen) {
        AddModelSheet(
            modelsRepository = modelsRepository,
            settingsRepository = settingsRepository,
            headline = stringResource(R.string.add_model),
            selectedModelId = uiState.selectedModel?.id,
            onModelSelect = viewModel::onModelSelect,
            onDismissRequest = { viewModel.onAddModelOpenChange(false) },
        )
    }
    if (uiState.chatSettingsOpen) {
        ServerToolsSheet(
            webSearchEnabled = uiState.webSearchEnabled,
            onWebSearchChange = viewModel::onWebSearchChange,
            onWebSearchSettingsClick = { viewModel.onWebSearchSettingsOpenChange(true) },
            webFetchEnabled = uiState.webFetchEnabled,
            onWebFetchChange = viewModel::onWebFetchChange,
            onWebFetchSettingsClick = { viewModel.onWebFetchSettingsOpenChange(true) },
            datetimeEnabled = uiState.datetimeEnabled,
            onDateTimeChange = viewModel::onDateTimeChange,
            onDateTimeSettingsClick = { viewModel.onDateTimeSettingsOpenChange(true) },
            shellEnabled = uiState.shellEnabled,
            onShellChange = viewModel::onShellChange,
            chatMemory = uiState.chatMemory,
            onChatMemoryChange = viewModel::onChatMemoryChange,
            onDismissRequest = { viewModel.onChatSettingsOpenChange(false) },
        )
    }
    if (uiState.modelSettingsOpen) {
        ModelSettingsSheet(
            zeroDataRetentionEnabled = uiState.zeroDataRetentionEnabled,
            onZeroDataRetentionChange = viewModel::onZeroDataRetentionChange,
            modelProviders = uiState.modelProviders,
            activeProvider = uiState.activeModelProvider,
            onProviderChange = viewModel::onProviderChange,
            streamingEnabled = uiState.streamingEnabled,
            onStreamingChange = viewModel::onStreamingChange,
            reasoningEnabled = uiState.reasoningEnabled,
            reasoningMandatory = uiState.reasoningMandatory,
            onReasoningChange = viewModel::onReasoningChange,
            reasoningEffort = uiState.activeReasoningEffort,
            reasoningEffortOptions = uiState.reasoningEffortOptions,
            onReasoningEffortChange = viewModel::onReasoningEffortChange,
            fileParserEngine = uiState.activeFileParserEngine,
            fileParserEngineOptions = uiState.fileParserEngineOptions,
            onFileParserEngineChange = viewModel::onFileParserEngineChange,
            sampling = uiState.sampling,
            samplingParameters = uiState.samplingParameters,
            onSamplingChange = viewModel::onSamplingChange,
            onDismissRequest = { viewModel.onModelSettingsOpenChange(false) },
            videoParameters = uiState.selectedModel
                ?.takeIf { it.supportsTextToVideoGeneration }
                ?.videoParameters
                .orEmpty(),
            videoParameterValues = uiState.videoParameterValues,
            onVideoParameterChange = viewModel::onVideoParameterChange,
            videoParametersEnabled = !uiState.replying,
            imageParameters = uiState.selectedModel
                ?.takeIf { it.supportsTextToImageGeneration && !it.supportsVideoGeneration }
                ?.imageParameters
                .orEmpty(),
            imageParameterValues = uiState.imageParameterValues,
            onImageParameterChange = viewModel::onImageParameterChange,
            imageParametersEnabled = !uiState.replying,
            audioModel = uiState.selectedModel?.takeIf {
                it.supportsTextToSpeechGeneration || it.supportsAudioTranscription
            },
            audioParameterValues = uiState.audioParameterValues,
            onAudioParameterChange = viewModel::onAudioParameterChange,
            audioParametersEnabled = !uiState.replying,
        )
    }
    if (uiState.webSearchSettingsOpen) {
        WebSearchSettingsDialog(
            engine = uiState.webSearchEngine,
            mode = uiState.activeWebSearchMode,
            modeOptions = uiState.webSearchModeOptions,
            contextSize = uiState.webSearchContextSize,
            maxSearches = uiState.webSearchMaxSearches,
            maxResults = uiState.webSearchMaxResults,
            totalResultsLimit = uiState.webSearchTotalResultsLimit,
            nativeSearchAvailable = uiState.nativeWebSearchAvailable,
            onEngineSelect = viewModel::onWebSearchEngineChange,
            onModeSelect = viewModel::onWebSearchModeChange,
            onContextSizeChange = viewModel::onWebSearchContextSizeChange,
            onMaxSearchesChange = viewModel::onWebSearchMaxSearchesChange,
            onMaxResultsChange = viewModel::onWebSearchMaxResultsChange,
            onTotalResultsLimitChange = viewModel::onWebSearchTotalResultsLimitChange,
            onDismissRequest = { viewModel.onWebSearchSettingsOpenChange(false) },
        )
    }
    if (uiState.webFetchSettingsOpen) {
        WebFetchSettingsDialog(
            engine = uiState.webFetchEngine,
            nativeFetchAvailable = uiState.nativeWebFetchAvailable,
            maxUses = uiState.webFetchMaxUses,
            maxContentTokens = uiState.webFetchMaxContentTokens,
            onEngineSelect = viewModel::onWebFetchEngineChange,
            onMaxUsesChange = viewModel::onWebFetchMaxUsesChange,
            onMaxContentTokensChange = viewModel::onWebFetchMaxContentTokensChange,
            onDismissRequest = { viewModel.onWebFetchSettingsOpenChange(false) },
        )
    }
    if (uiState.dateTimeSettingsOpen) {
        DateTimeZoneDialog(
            selectedZone = uiState.dateTimeZone,
            onZoneSelect = viewModel::onDateTimeZoneSelect,
            onDismissRequest = { viewModel.onDateTimeSettingsOpenChange(false) },
        )
    }
    if (uiState.chatsOpen) {
        ChatHistorySheet(
            chats = uiState.chats,
            currentChatId = uiState.currentChatId,
            actionsEnabled = !uiState.replying && uiState.voiceInput.status == VoiceInputStatus.Idle,
            onNewChat = viewModel::onNewChat,
            onChatSelect = viewModel::onChatSelect,
            onChatPinChange = viewModel::onChatPinChange,
            onChatRename = viewModel::onChatRename,
            onChatDelete = viewModel::onChatDelete,
            onDismissRequest = { viewModel.onChatsOpenChange(false) },
        )
    }
}

/**
 * Stateless main screen. The conversation fills the screen, and the header and input bar are drawn over it, so
 * messages scroll behind them. Until the first message is sent, the intro shows in the same space instead. The
 * list and the intro are padded by the measured heights of the header and input bar, so their content starts and
 * stops clear of those bars.
 */
@Composable
fun MainContent(
    uiState: MainUiState,
    onInputChange: (String) -> Unit,
    onMediaSelected: (List<Uri>) -> Unit = {},
    onMediaRemove: (Uri) -> Unit = {},
    onSend: () -> Unit,
    onStop: () -> Unit = {},
    onStartRecording: () -> Unit = {},
    onStopRecording: () -> Unit = {},
    onMicrophonePermissionDenied: () -> Unit = {},
    onAddModelOpenChange: (Boolean) -> Unit,
    onModelMenuOpenChange: (Boolean) -> Unit,
    onModelRemove: () -> Unit,
    onChatsOpenChange: (Boolean) -> Unit,
    onNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onChatSettingsOpenChange: (Boolean) -> Unit = {},
    onModelSettingsOpenChange: (Boolean) -> Unit = {},
    onRetryReply: () -> Unit = {},
    onDeleteReply: () -> Unit = {},
    onEditMessage: (Int) -> Unit = {},
    onDeleteMessage: (Int) -> Unit = {},
    audioPlayback: AudioPlaybackViewModel? = null,
) {
    val context = LocalContext.current
    val playback = audioPlayback ?: viewModel {
        AudioPlaybackViewModel(context.applicationContext, SavedStateHandle())
    }
    val attachments = LocalChatAttachments.current
    LaunchedEffect(playback, uiState.currentChatId, uiState.messages, attachments) {
        playback.sync(uiState.currentChatId, uiState.messages, attachments)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        playback.saveSnapshot()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        val activity = context as? Activity
        if (activity == null || !activity.isChangingConfigurations) {
            playback.onHostStop()
        } else {
            playback.saveSnapshot()
        }
    }
    val density = LocalDensity.current
    var headerHeight by remember { mutableStateOf(0.dp) }
    var inputBarHeight by remember { mutableStateOf(0.dp) }
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        AdaptiveContent(
            modifier = Modifier.safeDrawingPadding(),
            horizontalPadding = 18.dp,
        ) {
            // Starting a new chat, sending the first message, or picking a chat from history crossfades the content. The
            // chat id is part of the key so that switching between two chats fades too. It stays the same while a reply
            // streams in, so the list does not animate during a reply.
            AnimatedContent(
                targetState = uiState,
                modifier = Modifier.fillMaxSize(),
                contentKey = { it.showsIntro() to it.currentChatId },
                transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
                label = "main content",
            ) { content ->
                if (content.showsIntro()) {
                    MainIntro(
                        subtitleSeed = content.subtitleSeed,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = headerHeight, bottom = inputBarHeight),
                    )
                } else {
                    // A new chat gets a new list, so it opens at its newest message with following turned on.
                    key(content.currentChatId) {
                        Conversation(
                            messages = content.messages,
                            audioPlayback = playback.controller,
                            replyError = content.replyError,
                            replying = content.replying,
                            voiceInputIdle = content.voiceInput.status == VoiceInputStatus.Idle,
                            videoGeneration = content.videoGeneration?.takeIf {
                                it.owner?.chatId == content.currentChatId
                            },
                            onStop = onStop,
                            onRetryReply = onRetryReply,
                            onDeleteReply = onDeleteReply,
                            onEditMessage = onEditMessage,
                            onDeleteMessage = onDeleteMessage,
                            topInset = headerHeight + MessageSpacing,
                            bottomInset = inputBarHeight + ConversationBottomSpacing,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .barBackground(MaterialTheme.colorScheme.background, fadeAtBottom = true)
                    .onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
            ) {
                MainHeader(
                    selectedModel = uiState.selectedModel,
                    modelMenuOpen = uiState.modelMenuOpen,
                    newChatEnabled = !uiState.replying && uiState.voiceInput.status == VoiceInputStatus.Idle,
                    onMenuClick = { onChatsOpenChange(true) },
                    onModelMenuOpenChange = onModelMenuOpenChange,
                    onModelRemove = onModelRemove,
                    onAddModelClick = { onAddModelOpenChange(true) },
                    onNewChatClick = onNewChat,
                    onOpenSettings = onOpenSettings,
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .barBackground(MaterialTheme.colorScheme.background, fadeAtBottom = false)
                    .onSizeChanged { inputBarHeight = with(density) { it.height.toDp() } },
                contentAlignment = Alignment.BottomCenter,
            ) {
                InputBar(
                    text = uiState.inputText,
                    onTextChange = onInputChange,
                    onSend = onSend,
                    sendEnabled = !uiState.replying && uiState.voiceInput.status == VoiceInputStatus.Idle,
                    sendAvailable = uiState.selectedModel?.supportsAudioTranscription == true &&
                        uiState.pickedMedia.isNotEmpty(),
                    streaming = uiState.replying,
                    onStop = onStop,
                    onStartRecording = onStartRecording,
                    onStopRecording = onStopRecording,
                    onMicrophonePermissionDenied = onMicrophonePermissionDenied,
                    voiceInputState = uiState.voiceInput,
                    onChatSettingsClick = { onChatSettingsOpenChange(true) },
                    modelSelected = uiState.selectedModel != null,
                    onModelSettingsClick = { onModelSettingsOpenChange(true) },
                    media = uiState.pickedMedia,
                    onMediaSelected = onMediaSelected,
                    onMediaRemove = onMediaRemove,
                    modifier = Modifier
                        .widthIn(max = InputBarMaxWidth)
                        .padding(start = InputBarSideInset, end = InputBarSideInset, bottom = InputBarBottomSpacing),
                )
            }
        }
    }
}

/**
 * The conversation, oldest message at the top and newest at the bottom. While a reply streams in, the list follows
 * the newest text as long as the user is within [FollowBottomThreshold] of the bottom, so a user who scrolled up
 * keeps their place. Sending a message animates the list to the newest message, even from further up. A send
 * problem shows below the last message. [topInset] and [bottomInset] keep the messages clear of the header and the
 * input bar.
 */
@Composable
private fun Conversation(
    messages: List<ChatMessage>,
    audioPlayback: AudioPlaybackController,
    replyError: ReplyError?,
    replying: Boolean,
    voiceInputIdle: Boolean,
    videoGeneration: VideoGenerationRunnerState?,
    onStop: () -> Unit,
    onRetryReply: () -> Unit,
    onDeleteReply: () -> Unit,
    onEditMessage: (Int) -> Unit,
    onDeleteMessage: (Int) -> Unit,
    topInset: Dp,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var openUserMessage by remember { mutableStateOf<OpenUserMessage?>(null) }
    var followNewest by remember { mutableStateOf(true) }
    val followThreshold = with(LocalDensity.current) { FollowBottomThreshold.roundToPx() }
    val followConnection = remember(listState, followThreshold) {
        object : NestedScrollConnection {
            // Only the user's own scrolling decides whether the list follows, so the programmatic scroll to the end
            // does not turn following off. Scrolling toward older messages stops following at once, even inside the
            // threshold. Scrolling toward the bottom follows again once the list is near it.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) followNewest = false
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && consumed.y + available.y < 0f) {
                    followNewest = listState.isNearBottom(followThreshold)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (available.y > 0f) followNewest = false
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (consumed.y + available.y < 0f) followNewest = listState.isNearBottom(followThreshold)
                return Velocity.Zero
            }
        }
    }
    val showVideoProgress = videoGeneration != null &&
        (videoGeneration.isActive || videoGeneration.resumable || videoGeneration.hasOwnedOutput ||
            videoGeneration.error != null)
    val visibleReplyError = replyError?.takeUnless {
        it is ReplyError.VideoGeneration && showVideoProgress && videoGeneration.error != null
    }
    val lastIndex = messages.size + (if (visibleReplyError != null) 1 else 0) +
        (if (showVideoProgress) 1 else 0) - 1
    // The number of messages the list has seen. A send appends the user's message, which is how a send is recognized.
    var seenCount by remember { mutableIntStateOf(messages.size) }
    var lastItemHeight by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    // The animated scroll that follows a send. It runs in its own job, because the effect below restarts with every
    // streamed fragment and would otherwise cut the animation short.
    var sendScroll by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(messages, visibleReplyError, videoGeneration, bottomInset, lastItemHeight) {
        val sent = messages.size > seenCount && messages[seenCount].role == ChatRole.USER
        seenCount = messages.size
        if (lastIndex < 0) return@LaunchedEffect
        if (sent) {
            // A send scrolls to the newest message even when the user had scrolled away from the bottom.
            followNewest = true
            sendScroll = scope.launch { listState.animateScrollToEnd(lastIndex) }
        } else if (sendScroll?.isActive != true) {
            // The bottom padding is measured after the first frame, so the end moves when it changes. Re-scrolling
            // on that change keeps the newest message clear of the input bar.
            listState.scrollToEnd(lastIndex, shouldFollow = { followNewest })
        }
    }
    // The reply being streamed is the last message and its text changes with every fragment, so it
    // is left out. Keying the pre-warm on the other messages keeps it from restarting, and
    // re-splitting replies, on every fragment.
    val settled = if (replying && messages.lastOrNull()?.role == ChatRole.ASSISTANT) {
        messages.dropLast(1)
    } else {
        messages
    }
    val context = LocalContext.current.applicationContext
    val replyColor = replyTextColor()
    LaunchedEffect(settled, replyColor) {
        // Parses and decodes the replies just outside the screen in the background, so they are
        // ready when they scroll in. collectLatest cancels the work for an earlier position once
        // the list has moved.
        snapshotFlow { listState.visibleRange() }
            .distinctUntilChanged()
            .collectLatest { visible ->
                for (index in prewarmIndices(visible, settled.size)) {
                    val message = settled[index]
                    if (message.role != ChatRole.USER) {
                        prewarmReply(message.content, context, replyColor.toArgb())
                    }
                }
            }
    }
    // Wrapping the list lets the user select and copy text across the messages on screen.
    SelectionContainer {
        LazyColumn(
            modifier = modifier.fillMaxWidth().nestedScroll(followConnection),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(MessageSpacing),
            contentPadding = PaddingValues(top = topInset, bottom = bottomInset),
        ) {
            // Keyed by position from the oldest message, which a new message never changes, so each reply keeps its
            // bubble and its charts do not animate again.
            items(
                count = messages.size,
                key = { position -> position },
            ) { position ->
                val message = messages[position]
                MessageBubble(
                    message = message,
                    audioPlayback = audioPlayback,
                    actionsVisible = !replying && voiceInputIdle &&
                        position == messages.lastIndex &&
                        message.role == ChatRole.ASSISTANT &&
                        (message.content.isNotEmpty() || message.generatedVideos.isNotEmpty() ||
                            message.generatedAudios.isNotEmpty()),
                    userMenuOpen = openUserMessage?.index == position && openUserMessage?.message === message,
                    onUserMenuOpenChange = { open ->
                        openUserMessage = if (open) OpenUserMessage(position, message) else null
                    },
                    userMutationsEnabled = !replying && voiceInputIdle,
                    onRetryReply = onRetryReply,
                    onDeleteReply = onDeleteReply,
                    onEditMessage = { onEditMessage(position) },
                    onDeleteMessage = { onDeleteMessage(position) },
                    modifier = if (position == lastIndex) {
                        Modifier.onSizeChanged { lastItemHeight = it.height }
                    } else {
                        Modifier
                    },
                )
            }
            if (showVideoProgress) {
                item(key = "video-generation") {
                    VideoGenerationProgress(
                        state = videoGeneration,
                        onStop = onStop,
                        onRetry = { if (voiceInputIdle) onRetryReply() },
                        modifier = Modifier.onSizeChanged { lastItemHeight = it.height },
                    )
                }
            }
            if (visibleReplyError != null) {
                item(key = "reply-error") {
                    Text(
                        text = visibleReplyError.message(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.onSizeChanged { lastItemHeight = it.height },
                    )
                }
            }
        }
    }
}

/**
 * Scrolls until the end of the last item is in view. The last item can be taller than the viewport, so this keeps
 * scrolling past its top edge until the list cannot move further. It stops as soon as [shouldFollow] turns false,
 * so a user who scrolls away is not pulled back.
 */
private suspend fun LazyListState.scrollToEnd(lastIndex: Int, shouldFollow: () -> Boolean) {
    if (!shouldFollow()) return
    scrollToItem(lastIndex)
    while (shouldFollow() && canScrollForward) scrollBy(ScrollToEndStep)
}

/**
 * Animates to the end of the list. The animation reaches the top of the last item, and then moves on by the part
 * of that item that is still below the viewport, so the end of a tall last item is in view too.
 */
private suspend fun LazyListState.animateScrollToEnd(lastIndex: Int) {
    animateScrollToItem(lastIndex)
    val info = layoutInfo
    val last = info.visibleItemsInfo.lastOrNull { it.index == lastIndex } ?: return
    val hiddenPx = last.offset + last.size - (info.viewportEndOffset - info.afterContentPadding)
    if (hiddenPx > 0) animateScrollBy(hiddenPx.toFloat())
}

/** True when the last item ends within [thresholdPx] of the bottom of the list, not counting the bottom padding. */
private fun LazyListState.isNearBottom(thresholdPx: Int): Boolean {
    val info = layoutInfo
    val last = info.visibleItemsInfo.lastOrNull() ?: return true
    if (last.index != info.totalItemsCount - 1) return false
    val gapToBottom = info.viewportEndOffset - info.afterContentPadding - (last.offset + last.size)
    return gapToBottom <= thresholdPx
}

/** The indices of the items on screen, or [IntRange.EMPTY] when none is. */
private fun LazyListState.visibleRange(): IntRange {
    val visible = layoutInfo.visibleItemsInfo
    return if (visible.isEmpty()) IntRange.EMPTY else visible.first().index..visible.last().index
}

/**
 * The indices of the messages up to [PrewarmDistance] away from the on-screen [visible] range,
 * nearest first, that are below [settledCount]. Messages on screen are composed anyway, so they are
 * not listed.
 */
internal fun prewarmIndices(visible: IntRange, settledCount: Int): List<Int> {
    if (visible.isEmpty()) return emptyList()
    return (1..PrewarmDistance)
        .flatMap { step -> listOf(visible.first - step, visible.last + step) }
        .filter { it in 0 until settledCount }
}

// How many messages on each side of the screen are prepared in the background.
private const val PrewarmDistance = 3

// Larger than any screen, so one step reaches the end; the list stops at its end.
private const val ScrollToEndStep = 10_000f

// How far from the bottom the user can be and still have the list follow a streaming reply.
private val FollowBottomThreshold = 48.dp

private class OpenUserMessage(val index: Int, val message: ChatMessage)

/**
 * A user message on the right: its pictures stacked above a rounded bubble with its text. The assistant's reply is on
 * the left and is drawn as [AssistantReply].
 */
@Composable
private fun MessageBubble(
    message: ChatMessage,
    audioPlayback: AudioPlaybackController,
    actionsVisible: Boolean = false,
    userMenuOpen: Boolean = false,
    onUserMenuOpenChange: (Boolean) -> Unit = {},
    userMutationsEnabled: Boolean = true,
    onRetryReply: () -> Unit = {},
    onDeleteReply: () -> Unit = {},
    onEditMessage: () -> Unit = {},
    onDeleteMessage: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (message.role == ChatRole.USER) {
        UserMessageBubble(
            message = message,
            audioPlayback = audioPlayback,
            menuOpen = userMenuOpen,
            onMenuOpenChange = onUserMenuOpenChange,
            mutationsEnabled = userMutationsEnabled,
            onEdit = onEditMessage,
            onDelete = onDeleteMessage,
            onResend = onRetryReply,
            modifier = modifier,
        )
    } else {
        Column(modifier = modifier.fillMaxWidth()) {
            message.modelName?.let { modelName ->
                Text(
                    text = modelName,
                    modifier = Modifier.padding(bottom = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AssistantReply(
                text = message.content,
                style = MaterialTheme.typography.bodyLarge,
                color = replyTextColor(),
                modifier = Modifier.fillMaxWidth(),
            )
            message.generatedVideos.forEach { reference ->
                GeneratedVideo(
                    reference = reference,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            message.generatedAudios.forEach { reference ->
                SentAudio(
                    reference = reference,
                    name = stringResource(R.string.generated_audio),
                    controller = audioPlayback,
                )
            }
            if (actionsVisible) {
                AssistantReplyActions(
                    text = message.content,
                    onRetryReply = onRetryReply,
                    onDeleteReply = onDeleteReply,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UserMessageBubble(
    message: ChatMessage,
    audioPlayback: AudioPlaybackController,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    mutationsEnabled: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onResend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        UserMessageMenu(
            expanded = menuOpen,
            actionsEnabled = mutationsEnabled,
            onExpandedChange = onMenuOpenChange,
            onCopy = {
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, message.content)))
                }
            },
            onEdit = onEdit,
            onDelete = onDelete,
            onResend = onResend,
        ) {
            DisableSelection {
                Column(
                    modifier = Modifier
                        .widthIn(max = MaxBubbleWidth)
                        .clip(MaterialTheme.shapes.large)
                        .combinedClickable(
                            onClick = {},
                            onLongClick = { onMenuOpenChange(true) },
                        ),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(MessageImagesGap),
                ) {
                    if (message.images.isNotEmpty()) SentImages(message.images, message.imageSizes)
                    message.videos.forEachIndexed { index, reference ->
                        SentVideo(reference, message.videoPreviews.getOrNull(index), message.videoSizes.getOrNull(index))
                    }
                    message.audios.forEachIndexed { index, reference ->
                        SentAudio(
                            reference = reference,
                            name = message.audioNames.getOrNull(index),
                            controller = audioPlayback,
                        )
                    }
                    message.files.forEachIndexed { index, _ ->
                        FileCard(name = message.fileNames.getOrNull(index), isAudio = false)
                    }
                    if (message.content.isNotEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = message.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UserMessageMenu(
    expanded: Boolean,
    actionsEnabled: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onResend: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier) {
        content()
        DropdownMenuPopup(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            DisableSelection {
                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(0, 1),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 4.dp),
                ) {
                    UserMessageMenuItem(
                        icon = R.drawable.ic_content_copy,
                        label = R.string.copy_message,
                        index = 0,
                        onClick = {
                            onExpandedChange(false)
                            onCopy()
                        },
                    )
                    UserMessageMenuItem(
                        icon = R.drawable.ic_edit,
                        label = R.string.edit_message,
                        index = 1,
                        enabled = actionsEnabled,
                        onClick = {
                            onExpandedChange(false)
                            onEdit()
                        },
                    )
                    UserMessageMenuItem(
                        icon = R.drawable.ic_delete,
                        label = R.string.delete_message,
                        index = 2,
                        enabled = actionsEnabled,
                        onClick = {
                            onExpandedChange(false)
                            onDelete()
                        },
                    )
                    UserMessageMenuItem(
                        icon = R.drawable.ic_cached,
                        label = R.string.resend_message,
                        index = 3,
                        enabled = actionsEnabled,
                        onClick = {
                            onExpandedChange(false)
                            onResend()
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UserMessageMenuItem(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    index: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = { Icon(painter = painterResource(icon), contentDescription = null) },
        shape = MenuDefaults.itemShape(index, UserMessageActionCount).shape,
    )
}

private const val UserMessageActionCount = 4

/**
 * The color of the text in an assistant reply. The formula cache is keyed by this color, so the
 * background pre-warm of the replies reads it as well.
 */
@Composable
private fun replyTextColor(): Color = MaterialTheme.colorScheme.onSurface

/** The words for a send problem. Failure details come from OpenRouter, so they are shown as they arrive. */
@Composable
private fun ReplyError.message(): String = when (this) {
    ReplyError.NoModelSelected -> stringResource(R.string.reply_error_no_model)
    ReplyError.MissingApiKey -> stringResource(R.string.reply_error_no_key)
    ReplyError.NoMicrophoneModelSelected -> stringResource(R.string.reply_error_no_microphone_model)
    ReplyError.MicrophonePermissionDenied -> stringResource(R.string.reply_error_microphone_permission)
    ReplyError.MicrophoneCaptureFailed -> stringResource(R.string.reply_error_microphone_capture)
    ReplyError.EmptyTranscription -> stringResource(R.string.reply_error_empty_transcription)
    ReplyError.RecordingTooLong -> stringResource(R.string.reply_error_recording_too_long)
    is ReplyError.TranscriptionFailed -> stringResource(R.string.reply_error_transcription, detail)
    ReplyError.Interrupted -> stringResource(R.string.reply_error_interrupted)
    is ReplyError.Failed -> stringResource(R.string.reply_error_failed, detail)
    ReplyError.ImagesNotSupported -> stringResource(R.string.reply_error_images_not_supported)
    ReplyError.VideosNotSupported -> stringResource(R.string.reply_error_videos_not_supported)
    ReplyError.VideoTooLarge -> stringResource(R.string.reply_error_video_too_large, MaxVideoMegabytes)
    ReplyError.AudioNotSupported -> stringResource(R.string.reply_error_audio_not_supported)
    ReplyError.AudioTooLarge -> stringResource(R.string.reply_error_audio_too_large, MaxAudioMegabytes)
    ReplyError.FilesNotSupported -> stringResource(R.string.reply_error_files_not_supported)
    ReplyError.FileTooLarge -> stringResource(R.string.reply_error_file_too_large, MaxFileMegabytes)
    ReplyError.UnreadableImage -> stringResource(R.string.reply_error_unsupported_image)
    ReplyError.VideoMediaNotSupported -> stringResource(R.string.reply_error_video_media_not_supported)
    ReplyError.VideoGenerationUnavailable -> stringResource(R.string.reply_error_video_generation_unavailable)
    ReplyError.ImageMediaNotSupported -> stringResource(R.string.reply_error_image_media_not_supported)
    ReplyError.ImageGenerationUnavailable -> stringResource(R.string.reply_error_image_generation_unavailable)
    ReplyError.SpeechMediaNotSupported -> stringResource(R.string.reply_error_speech_media_not_supported)
    ReplyError.TranscriptionMediaNotSupported -> stringResource(R.string.reply_error_transcription_media_not_supported)
    ReplyError.AudioGenerationUnavailable -> stringResource(R.string.reply_error_audio_generation_unavailable)
    ReplyError.AudioModelNotSupported -> stringResource(R.string.reply_error_audio_model_not_supported)
    ReplyError.ChatSaveFailed -> stringResource(R.string.reply_error_chat_save_failed)
    is ReplyError.VideoGeneration -> videoGenerationErrorText(error)
    is ReplyError.ImageGeneration -> imageGenerationErrorText(error)
    is ReplyError.AudioGeneration -> audioGenerationErrorText(error)
}

/** True when the intro shows instead of the conversation: no message and no send problem to report. */
private fun MainUiState.showsIntro(): Boolean = messages.isEmpty() && replyError == null

/**
 * Centered app name with a subtitle picked at random on launch. The seed selects one of the subtitles in
 * `R.array.intro_subtitles`.
 */
@Composable
private fun MainIntro(subtitleSeed: Int, modifier: Modifier = Modifier) {
    val subtitles = stringArrayResource(R.array.intro_subtitles)
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitles[subtitleSeed.mod(subtitles.size)],
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Paints a bar's background in [color]. Its opacity rises from transparent at the edge where the conversation
 * scrolls under the bar to [BarBackgroundAlpha] at its outer edge, following [BarFadeEasing]. [fadeAtBottom] picks
 * that edge: the header's bottom edge, or the input bar's top edge.
 */
private fun Modifier.barBackground(color: Color, fadeAtBottom: Boolean): Modifier = drawBehind {
    val stops = (0..BarFadeSteps).map { step ->
        val progress = step.toFloat() / BarFadeSteps // 0 at the content edge, 1 at the outer edge
        val position = if (fadeAtBottom) 1f - progress else progress
        position to color.copy(alpha = BarBackgroundAlpha * BarFadeEasing.transform(progress))
    }.sortedBy { it.first }
    drawRect(Brush.verticalGradient(*stops.toTypedArray(), startY = 0f, endY = size.height))
}

/**
 * Header row: the menu button and the model dropdown on the left, and the new chat and settings buttons on the
 * right. The menu button opens the chat history. The new chat button is off while a reply streams in.
 */
@Composable
private fun MainHeader(
    selectedModel: OpenRouterModel?,
    modelMenuOpen: Boolean,
    newChatEnabled: Boolean,
    onMenuClick: () -> Unit,
    onModelMenuOpenChange: (Boolean) -> Unit,
    onModelRemove: () -> Unit,
    onAddModelClick: () -> Unit,
    onNewChatClick: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HeaderMinHeight)
            .padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onMenuClick,
            modifier = Modifier.size(HeaderButtonSize),
            colors = headerButtonColors(),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_menu),
                contentDescription = stringResource(R.string.menu),
            )
        }
        Spacer(Modifier.width(HeaderTitleGap))
        ModelMenu(
            selectedModel = selectedModel,
            expanded = modelMenuOpen,
            onExpandedChange = onModelMenuOpenChange,
            onModelRemove = onModelRemove,
            onAddModelClick = onAddModelClick,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(HeaderModelGap))
        IconButton(
            onClick = onNewChatClick,
            enabled = newChatEnabled,
            modifier = Modifier.size(HeaderButtonSize),
            colors = headerButtonColors(),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_edit_square),
                contentDescription = stringResource(R.string.new_chat),
            )
        }
        Spacer(Modifier.width(HeaderActionGap))
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(HeaderButtonSize),
            colors = headerButtonColors(),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = stringResource(R.string.settings),
            )
        }
    }
}

/**
 * Colors for the header's icon buttons: a solid background so the conversation does not show through them, and
 * the text color for the icon.
 */
@Composable
private fun headerButtonColors(): IconButtonColors = IconButtonDefaults.iconButtonColors(
    containerColor = MaterialTheme.colorScheme.background,
    contentColor = MaterialTheme.colorScheme.onSurface,
    disabledContainerColor = MaterialTheme.colorScheme.background,
)

/**
 * Model button in the header. It shows the selected model's name, or a prompt when none is selected. Its Material 3
 * Expressive menu lists the selected model as a checked item, which deselects it when tapped. The action group opens
 * model selection or removes the selected model.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModelMenu(
    selectedModel: OpenRouterModel?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onModelRemove: () -> Unit,
    onAddModelClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        // Wraps the button so the menu anchors to the button's own width, not the width the header gives it.
        Box {
            ModelMenuButton(
                label = selectedModel?.let { modelDisplayName(it) } ?: stringResource(R.string.select_model),
                onClick = { onExpandedChange(true) },
            )
            DropdownMenuPopup(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
                val groupCount = if (selectedModel == null) 1 else 2
                val actions = listOf(
                    ModelMenuAction(
                        icon = if (selectedModel == null) R.drawable.ic_add else R.drawable.ic_close,
                        label = if (selectedModel == null) R.string.add_model else R.string.remove_model,
                        onClick = if (selectedModel == null) onAddModelClick else onModelRemove,
                    ),
                )
                if (selectedModel != null) {
                    DropdownMenuGroup(
                        shapes = MenuDefaults.groupShape(0, groupCount),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 4.dp),
                    ) {
                        CheckableDropdownMenuItem(
                            text = { Text(modelDisplayName(selectedModel)) },
                            checked = true,
                            onCheckedChange = { onModelRemove() },
                            shapes = MenuDefaults.itemShape(0, 1),
                        )
                    }
                    Spacer(Modifier.height(MenuDefaults.GroupSpacing))
                }
                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(groupCount - 1, groupCount),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 4.dp),
                ) {
                    actions.forEachIndexed { index, action ->
                        DropdownMenuItem(
                            text = { Text(stringResource(action.label)) },
                            onClick = {
                                onExpandedChange(false)
                                action.onClick()
                            },
                            leadingIcon = {
                                Icon(painter = painterResource(action.icon), contentDescription = null)
                            },
                            shape = MenuDefaults.itemShape(index, actions.size).shape,
                        )
                    }
                }
            }
        }
    }
}

private class ModelMenuAction(
    @DrawableRes val icon: Int,
    @StringRes val label: Int,
    val onClick: () -> Unit,
)

@Composable
private fun ModelMenuButton(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .heightIn(min = HeaderButtonSize)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.background)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(4.dp))
        Icon(painter = painterResource(R.drawable.ic_expand_more), contentDescription = null)
    }
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun MainContentPreview() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(),
            onInputChange = {},
            onSend = {},
            onAddModelOpenChange = {},
            onModelMenuOpenChange = {},
            onModelRemove = {},
            onChatsOpenChange = {},
            onNewChat = {},
            onOpenSettings = {},
        )
    }
}
