package com.example.aichat.ui.main

import android.media.MediaMetadataRetriever
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.example.aichat.R
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowMediaMetadataRetriever

@RunWith(RobolectricTestRunner::class)
class AudioAttachmentCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        ShadowMediaMetadataRetriever.reset()
    }

    @After
    fun tearDown() {
        ShadowMediaMetadataRetriever.reset()
    }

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
    fun inactiveCardShowsSavedPositionOnDisabledSlider() {
        setCard(positionMs = 45_000L)

        composeTestRule.onNodeWithText("-0:45").assertIsDisplayed()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).assertIsNotEnabled()
        assertSliderProgress(0.5f)
    }

    @Test
    fun inactiveSliderUpdatesWhenPositionOrDurationChanges() {
        val positionMs = mutableStateOf(45_000L)
        val durationMs = mutableStateOf<Long?>(90_000L)
        composeTestRule.setContent {
            AIChatTheme {
                AudioAttachmentCardContent(
                    name = "interview.wav",
                    isPlaying = false,
                    positionMs = positionMs.value,
                    durationMs = durationMs.value,
                    onPlayPause = {},
                )
            }
        }
        assertSliderProgress(0.5f)

        composeTestRule.runOnIdle { durationMs.value = 120_000L }
        composeTestRule.waitForIdle()
        assertSliderProgress(0.375f)

        composeTestRule.runOnIdle { positionMs.value = 60_000L }
        composeTestRule.waitForIdle()
        assertSliderProgress(0.5f)
    }

    @Test
    fun sentAudioProgressSliderSeeksAndTracksPlayer() {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer()
        val controller = AudioPlaybackController(context) { fakePlayer.player }
        setSentAudio(attachments, reference, controller)
        composeTestRule.mainClock.autoAdvance = false
        val playDescription = context.getString(R.string.play_audio, "interview.wav")
        val pauseDescription = context.getString(R.string.pause_audio, "interview.wav")

        composeTestRule.onNodeWithContentDescription(playDescription).performClick()
        repeat(3) { composeTestRule.mainClock.advanceTimeByFrame() }

        composeTestRule.onNodeWithContentDescription(pauseDescription).assertIsDisplayed()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).assertIsEnabled()
            .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(0.5f)) }
        repeat(3) { composeTestRule.mainClock.advanceTimeByFrame() }

        assertEquals(45_000L, fakePlayer.positionMs)
        assertEquals(0.5f, sliderProgress(), 0.02f)

        composeTestRule.onNodeWithContentDescription(pauseDescription).performClick()
        repeat(2) { composeTestRule.mainClock.advanceTimeByFrame() }
        composeTestRule.onNodeWithContentDescription(playDescription).assertIsDisplayed()
        composeTestRule.mainClock.autoAdvance = true
    }

    @Test
    fun sentAudioUsesLongerMetadataDurationInsteadOfEndingSliderEarly() {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/mpeg", byteArrayOf(1, 2, 3))
        val uri = attachments.playableUri(reference)!!
        ShadowMediaMetadataRetriever.addMetadata(
            uri.toString(),
            MediaMetadataRetriever.METADATA_KEY_DURATION,
            "120000",
        )
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer()
        val controller = AudioPlaybackController(context) { fakePlayer.player }
        setSentAudio(attachments, reference, controller)
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            controller.metadataDurationFor(reference) == 120_000L
        }
        composeTestRule.mainClock.autoAdvance = false

        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).performClick()
        repeat(3) { composeTestRule.mainClock.advanceTimeByFrame() }
        composeTestRule.runOnIdle { fakePlayer.player.seekTo(90_000L) }
        repeat(3) { composeTestRule.mainClock.advanceTimeByFrame() }

        assertEquals(0.75f, sliderProgress(), 0.02f)
        composeTestRule.onNodeWithText("-0:30").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.pause_audio, "interview.wav"),
        ).performClick()
        repeat(2) { composeTestRule.mainClock.advanceTimeByFrame() }
        composeTestRule.mainClock.autoAdvance = true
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
    fun changingReferenceUsesItsOwnCachedMetadataDuration() {
        val attachments = ChatAttachments(context.filesDir)
        val firstReference = attachments.save("audio/mpeg", byteArrayOf(1))
        val secondReference = attachments.save("audio/mpeg", byteArrayOf(2))
        val controller = AudioPlaybackController(context) {
            AudioPlaybackControllerTest.FakePlayer().player
        }
        controller.cacheMetadataDuration(firstReference, 120_000L)
        controller.cacheMetadataDuration(secondReference, 60_000L)
        val currentReference = mutableStateOf(firstReference)
        composeTestRule.setContent {
            AIChatTheme {
                CompositionLocalProvider(LocalChatAttachments provides attachments) {
                    SentAudio(currentReference.value, "interview.wav", controller)
                }
            }
        }
        composeTestRule.onNodeWithText("-2:00").assertIsDisplayed()

        composeTestRule.runOnIdle { currentReference.value = secondReference }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("-1:00").assertIsDisplayed()
    }

    @Test
    fun switchingAudioKeepsThePreviousCardsDurationAndPosition() {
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

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "one.wav"),
        ).performClick()
        repeat(3) { composeTestRule.mainClock.advanceTimeByFrame() }
        composeTestRule.runOnIdle { players.single().player.seekTo(30_000L) }
        repeat(2) { composeTestRule.mainClock.advanceTimeByFrame() }
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "two.mp3"),
        ).performClick()
        repeat(3) { composeTestRule.mainClock.advanceTimeByFrame() }

        composeTestRule.onNodeWithText("-1:00").assertIsDisplayed()
        composeTestRule.onNodeWithText("-1:30").assertIsDisplayed()
        val sliders = composeTestRule.onAllNodesWithTag(AudioAttachmentSliderTestTag)
        sliders[0].assertIsNotEnabled()
        assertEquals(1f / 3f, sliders[0].fetchSemanticsNode()
            .config[SemanticsProperties.ProgressBarRangeInfo].current, 0f)
        sliders[1].assertIsEnabled()

        val pauseDescription = context.getString(R.string.pause_audio, "two.mp3")
        composeTestRule.onNodeWithContentDescription(pauseDescription).performClick()
        repeat(2) { composeTestRule.mainClock.advanceTimeByFrame() }
        composeTestRule.mainClock.autoAdvance = true
    }

    @Test
    fun remainingTimeHandlesUnknownEndedAndHourLongAudio() {
        assertEquals("--:--", formatAudioRemainingTime(0L, null))
        assertEquals("-1:30", formatAudioRemainingTime(0L, 90_000L))
        assertEquals("-1:30", formatAudioRemainingTime(1L, 90_000L))
        assertEquals("0:00", formatAudioRemainingTime(90_000L, 90_000L))
        assertEquals("-1:00:00", formatAudioRemainingTime(0L, 3_600_000L))
    }

    private fun sliderProgress(): Float =
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag)
            .fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current

    private fun assertSliderProgress(expected: Float) {
        assertEquals(expected, sliderProgress(), 0f)
    }

    private fun setSentAudio(
        attachments: ChatAttachments,
        reference: String,
        controller: AudioPlaybackController,
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                CompositionLocalProvider(LocalChatAttachments provides attachments) {
                    SentAudio(reference, "interview.wav", controller)
                }
            }
        }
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
                )
            }
        }
    }
}
