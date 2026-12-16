package com.example.aichat.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import com.example.aichat.ui.reply.SampleImageUrl
import com.example.aichat.ui.theme.AIChatTheme

private val SampleConversation = listOf(
    ChatMessage(ChatRole.USER, "What is a sealed interface in Kotlin?"),
    ChatMessage(
        ChatRole.ASSISTANT,
        "A sealed interface limits its implementations to the same module and " +
            "package, so a `when` over it can be checked for completeness.",
    ),
    ChatMessage(ChatRole.USER, "Show a short example."),
)

// Long enough that messages run behind the header and the input bar at both ends of the list.
private val LongConversation = List(6) { SampleConversation }.flatten()

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenIdlePortrait() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(inputText = "Hello"),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(selectedModel = AddModelsSamples.models.first()),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(inputText = "Hello"),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SampleConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SampleConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SampleConversation.take(1),
                replyError = ReplyError.Failed("Rate limit exceeded"),
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What is this?",
                replyError = ReplyError.ImagesNotSupported,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What is this?",
                replyError = ReplyError.ImagesNotSupported,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What happens?",
                replyError = ReplyError.VideosNotSupported,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What happens?",
                replyError = ReplyError.VideosNotSupported,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What happens?",
                replyError = ReplyError.VideoTooLarge,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What is this?",
                replyError = ReplyError.UnreadableImage,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "What is this?",
                replyError = ReplyError.UnreadableImage,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = LongConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = LongConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
            onModelMenuOpenChange = {},
            onModelRemove = {},
            onChatsOpenChange = {},
            onNewChat = {},
            onOpenSettings = {},
        )
    }
}

private val SentImageConversation = listOf(
    ChatMessage(ChatRole.USER, "What do you see?", images = listOf(SampleImageUrl)),
    ChatMessage(ChatRole.ASSISTANT, "A yellow disc on a blue background."),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenSentImagePortrait() {
    prewarmSentImage(SampleImageUrl)
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentImageConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    prewarmSentImage(SampleImageUrl)
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentImageConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
            onModelMenuOpenChange = {},
            onModelRemove = {},
            onChatsOpenChange = {},
            onNewChat = {},
            onOpenSettings = {},
        )
    }
}

// A stand-in for a video: its preview is the sample picture, as the system's thumbnail of a video is a picture.
private const val SampleVideoUrl = "data:video/mp4;base64,AAAA"

private val SentVideoConversation = listOf(
    ChatMessage(
        ChatRole.USER,
        "What happens in this clip?",
        videos = listOf(SampleVideoUrl),
        videoPreviews = listOf(SampleImageUrl),
    ),
    ChatMessage(ChatRole.ASSISTANT, "A yellow disc rolls across a blue background."),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenSentVideoPortrait() {
    prewarmSentImage(SampleImageUrl)
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentVideoConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    prewarmSentImage(SampleImageUrl)
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentVideoConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    ChatMessage(ChatRole.USER, "What happens in this clip?", videos = listOf("data:video/webm;base64,BBBB")),
    ChatMessage(ChatRole.ASSISTANT, "I can't see the clip."),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenSentVideoPreviewUnavailablePortrait() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentUnreadableVideoConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    prewarmSentImage(SampleTallImageUrl)
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Read this page.", images = listOf(SampleTallImageUrl)),
                    ChatMessage(ChatRole.ASSISTANT, "It is a tall image of a blue background."),
                ),
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
        audios = listOf("data:audio/wav;base64,AAAA"),
        audioNames = listOf("interview-final.wav"),
    ),
    ChatMessage(ChatRole.ASSISTANT, "The speaker describes how the team planned the release."),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenSentAudioPortrait() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentAudioConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentAudioConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "Summarize this recording.",
                replyError = ReplyError.AudioNotSupported,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
        files = listOf("data:application/pdf;base64,AAAA"),
        fileNames = listOf("quarterly-report.pdf"),
    ),
    ChatMessage(ChatRole.ASSISTANT, "The report covers revenue, hiring, and the plan for the next quarter."),
)

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun MainScreenSentDocumentPortrait() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentDocumentConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                messages = SentDocumentConversation,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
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
    AIChatTheme {
        MainContent(
            uiState = MainUiState(
                inputText = "Summarize this report.",
                replyError = ReplyError.FilesNotSupported,
                selectedModel = AddModelsSamples.models.first(),
            ),
            onInputChange = {},
            onSend = {},
            onAddModelsOpenChange = {},
            onModelMenuOpenChange = {},
            onModelRemove = {},
            onChatsOpenChange = {},
            onNewChat = {},
            onOpenSettings = {},
        )
    }
}
