package com.example.aichat.ui.main

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.ui.reply.SampleImageUrl
import com.example.aichat.ui.theme.AIChatTheme
import com.example.aichat.ui.video.VideoGenerationOwner
import com.example.aichat.ui.video.VideoGenerationPhase
import com.example.aichat.ui.video.VideoGenerationRunnerState
import kotlin.io.path.createTempDirectory

// The sample attachments are written to a temporary folder, and the sample messages hold their references, as the app
// does when a message is sent.
private val SampleAttachments = ChatAttachments(createTempDirectory("sample-attachments").toFile())
private val SampleImageReference = SampleAttachments.saveDataUrl(SampleImageUrl)!!
private val SampleTallImageReference = SampleAttachments.saveDataUrl(SampleTallImageUrl)!!
private val SampleVideoReference = SampleAttachments.save("video/mp4", ByteArray(4))
private val SampleGeneratedVideoReference = SampleAttachments.save("video/mp4", ByteArray(4))
private val SampleGeneratedVideoWithoutPreviewReference = SampleAttachments.save("video/mp4", ByteArray(4))
private val SampleAudioReference = SampleAttachments.save("audio/wav", ByteArray(4))
private val SampleGeneratedAudioReference = SampleAttachments.save("audio/wav", ByteArray(4))
private val SampleDocumentReference = SampleAttachments.save("application/pdf", ByteArray(4))

/** The theme of the sample screens, which reads the sample attachments as the chat screen does. */
@Composable
private fun SampleTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalChatAttachments provides SampleAttachments) {
        AIChatTheme { content() }
    }
}

