package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.example.aichat.R
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AudioAttachmentCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun cardShowsItsNamePlayButtonAndRemainingTime() {
        var clicks = 0
        setCard(positionMs = 15_000L, onPlayPause = { clicks++ })

        composeTestRule.onNodeWithText("interview.wav").assertIsDisplayed()
        composeTestRule.onNodeWithText("-1:15").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, clicks)
    }

    @Test
    fun playingCardShowsAPauseButton() {
        var clicks = 0
        setCard(isPlaying = true, positionMs = 30_000L, onPlayPause = { clicks++ })

        composeTestRule.onNodeWithText("-1:00").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.pause_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, clicks)
    }

    @Test
    fun sliderSeeksToTheChosenPosition() {
        var seekPosition: Long? = null
        setCard(seekEnabled = true, onSeek = { seekPosition = it })

        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.audio_progress, "interview.wav"),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag)
            .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(0.5f)) }
        composeTestRule.waitForIdle()

        assertEquals(45_000L, seekPosition)
    }

    @Test
    fun unknownDurationDisablesTheSlider() {
        setCard(durationMs = null)

        composeTestRule.onNodeWithText("--:--").assertIsDisplayed()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).assertIsNotEnabled()
    }

    @Test
    fun playbackErrorReplacesTheRemainingTime() {
        setCard(failed = true)

        composeTestRule.onNodeWithText(context.getString(R.string.audio_playback_error)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).assertIsEnabled()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).assertIsNotEnabled()
    }

    @Test
    fun sentAudioRecomposesWhenPlaybackStartsAndPauses() {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer()
        val controller = AudioPlaybackController(context) { fakePlayer.player }
        composeTestRule.setContent {
            AIChatTheme {
                CompositionLocalProvider(LocalChatAttachments provides attachments) {
                    SentAudio(reference, "interview.wav", controller)
                }
            }
        }
        val playDescription = context.getString(R.string.play_audio, "interview.wav")
        val pauseDescription = context.getString(R.string.pause_audio, "interview.wav")

        composeTestRule.onNodeWithContentDescription(playDescription).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription(pauseDescription).assertIsDisplayed()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).assertIsEnabled()

        composeTestRule.onNodeWithContentDescription(pauseDescription).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription(playDescription).assertIsDisplayed()
    }

    @Test
    fun switchingAudioKeepsThePreviousCardsDuration() {
        val attachments = ChatAttachments(context.filesDir)
        val firstReference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val secondReference = attachments.save("audio/mpeg", byteArrayOf(4, 5, 6))
        val players = mutableListOf<AudioPlaybackControllerTest.FakePlayer>()
        val controller = AudioPlaybackController(context) {
            AudioPlaybackControllerTest.FakePlayer().also(players::add).player
        }
        composeTestRule.setContent {
            AIChatTheme {
                CompositionLocalProvider(LocalChatAttachments provides attachments) {
                    Column {
                        SentAudio(firstReference, "one.wav", controller)
                        SentAudio(secondReference, "two.mp3", controller)
                    }
                }
            }
        }

        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "one.wav"),
        ).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "two.mp3"),
        ).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText("-1:30").assertCountEquals(2)
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "one.wav"),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.pause_audio, "two.mp3"),
        ).assertIsDisplayed()
    }

    @Test
    fun remainingTimeHandlesUnknownEndedAndHourLongAudio() {
        assertEquals("--:--", formatAudioRemainingTime(0L, null))
        assertEquals("-1:30", formatAudioRemainingTime(0L, 90_000L))
        assertEquals("-1:30", formatAudioRemainingTime(1L, 90_000L))
        assertEquals("0:00", formatAudioRemainingTime(90_000L, 90_000L))
        assertEquals("-1:00:00", formatAudioRemainingTime(0L, 3_600_000L))
    }

    private fun setCard(
        name: String = "interview.wav",
        isPlaying: Boolean = false,
        positionMs: Long = 0L,
        durationMs: Long? = 90_000L,
        onPlayPause: () -> Unit = {},
        playEnabled: Boolean = true,
        seekEnabled: Boolean = false,
        failed: Boolean = false,
        onSeek: (Long) -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                AudioAttachmentCardContent(
                    name = name,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onPlayPause = onPlayPause,
                    playEnabled = playEnabled,
                    seekEnabled = seekEnabled,
                    failed = failed,
                    onSeek = onSeek,
                )
            }
        }
    }
}
