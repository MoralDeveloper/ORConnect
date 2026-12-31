package com.example.aichat.ui.main

import android.content.ClipboardManager
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import com.example.aichat.data.chat.MaxAudioMegabytes
import com.example.aichat.data.chat.MaxVideoMegabytes
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.ui.components.pngBytes
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
class MainContentTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val gpt = OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o")

    /** A 1 by 1 PNG, as a data URL. */
    private val sampleImage =
        "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg=="

    /** The attachments of the chat, which hold the sample picture as a file, as a sent message does. */
    private val attachments = ChatAttachments(File(context.filesDir, "main-content-attachments"))
    private val sampleImageReference by lazy { requireNotNull(attachments.saveDataUrl(sampleImage)) }
    private val sampleVideoReference by lazy { attachments.save("video/mp4", byteArrayOf(1, 2, 3)) }

    @Test
    fun theIntroShowsTheOrConnectAppName() {
        setMain(MainUiState(subtitleSeed = 0))

        composeTestRule.onNodeWithText("ORConnect").assertIsDisplayed()
    }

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
        setMain(MainUiState(selectedModel = gpt))

        composeTestRule.onNodeWithText("GPT-4o").assertIsDisplayed()
    }

    @Test
    fun tappingTheModelButtonAsksToOpenTheMenu() {
        var menuRequest: Boolean? = null
        setMain(MainUiState(), onModelMenuOpenChange = { menuRequest = it })

        composeTestRule.onNodeWithText(context.getString(R.string.select_model)).performClick()

        assertEquals(true, menuRequest)
    }

    @Test
    fun theOpenMenuListsTheSelectedModelAndARemoveModelItem() {
        setMain(MainUiState(selectedModel = gpt, modelMenuOpen = true))

        composeTestRule.onNode(hasText("GPT-4o") and hasAnyAncestor(isPopup())).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.remove_model)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(context.getString(R.string.add_model)).assertCountEquals(0)
    }

    @Test
    fun theSelectedModelInTheMenuIsShownChecked() {
        setMain(MainUiState(selectedModel = gpt, modelMenuOpen = true))

        composeTestRule.onNode(hasText("GPT-4o") and hasAnyAncestor(isPopup())).assertIsSelected()
    }

    @Test
    fun theModelButtonIsNoWiderThanItsLabel() {
        setMain(MainUiState(selectedModel = gpt))

        val button = composeTestRule.onNode(hasText("GPT-4o") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val label = composeTestRule.onNode(hasText("GPT-4o") and !hasClickAction(), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val paddingAndIconAllowance = with(composeTestRule.density) { 60.dp.toPx() }

        assertTrue(button.width - label.width <= paddingAndIconAllowance)
    }

    @Test
    fun tappingTheSelectedModelInTheMenuRemovesItWithoutClosingIt() {
        var removals = 0
        var menuRequest: Boolean? = null
        setMain(
            MainUiState(selectedModel = gpt, modelMenuOpen = true),
            onModelMenuOpenChange = { menuRequest = it },
            onModelRemove = { removals++ },
        )

        composeTestRule.onNode(hasText("GPT-4o") and hasAnyAncestor(isPopup())).performClick()

        assertEquals(1, removals)
        assertEquals(null, menuRequest)
    }

    @Test
    fun tappingRemoveModelInTheMenuRemovesTheSelectedModel() {
        var removals = 0
        setMain(MainUiState(selectedModel = gpt, modelMenuOpen = true), onModelRemove = { removals++ })

        composeTestRule.onNodeWithText(context.getString(R.string.remove_model)).performClick()

        assertEquals(1, removals)
    }

    @Test
    fun theAddModelItemClosesTheMenuAndOpensTheSheet() {
        var menuRequest: Boolean? = null
        var sheetRequest: Boolean? = null
        setMain(
            MainUiState(modelMenuOpen = true),
            onAddModelOpenChange = { sheetRequest = it },
            onModelMenuOpenChange = { menuRequest = it },
        )

        composeTestRule.onNodeWithText(context.getString(R.string.add_model)).performClick()

        assertEquals(false, menuRequest)
        assertEquals(true, sheetRequest)
    }

    @Test
    fun theModelMenuOffersAddModelAndNoEntriesWhenNothingIsSelected() {
        setMain(MainUiState(modelMenuOpen = true))

        composeTestRule.onAllNodesWithText("GPT-4o").assertCountEquals(0)
        composeTestRule.onAllNodesWithText(context.getString(R.string.remove_model)).assertCountEquals(0)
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
        composeTestRule.onNodeWithText("A programming language.").assertIsDisplayed()
        composeTestRule.onAllNodesWithText(subtitle).assertCountEquals(0)
    }

    @Test
    fun eachAssistantOutputShowsItsOwnModelNameAboveTheReply() {
        setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "First"),
                    ChatMessage(ChatRole.ASSISTANT, "First answer", modelName = "GPT-4o"),
                    ChatMessage(ChatRole.USER, "Second"),
                    ChatMessage(ChatRole.ASSISTANT, "Second answer", modelName = "Claude Sonnet 4.5"),
                ),
            ),
        )

        val firstLabel = boundsOf("GPT-4o")
        val firstAnswer = boundsOf("First answer")
        val secondLabel = boundsOf("Claude Sonnet 4.5")
        val secondAnswer = boundsOf("Second answer")
        composeTestRule.onNodeWithText("GPT-4o").assertIsDisplayed()
        composeTestRule.onNodeWithText("Claude Sonnet 4.5").assertIsDisplayed()
        assertTrue(firstLabel.bottom <= firstAnswer.top)
        assertTrue(secondLabel.bottom <= secondAnswer.top)
        assertEquals(firstAnswer.left, firstLabel.left, 0.5f)
        assertEquals(secondAnswer.left, secondLabel.left, 0.5f)
    }

    @Test
    fun aLegacyAssistantOutputDoesNotBorrowTheCurrentlySelectedModelsName() {
        setMain(
            MainUiState(
                messages = listOf(ChatMessage(ChatRole.ASSISTANT, "Legacy answer")),
                selectedModel = gpt,
            ),
        )

        composeTestRule.onNodeWithText("Legacy answer").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("GPT-4o").assertCountEquals(1)
    }

    @Test
    fun holdingASentMessageShowsItsActions() {
        setMain(MainUiState(messages = listOf(ChatMessage(ChatRole.USER, "What is Kotlin?"))))

        composeTestRule.onNodeWithText("What is Kotlin?").performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        listOf(R.string.copy_message, R.string.edit_message, R.string.delete_message, R.string.resend_message)
            .forEach { label ->
                composeTestRule.onNodeWithText(context.getString(label)).assertIsDisplayed()
            }
    }

    @Test
    fun holdingCopyInSentMessageMenuDoesNotCrash() {
        setMain(MainUiState(messages = listOf(ChatMessage(ChatRole.USER, "What is Kotlin?"))))
        composeTestRule.onNodeWithText("What is Kotlin?").performTouchInput { longClick() }

        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).performTouchInput {
            down(center)
            advanceEventTime(1_000)
            cancel()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).assertIsDisplayed()
    }

    @Test
    fun copyingASentMessageCopiesItsTextAndClosesTheMenu() {
        setMain(MainUiState(messages = listOf(ChatMessage(ChatRole.USER, "What is Kotlin?"))))
        composeTestRule.onNodeWithText("What is Kotlin?").performTouchInput { longClick() }

        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).performClick()
        composeTestRule.waitForIdle()

        val clipboard = context.getSystemService(ClipboardManager::class.java)
        assertEquals("What is Kotlin?", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        composeTestRule.onAllNodesWithText(context.getString(R.string.copy_message)).assertCountEquals(0)
    }

    @Test
    fun sentMessageEditAndDeleteActionsReceiveTheHeldMessagePosition() {
        var edited: Int? = null
        var deleted: Int? = null
        setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "First"),
                    ChatMessage(ChatRole.ASSISTANT, "Answer"),
                    ChatMessage(ChatRole.USER, "Second"),
                ),
            ),
            onEditMessage = { edited = it },
            onDeleteMessage = { deleted = it },
        )

        composeTestRule.onNodeWithText("Second").performTouchInput { longClick() }
        composeTestRule.onNodeWithText(context.getString(R.string.edit_message)).performClick()
        composeTestRule.onNodeWithText("Second").performTouchInput { longClick() }
        composeTestRule.onNodeWithText(context.getString(R.string.delete_message)).performClick()

        assertEquals(2, edited)
        assertEquals(2, deleted)
    }

    @Test
    fun resendingASentMessageUsesTheReplyRetryActionAndClosesTheMenu() {
        var retryCount = 0
        setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "What is Kotlin?"),
                    ChatMessage(ChatRole.ASSISTANT, "A programming language."),
                ),
                currentChatId = "completed",
            ),
            onRetryReply = { retryCount++ },
        )

        composeTestRule.onNodeWithText("What is Kotlin?").performTouchInput { longClick() }
        composeTestRule.onNodeWithText(context.getString(R.string.resend_message)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, retryCount)
        composeTestRule.onAllNodesWithText(context.getString(R.string.resend_message)).assertCountEquals(0)
    }

    @Test
    fun messageListChangesCloseAnOpenSentMessageMenu() {
        val first = ChatMessage(ChatRole.USER, "First")
        val second = ChatMessage(ChatRole.USER, "Second")
        val update = setMain(MainUiState(messages = listOf(first, second)))
        composeTestRule.onNodeWithText("Second").performTouchInput { longClick() }
        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).assertIsDisplayed()

        update(MainUiState(messages = listOf(second)))
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText(context.getString(R.string.copy_message)).assertCountEquals(0)
        composeTestRule.onNodeWithText("Second").performTouchInput { longClick() }
        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).assertIsDisplayed()

        update(MainUiState(messages = listOf(first, second)))
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText(context.getString(R.string.copy_message)).assertCountEquals(0)
    }

    @Test
    fun equalMessageReplacementCanReopenTheSentMessageMenu() {
        val original = ChatMessage(ChatRole.USER, "Same")
        val replacement = original.copy()
        val update = setMain(MainUiState(messages = listOf(original)))
        composeTestRule.onNodeWithText("Same").performTouchInput { longClick() }
        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).assertIsDisplayed()

        update(MainUiState(messages = listOf(replacement), replyError = ReplyError.MissingApiKey))
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText(context.getString(R.string.copy_message)).assertCountEquals(0)

        composeTestRule.onNodeWithText("Same").performTouchInput { longClick() }
        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).assertIsDisplayed()
    }

    @Test
    fun sentMessageMenuKeepsCopyEnabledWhileMutationsAreDisabledDuringStreaming() {
        setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Stream copy"),
                    ChatMessage(ChatRole.ASSISTANT, "A programming"),
                ),
                replying = true,
            ),
        )

        composeTestRule.onNodeWithText("Stream copy").performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(context.getString(R.string.copy_message))
            .assertIsDisplayed()
            .assertIsEnabled()
        listOf(R.string.edit_message, R.string.delete_message, R.string.resend_message)
            .forEach { label ->
                composeTestRule.onNodeWithText(context.getString(label))
                    .assertIsDisplayed()
                    .assertIsNotEnabled()
            }

        composeTestRule.onNodeWithText(context.getString(R.string.copy_message)).performClick()
        composeTestRule.waitForIdle()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        assertEquals("Stream copy", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test
    fun aCompletedLatestAssistantReplyShowsItsActions() {
        var retryCount = 0
        var deleteCount = 0
        setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "What is Kotlin?"),
                    ChatMessage(ChatRole.ASSISTANT, "A programming language."),
                ),
                currentChatId = "completed",
            ),
            onRetryReply = { retryCount++ },
            onDeleteReply = { deleteCount++ },
        )

        listOf(R.string.copy_reply, R.string.retry_reply, R.string.delete_reply).forEach { label ->
            composeTestRule.onNodeWithContentDescription(context.getString(label)).assertIsDisplayed()
        }
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.retry_reply)).performClick()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.delete_reply)).performClick()
        assertEquals(1, retryCount)
        assertEquals(1, deleteCount)
    }

    @Test
    fun aStreamingAssistantReplyShowsNoActions() {
        setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "What is Kotlin?"),
                    ChatMessage(ChatRole.ASSISTANT, "A programming"),
                ),
                replying = true,
                currentChatId = "streaming-actions",
            ),
        )

        listOf(R.string.copy_reply, R.string.retry_reply, R.string.delete_reply).forEach { label ->
            composeTestRule.onAllNodesWithContentDescription(context.getString(label)).assertCountEquals(0)
        }
    }

    @Test
    fun anOlderAssistantReplyShowsNoActions() {
        setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "What is Kotlin?"),
                    ChatMessage(ChatRole.ASSISTANT, "A programming language."),
                    ChatMessage(ChatRole.USER, "Tell me more"),
                ),
                currentChatId = "older-actions",
            ),
        )

        listOf(R.string.copy_reply, R.string.retry_reply, R.string.delete_reply).forEach { label ->
            composeTestRule.onAllNodesWithContentDescription(context.getString(label)).assertCountEquals(0)
        }
    }

    @Test
    fun aSentImageShowsAboveItsTextAtTheEndOfTheBubble() {
        val imageDescription = context.getString(R.string.sent_image_description)
        setMain(
            MainUiState(
                messages = listOf(ChatMessage(ChatRole.USER, "What do you see?", images = listOf(sampleImageReference))),
            ),
        )
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithContentDescription(imageDescription).fetchSemanticsNodes().isNotEmpty()
        }

        val image = composeTestRule.onNodeWithContentDescription(imageDescription).fetchSemanticsNode().boundsInRoot
        val text = composeTestRule.onNodeWithText("What do you see?", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        // The text node leaves out the bubble's horizontal padding, so the bubble's end is that padding further on.
        val bubbleEnd = text.right + 16 * context.resources.displayMetrics.density
        assertTrue(image.bottom <= text.top)
        assertEquals(bubbleEnd, image.right, 1f)
    }

    @Test
    fun tappingASentImageOpensItAndItsCloseButtonClosesIt() {
        val imageDescription = context.getString(R.string.sent_image_description)
        val closeDescription = context.getString(R.string.close)
        setMain(
            MainUiState(
                messages = listOf(ChatMessage(ChatRole.USER, "What do you see?", images = listOf(sampleImageReference))),
            ),
        )
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithContentDescription(imageDescription).fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithContentDescription(imageDescription).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(closeDescription).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithContentDescription(closeDescription).assertCountEquals(0)
    }

    @Test
    fun aMessageWithoutImagesShowsNoSentImage() {
        val imageDescription = context.getString(R.string.sent_image_description)
        setMain(MainUiState(messages = listOf(ChatMessage(ChatRole.USER, "Hello"))))

        composeTestRule.onAllNodesWithContentDescription(imageDescription).assertCountEquals(0)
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
    fun imagesSentToAModelThatCannotReadThemAreReported() {
        setMain(MainUiState(replyError = ReplyError.ImagesNotSupported))

        composeTestRule.onNodeWithText(context.getString(R.string.reply_error_images_not_supported)).assertIsDisplayed()
    }

    @Test
    fun videosSentToAModelThatCannotReadThemAreReported() {
        setMain(MainUiState(replyError = ReplyError.VideosNotSupported))

        composeTestRule.onNodeWithText(context.getString(R.string.reply_error_videos_not_supported)).assertIsDisplayed()
    }

    @Test
    fun aVideoOverTheSizeLimitIsReportedWithTheLimit() {
        setMain(MainUiState(replyError = ReplyError.VideoTooLarge))

        composeTestRule.onNodeWithText(
            context.getString(R.string.reply_error_video_too_large, MaxVideoMegabytes),
        ).assertIsDisplayed()
    }

    @Test
    fun aSentVideoIsShownAsAVideoTile() {
        val video = ChatMessage(ChatRole.USER, "What happens?", videos = listOf(sampleVideoReference))
        setMain(MainUiState(messages = listOf(video)))

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.sent_video_description))
            .assert(hasClickAction())
            .assertIsDisplayed()
    }

    @Test
    fun aGeneratedVideoIsShownInTheAssistantReplyWithActions() {
        setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Generate a dog"),
                    ChatMessage(
                        ChatRole.ASSISTANT,
                        "",
                        generatedVideos = listOf(sampleVideoReference),
                    ),
                ),
                currentChatId = "generated-video",
            ),
        )

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.generated_video_description))
            .assert(hasClickAction())
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.retry_reply)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.delete_reply)).assertIsDisplayed()
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.copy_reply)).assertCountEquals(0)
    }

    @Test
    fun generatedVideoMenuIsAtTheTopEndAndOmitsCopyAndTheLargeDownloadButton() {
        val expanded = mutableStateOf(false)
        setGeneratedVideoMenu(expanded)

        val video = composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.generated_video_description),
        ).fetchSemanticsNode().boundsInRoot
        val menu = composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.video_options),
        ).fetchSemanticsNode().boundsInRoot
        assertTrue(menu.center.x > video.center.x)
        assertTrue(menu.center.y < video.center.y)
        composeTestRule.onAllNodesWithText(context.getString(R.string.download_video)).assertCountEquals(0)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.video_options)).performClick()

        composeTestRule.onNodeWithText(context.getString(R.string.download_video)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.share_video)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(context.getString(R.string.copy_message)).assertCountEquals(0)
    }

    @Test
    fun generatedVideoDownloadMenuItemRunsItsActionAndClosesTheMenu() {
        val expanded = mutableStateOf(false)
        var downloaded: String? = null
        setGeneratedVideoMenu(expanded, onDownload = { downloaded = it })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.video_options)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.download_video)).performClick()

        assertEquals("generated-video", downloaded)
        assertEquals(false, expanded.value)
        composeTestRule.onAllNodesWithText(context.getString(R.string.download_video)).assertCountEquals(0)
    }

    @Test
    fun generatedVideoShareMenuItemRunsItsActionAndClosesTheMenu() {
        val expanded = mutableStateOf(false)
        var shared: String? = null
        setGeneratedVideoMenu(expanded, onShare = { shared = it })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.video_options)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.share_video)).performClick()

        assertEquals("generated-video", shared)
        assertEquals(false, expanded.value)
        composeTestRule.onAllNodesWithText(context.getString(R.string.share_video)).assertCountEquals(0)
    }

    @Test
    fun aGeneratedVideoFillsTheConversationWidthInsideItsPadding() {
        setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Generate a dog"),
                    ChatMessage(
                        ChatRole.ASSISTANT,
                        "",
                        generatedVideos = listOf(sampleVideoReference),
                    ),
                ),
                currentChatId = "generated-video-width",
            ),
        )

        val root = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        val video = composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.generated_video_description),
        ).fetchSemanticsNode().boundsInRoot
        val horizontalPadding = with(composeTestRule.density) { 18.dp.toPx() }

        assertEquals(root.left + horizontalPadding, video.left, 1f)
        assertEquals(root.right - horizontalPadding, video.right, 1f)
    }

    @Test
    fun aWideLoadedVideoFillsTheWidthAndKeepsItsAspectRatio() {
        setLoadedVideo("wide-video-preview", pixelWidth = 1280, pixelHeight = 704)

        val root = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        val video = composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.generated_video_description),
        ).fetchSemanticsNode().boundsInRoot

        assertEquals(root.width, video.width, 1f)
        assertEquals(video.width * 704f / 1280f, video.height, 1f)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aTallLoadedVideoFillsTheWidthAndKeepsItsAspectRatio() {
        setLoadedVideo("tall-video-preview", pixelWidth = 704, pixelHeight = 1280)

        val root = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        val video = composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.generated_video_description),
        ).fetchSemanticsNode().boundsInRoot

        assertEquals(root.width, video.width, 1f)
        assertEquals(video.width * 1280f / 704f, video.height, 1f)
    }

    @Test
    fun audioSentToAModelThatCannotReadItIsReported() {
        setMain(MainUiState(replyError = ReplyError.AudioNotSupported))

        composeTestRule.onNodeWithText(context.getString(R.string.reply_error_audio_not_supported)).assertIsDisplayed()
    }

    @Test
    fun anAudioFileOverTheSizeLimitIsReportedWithTheLimit() {
        setMain(MainUiState(replyError = ReplyError.AudioTooLarge))

        composeTestRule.onNodeWithText(
            context.getString(R.string.reply_error_audio_too_large, MaxAudioMegabytes),
        ).assertIsDisplayed()
    }

    @Test
    fun aSentAudioFileIsShownAsACardWithItsNameAndPlaybackControls() {
        val audio = ChatMessage(
            ChatRole.USER,
            "Summarize this",
            audios = listOf(attachments.save("audio/wav", byteArrayOf(1, 2, 3))),
            audioNames = listOf("interview.wav"),
        )
        setMain(MainUiState(messages = listOf(audio)))

        composeTestRule.onNodeWithText("interview.wav").assertIsDisplayed()
        composeTestRule.onNodeWithTag(AudioAttachmentCardTestTag, useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun anUnreadableImageIsReported() {
        setMain(MainUiState(replyError = ReplyError.UnreadableImage))

        composeTestRule.onNodeWithText(context.getString(R.string.reply_error_unsupported_image)).assertIsDisplayed()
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
    fun theSendButtonTurnsIntoAStopButtonWhileAReplyStreamsIn() {
        setMain(MainUiState(inputText = "Next question", replying = true))

        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.send)).assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.stop)).assertIsEnabled()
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

    @Test
    fun aNewChatFadesTheConversationOutAndTheIntroIn() {
        val subtitle = context.resources.getStringArray(R.array.intro_subtitles)[0]
        val switchTo = setMain(
            MainUiState(subtitleSeed = 0, messages = listOf(ChatMessage(ChatRole.USER, "What is Kotlin?"))),
        )
        composeTestRule.onNodeWithText("What is Kotlin?").assertIsDisplayed()

        crossfadeTo(MainUiState(subtitleSeed = 0), switchTo)

        composeTestRule.onAllNodesWithText("What is Kotlin?").assertCountEquals(1)
        composeTestRule.onAllNodesWithText(subtitle).assertCountEquals(1)
        finishCrossfade()
        composeTestRule.onNodeWithText(subtitle).assertIsDisplayed()
        composeTestRule.onAllNodesWithText("What is Kotlin?").assertCountEquals(0)
    }

    @Test
    fun theFirstSendFadesTheIntroOutAndTheConversationIn() {
        val subtitle = context.resources.getStringArray(R.array.intro_subtitles)[0]
        val switchTo = setMain(MainUiState(subtitleSeed = 0))
        composeTestRule.onNodeWithText(subtitle).assertIsDisplayed()

        crossfadeTo(
            MainUiState(subtitleSeed = 0, messages = listOf(ChatMessage(ChatRole.USER, "What is Kotlin?"))),
            switchTo,
        )

        composeTestRule.onAllNodesWithText("What is Kotlin?").assertCountEquals(1)
        composeTestRule.onAllNodesWithText(subtitle).assertCountEquals(1)
        finishCrossfade()
        composeTestRule.onNodeWithText("What is Kotlin?").assertIsDisplayed()
        composeTestRule.onAllNodesWithText(subtitle).assertCountEquals(0)
    }

    @Test
    fun aChatPickedFromHistoryFadesTheOpenChatOut() {
        val switchTo = setMain(
            MainUiState(messages = listOf(ChatMessage(ChatRole.USER, "What is Kotlin?")), currentChatId = "kotlin"),
        )
        composeTestRule.onNodeWithText("What is Kotlin?").assertIsDisplayed()

        crossfadeTo(
            MainUiState(messages = listOf(ChatMessage(ChatRole.USER, "Explain coroutines")), currentChatId = "coroutines"),
            switchTo,
        )

        composeTestRule.onAllNodesWithText("What is Kotlin?").assertCountEquals(1)
        composeTestRule.onAllNodesWithText("Explain coroutines").assertCountEquals(1)
        finishCrossfade()
        composeTestRule.onNodeWithText("Explain coroutines").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("What is Kotlin?").assertCountEquals(0)
    }

    @Test
    fun openingALongConversationLandsAtTheNewestMessage() {
        val messages = longMarkdownConversation(pairs = 10)
        setMain(MainUiState(messages = messages, currentChatId = "long-open"))

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reply 9 tail").assertIsDisplayed()
    }

    @Test
    fun scrollingDownFastThenScrollingUpDoesNotJumpToTheTop() {
        val messages = longMarkdownConversation(pairs = 12)
        setMain(MainUiState(messages = messages, currentChatId = "long-up"))
        composeTestRule.waitForIdle()

        val list = composeTestRule.onAllNodes(hasScrollAction())[0]
        list.performScrollToIndex(0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Prompt 0").assertIsDisplayed()

        // Scroll down fast to near the end so earlier messages leave the viewport, then fling up once.
        repeat(8) {
            list.performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.25f, durationMillis = 80) }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Prompt 0").assertCountEquals(0)

        list.performTouchInput { swipeDown(startY = bottom * 0.25f, endY = bottom * 0.7f, durationMillis = 120) }
        composeTestRule.waitForIdle()

        // One moderate upward fling from near the bottom of a 12-pair chat must not jump straight to Prompt 0.
        composeTestRule.onAllNodesWithText("Prompt 0").assertCountEquals(0)
    }

    @Test
    fun scrollingDownFromTheTopMovesPastEarlierUserMessages() {
        val messages = buildList {
            add(ChatMessage(ChatRole.USER, "Prompt 0"))
            add(ChatMessage(ChatRole.ASSISTANT, "Short intro reply."))
            addAll(longMarkdownConversation(pairs = 12, startIndex = 1))
        }
        setMain(MainUiState(messages = messages, currentChatId = "long-down"))
        composeTestRule.waitForIdle()

        val list = composeTestRule.onAllNodes(hasScrollAction())[0]
        list.performScrollToIndex(0)
        composeTestRule.waitForIdle()

        list.performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.2f, durationMillis = 60) }
        composeTestRule.waitForIdle()

        // Prompt 0 and Prompt 1 must have scrolled off top; the fling must not stall at Prompt 1 before Reply 1 expands.
        composeTestRule.onAllNodesWithText("Prompt 0").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Prompt 1").assertCountEquals(0)
    }

    @Test
    fun sendingFromAScrolledUpListScrollsToTheNewMessage() {
        val messages = longMarkdownConversation(pairs = 12)
        val update = setMain(MainUiState(messages = messages, currentChatId = "send-from-up"))
        composeTestRule.waitForIdle()

        // Swipes toward older messages, as the user does, so the list stops following the newest message.
        val list = composeTestRule.onAllNodes(hasScrollAction())[0]
        repeat(8) {
            list.performTouchInput { swipeDown(startY = bottom * 0.25f, endY = bottom * 0.7f, durationMillis = 80) }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Reply 11 tail").assertCountEquals(0)

        composeTestRule.runOnIdle {
            update(
                MainUiState(
                    messages = messages + listOf(
                        ChatMessage(ChatRole.USER, "Send from up"),
                        ChatMessage(ChatRole.ASSISTANT, ""),
                    ),
                    replying = true,
                    currentChatId = "send-from-up",
                ),
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Send from up").assertIsDisplayed()
    }

    @Test
    fun anUnseenReplyMeasuresOnItsFirstFrame() {
        composeTestRule.mainClock.autoAdvance = false
        setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Question"),
                    ChatMessage(ChatRole.ASSISTANT, "Fresh **first-frame** markdown answer."),
                ),
                currentChatId = "first-frame",
            ),
        )
        composeTestRule.mainClock.advanceTimeByFrame()

        composeTestRule.onNodeWithText("Fresh first-frame markdown answer.").assertIsDisplayed()
        composeTestRule.mainClock.autoAdvance = true
    }

    @Test
    fun aStreamingReplyUpdatesAsNewChunksArrive() {
        val update = setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Stream"),
                    ChatMessage(ChatRole.ASSISTANT, "Chunk one"),
                ),
                replying = true,
                currentChatId = "streaming",
            ),
        )
        composeTestRule.onNodeWithText("Chunk one").assertIsDisplayed()

        composeTestRule.runOnIdle {
            update(
                MainUiState(
                    messages = listOf(
                        ChatMessage(ChatRole.USER, "Stream"),
                        ChatMessage(ChatRole.ASSISTANT, "Chunk one\n\nChunk two"),
                    ),
                    replying = true,
                    currentChatId = "streaming",
                ),
            )
        }
        composeTestRule.waitUntilExactlyOneExists(hasText("Chunk two"))
        composeTestRule.onNodeWithText("Chunk one").assertIsDisplayed()
        composeTestRule.onNodeWithText("Chunk two").assertIsDisplayed()
    }

    @Test
    fun aStreamingReplyScrollsItsEndSixteenDpAboveTheInputBar() {
        val update = setMain(
            MainUiState(
                messages = listOf(
                    ChatMessage(ChatRole.USER, "Stream"),
                    ChatMessage(ChatRole.ASSISTANT, "Chunk one"),
                ),
                replying = true,
                currentChatId = "streaming-end",
            ),
        )
        val streamedReply = (1..12).joinToString("\n\n") { paragraph ->
            "Streamed paragraph $paragraph with enough words to wrap across several lines on screen."
        } + "\n\nStreaming tail"

        composeTestRule.runOnIdle {
            update(
                MainUiState(
                    messages = listOf(
                        ChatMessage(ChatRole.USER, "Stream"),
                        ChatMessage(ChatRole.ASSISTANT, streamedReply),
                    ),
                    replying = true,
                    currentChatId = "streaming-end",
                ),
            )
        }
        composeTestRule.waitUntilExactlyOneExists(hasText("Streaming tail"))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Streaming tail").assertIsDisplayed()
        val tail = boundsOf("Streaming tail")
        val inputBar = composeTestRule.onNodeWithTag(InputBarTestTag).fetchSemanticsNode().boundsInRoot
        val expectedGap = with(composeTestRule.density) { 16.dp.toPx() }
        assertEquals(expectedGap, inputBar.top - tail.bottom, 1f)
    }

    private fun longMarkdownConversation(pairs: Int, startIndex: Int = 0): List<ChatMessage> = buildList {
        repeat(pairs) { offset ->
            val index = startIndex + offset
            add(ChatMessage(ChatRole.USER, "Prompt $index"))
            val body = (1..8).joinToString("\n\n") { paragraph ->
                "Reply $index paragraph $paragraph with **Markdown** details about topic $index " +
                    "and enough words to wrap across multiple lines on screen."
            }
            add(ChatMessage(ChatRole.ASSISTANT, "$body\n\nReply $index tail"))
        }
    }

    /**
     * Switches the state with the clock paused and steps it 100 ms, so both the outgoing and incoming content are
     * still on screen. Call [finishCrossfade] to let the transition complete.
     */
    private fun crossfadeTo(next: MainUiState, switchTo: (MainUiState) -> Unit) {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.runOnIdle { switchTo(next) }
        repeat(2) {
            composeTestRule.mainClock.advanceTimeBy(50)
            composeTestRule.waitForIdle()
        }
    }

    private fun finishCrossfade() {
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
    }

    private fun setGeneratedVideoMenu(
        expanded: MutableState<Boolean>,
        onDownload: (String) -> Unit = {},
        onShare: (String) -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                GeneratedVideoContent(
                    reference = "generated-video",
                    onDownload = onDownload,
                    onShare = onShare,
                    menuExpanded = expanded.value,
                    onMenuExpandedChange = { expanded.value = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    private fun setLoadedVideo(reference: String, pixelWidth: Int, pixelHeight: Int) {
        requireNotNull(prewarmSentImage(reference, pngBytes(pixelWidth, pixelHeight)))
        composeTestRule.setContent {
            AIChatTheme {
                SentVideo(
                    reference = reference,
                    preview = null,
                    size = null,
                    modifier = Modifier.fillMaxWidth(),
                    contentDescription = context.getString(R.string.generated_video_description),
                    fillAvailableWidth = true,
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    /** Sets the content and returns a function that changes the UI state it shows. */
    private fun setMain(
        uiState: MainUiState,
        onAddModelOpenChange: (Boolean) -> Unit = {},
        onModelMenuOpenChange: (Boolean) -> Unit = {},
        onModelRemove: () -> Unit = {},
        onChatsOpenChange: (Boolean) -> Unit = {},
        onNewChat: () -> Unit = {},
        onRetryReply: () -> Unit = {},
        onDeleteReply: () -> Unit = {},
        onEditMessage: (Int) -> Unit = {},
        onDeleteMessage: (Int) -> Unit = {},
    ): (MainUiState) -> Unit {
        var state by mutableStateOf(uiState)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalChatAttachments provides attachments) {
                AIChatTheme {
                    MainContent(
                        uiState = state,
                        onInputChange = {},
                        onSend = {},
                        onAddModelOpenChange = onAddModelOpenChange,
                        onModelMenuOpenChange = onModelMenuOpenChange,
                        onModelRemove = onModelRemove,
                        onChatsOpenChange = onChatsOpenChange,
                        onNewChat = onNewChat,
                        onOpenSettings = {},
                        onRetryReply = onRetryReply,
                        onDeleteReply = onDeleteReply,
                        onEditMessage = onEditMessage,
                        onDeleteMessage = onDeleteMessage,
                    )
                }
            }
        }
        return { state = it }
    }

    private fun boundsOf(text: String): Rect =
        composeTestRule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
}