@Composable
private fun UserMessageMenuSample(expanded: Boolean, actionsEnabled: Boolean = true) {
    SampleTheme {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            UserMessageMenu(
                expanded = expanded,
                actionsEnabled = actionsEnabled,
                onExpandedChange = {},
                onCopy = {},
                onEdit = {},
                onDelete = {},
                onResend = {},
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = SampleConversation.first().content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

/** Decodes the sample picture [reference] into the cache, as the app does before a message is drawn. */
private fun prewarmSample(reference: String) {
    prewarmSentImage(reference, requireNotNull(SampleAttachments.read(reference)))
}

private fun prewarmGeneratedVideoSample() {
    prewarmSentImage(
        SampleGeneratedVideoReference,
        requireNotNull(SampleAttachments.read(SampleImageReference)),
    )
}

private val SampleConversation = listOf(
    ChatMessage(ChatRole.USER, "What is a sealed interface in Kotlin?"),
    ChatMessage(
        ChatRole.ASSISTANT,
        "A sealed interface limits its implementations to the same module and " +
            "package, so a `when` over it can be checked for completeness.",
        modelName = "GPT-4o",
    ),
    ChatMessage(ChatRole.USER, "Show a short example."),
)

private val ReplyActionsConversation = listOf(
    ChatMessage(ChatRole.USER, "What is a sealed interface in Kotlin?"),
    ChatMessage(
        ChatRole.ASSISTANT,
        "A sealed interface limits its implementations to the same module and package.",
        modelName = "GPT-4o",
    ),
)

// Long enough that messages run behind the header and the input bar at both ends of the list.
private val LongConversation = List(6) { SampleConversation }.flatten()

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun UserMessageMenuClosedPortrait() {
    UserMessageMenuSample(expanded = false)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun UserMessageMenuOpenPortrait() {
    UserMessageMenuSample(expanded = true)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun UserMessageMenuStreamingPortrait() {
    UserMessageMenuSample(expanded = true, actionsEnabled = false)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun UserMessageMenuOpenLandscape() {
    UserMessageMenuSample(expanded = true)
}

private val SampleRecordingState = VoiceInputUiState(
    status = VoiceInputStatus.Recording,
    samples = List(64) { index -> (index % 8) / 7f },
    sampleCount = 64,
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenRecordingPortrait() {
    MainVoiceInputSample(MainUiState(inputText = "Draft", voiceInput = SampleRecordingState))
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenRecordingLandscape() {
    MainVoiceInputSample(MainUiState(inputText = "Draft", voiceInput = SampleRecordingState))
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenTranscribingPortrait() {
    MainVoiceInputSample(
        MainUiState(
            inputText = "Draft",
            voiceInput = VoiceInputUiState(status = VoiceInputStatus.Transcribing),
        ),
    )
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenTranscribingLandscape() {
    MainVoiceInputSample(
        MainUiState(
            inputText = "Draft",
            voiceInput = VoiceInputUiState(status = VoiceInputStatus.Transcribing),
        ),
    )
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenTranscriptionErrorPortrait() {
    MainVoiceInputSample(MainUiState(replyError = ReplyError.TranscriptionFailed("HTTP 429")))
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenTranscriptionErrorLandscape() {
    MainVoiceInputSample(MainUiState(replyError = ReplyError.TranscriptionFailed("HTTP 429")))
}

@Composable
private fun MainVoiceInputSample(uiState: MainUiState) {
    SampleTheme {
        MainContent(
            uiState = uiState,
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenIdlePortrait() {
    SampleTheme {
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenTypedPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(inputText = "Hello"),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenOneModelSelectedPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(selectedModel = AddModelSamples.models.first()),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenIdleLandscape() {
    SampleTheme {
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenTypedLandscape() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(inputText = "Hello"),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenConversationPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SampleConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenConversationLandscape() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SampleConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenReplyActionsPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = ReplyActionsConversation,
                currentChatId = "reply-actions",
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenReplyActionsLandscape() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = ReplyActionsConversation,
                currentChatId = "reply-actions",
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenReplyFailedPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SampleConversation.take(1),
                replyError = ReplyError.Failed("Rate limit exceeded"),
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenImagesNotSupportedPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What is this?",
                replyError = ReplyError.ImagesNotSupported,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenImagesNotSupportedLandscape() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What is this?",
                replyError = ReplyError.ImagesNotSupported,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenVideosNotSupportedPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What happens?",
                replyError = ReplyError.VideosNotSupported,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenVideosNotSupportedLandscape() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What happens?",
                replyError = ReplyError.VideosNotSupported,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenVideoTooLargePortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What happens?",
                replyError = ReplyError.VideoTooLarge,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenUnreadableImagePortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What is this?",
                replyError = ReplyError.UnreadableImage,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenUnreadableImageLandscape() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What is this?",
                replyError = ReplyError.UnreadableImage,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenLongConversationPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = LongConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenLongConversationLandscape() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = LongConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

private val SentImageConversation = listOf(
    ChatMessage(ChatRole.USER, "What do you see?", images = listOf(SampleImageReference)),
    ChatMessage(ChatRole.ASSISTANT, "A yellow disc on a blue background."),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenSentImagePortrait() {
    prewarmSample(SampleImageReference)
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentImageConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenSentImageLandscape() {
    prewarmSample(SampleImageReference)
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentImageConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

// A stand-in for a video: its preview is the sample picture, as the system's thumbnail of a video is a picture.

private val SentVideoConversation = listOf(
    ChatMessage(
        ChatRole.USER,
        "What happens in this clip?",
        videos = listOf(SampleVideoReference),
        videoPreviews = listOf(SampleImageReference),
    ),
    ChatMessage(ChatRole.ASSISTANT, "A yellow disc rolls across a blue background."),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenSentVideoPortrait() {
    prewarmSample(SampleImageReference)
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentVideoConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenSentVideoLandscape() {
    prewarmSample(SampleImageReference)
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentVideoConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

// 60x120 (1:2) sample, so it reaches the 300x600 dp limit exactly.
private const val SampleTallImageUrl =
    "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAADwAAAB4CAIAAAAhVwZfAAABb0lEQVR4nOXZwY3bQBQE0VJhg/FpwvHBkWwIG8tG4rMicgSWOSOKVNHvSuD/RmMkApzbj1+/qZEgCZIgCZIgCZIgCZIgCZIgCZIgCZIgCZIgCZIgCZIgCZIgCZIgCZIgCZIgCZKgj33H3T9//u3R+Prea8ttl0+9D7K+Iv3tydBTcfeKvh56Oe7z0T0xMatzPDHx8jTPTbw209MTL0z2HRLPzvdNEk9tSb7GfZ+at++6aNP3A2veuPGiTfdC3w8/G1v2XrHp9yRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBEiRBnh1gxR+LzVY7APFn/gAAAABJRU5ErkJggg=="

// Without a preview, the tile keeps its play button alone.
private val SentUnreadableVideoConversation = listOf(
    ChatMessage(ChatRole.USER, "What happens in this clip?", videos = listOf(SampleVideoReference)),
    ChatMessage(ChatRole.ASSISTANT, "I can't see the clip."),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenSentVideoPreviewUnavailablePortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentUnreadableVideoConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenSentTallImagePortrait() {
    prewarmSample(SampleTallImageReference)
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Read this page.", images = listOf(SampleTallImageReference)),
                    ChatMessage(ChatRole.ASSISTANT, "It is a tall image of a blue background."),
                ),
                selectedModel = AddModelSamples.models.first(),
            ),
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

private val SentAudioConversation = listOf(
    ChatMessage(
        ChatRole.USER,
        "Summarize this recording.",
        audios = listOf(SampleAudioReference),
        audioNames = listOf("interview-final.wav"),
    ),
    ChatMessage(ChatRole.ASSISTANT, "The speaker describes how the team planned the release."),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenSentAudioPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentAudioConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenSentAudioLandscape() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentAudioConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenAudioNotSupportedPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "Summarize this recording.",
                replyError = ReplyError.AudioNotSupported,
                selectedModel = AddModelSamples.models.first(),
            ),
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

private val SentDocumentConversation = listOf(
    ChatMessage(
        ChatRole.USER,
        "Summarize this report.",
        files = listOf(SampleDocumentReference),
        fileNames = listOf("quarterly-report.pdf"),
    ),
    ChatMessage(ChatRole.ASSISTANT, "The report covers revenue, hiring, and the plan for the next quarter."),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenSentDocumentPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentDocumentConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenSentDocumentLandscape() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentDocumentConversation,
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenFilesNotSupportedPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "Summarize this report.",
                replyError = ReplyError.FilesNotSupported,
                selectedModel = AddModelSamples.models.first(),
            ),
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

private val GeneratedSpeechConversation = listOf(
    ChatMessage(ChatRole.USER, "Say hello in a warm voice."),
    ChatMessage(
        ChatRole.ASSISTANT,
        "",
        generatedAudios = listOf(SampleGeneratedAudioReference),
        modelName = "Speech model",
    ),
)

@Composable
private fun GeneratedSpeechSample() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = GeneratedSpeechConversation,
                currentChatId = "generated-speech",
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenGeneratedSpeechPortrait() {
    GeneratedSpeechSample()
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenGeneratedSpeechLandscape() {
    GeneratedSpeechSample()
}

private val SampleTranscriptionModel = OpenRouterModel(
    id = "transcription-model",
    name = "Transcription model",
    architecture = ModelArchitecture(
        inputModalities = listOf("audio"),
        outputModalities = listOf("transcription"),
    ),
    endpoints = listOf("/api/v1/audio/transcriptions"),
)

@Composable
private fun TranscriptionPickedAudioSample() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                selectedModel = SampleTranscriptionModel,
                pickedMedia = listOf(Uri.parse("content://sample/audio.wav")),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenTranscriptionPickedAudioPortrait() {
    TranscriptionPickedAudioSample()
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenTranscriptionPickedAudioLandscape() {
    TranscriptionPickedAudioSample()
}

private val GeneratedVideoConversation = listOf(
    ChatMessage(ChatRole.USER, "Generate a short film of a fox in the snow."),
    ChatMessage(
        ChatRole.ASSISTANT,
        "",
        generatedVideos = listOf(SampleGeneratedVideoReference),
    ),
)

private val GeneratedVideoWithoutPreviewConversation = listOf(
    ChatMessage(ChatRole.USER, "Generate a short film of a fox in the snow."),
    ChatMessage(
        ChatRole.ASSISTANT,
        "",
        generatedVideos = listOf(SampleGeneratedVideoWithoutPreviewReference),
    ),
)

@Composable
private fun GeneratedVideoSample(conversation: List<ChatMessage>) {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = conversation,
                currentChatId = "generated-video",
                selectedModel = AddModelSamples.models.first(),
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenGeneratedVideoPortrait() {
    prewarmGeneratedVideoSample()
    GeneratedVideoSample(GeneratedVideoConversation)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenGeneratedVideoLandscape() {
    prewarmGeneratedVideoSample()
    GeneratedVideoSample(GeneratedVideoConversation)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenGeneratedVideoPreviewUnavailablePortrait() {
    GeneratedVideoSample(GeneratedVideoWithoutPreviewConversation)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenGeneratedVideoPreviewUnavailableLandscape() {
    GeneratedVideoSample(GeneratedVideoWithoutPreviewConversation)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun GeneratedVideoMenuOpenPortrait() {
    GeneratedVideoMenuOpenSample()
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun GeneratedVideoMenuOpenLandscape() {
    GeneratedVideoMenuOpenSample()
}

@Composable
private fun GeneratedVideoMenuOpenSample() {
    prewarmGeneratedVideoSample()
    SampleTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                GeneratedVideoContent(
                    reference = SampleGeneratedVideoReference,
                    onDownload = {},
                    onShare = {},
                    menuExpanded = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private val SampleVideoProgress = VideoGenerationRunnerState(
    phase = VideoGenerationPhase.Polling,
    owner = VideoGenerationOwner("generated-video", 1),
    progress = 0.45f,
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenVideoProgressPortrait() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = listOf(ChatMessage(ChatRole.USER, "Generate a short film of a fox in the snow.")),
                currentChatId = "generated-video",
                selectedModel = AddModelSamples.models.first(),
                replying = true,
                videoGeneration = SampleVideoProgress,
            ),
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

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun MainScreenVideoProgressLandscape() {
    SampleTheme {
        MainContent(
            uiState = MainUiState(
                messages = listOf(ChatMessage(ChatRole.USER, "Generate a short film of a fox in the snow.")),
                currentChatId = "generated-video",
                selectedModel = AddModelSamples.models.first(),
                replying = true,
                videoGeneration = SampleVideoProgress,
            ),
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
