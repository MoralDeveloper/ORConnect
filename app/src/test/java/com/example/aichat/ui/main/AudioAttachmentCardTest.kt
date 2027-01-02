package com.example.aichat.ui.main

import android.media.MediaMetadataRetriever
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.test.performTouchInput
import androidx.media3.common.Player
import com.example.aichat.R
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    private val controllers = mutableListOf<AudioPlaybackController>()

    @Before
    fun setUp() {
        ShadowMediaMetadataRetriever.reset()
    }

    @After
    fun tearDown() {
        controllers.forEach { it.release() }
        controllers.clear()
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
    fun estimatedDurationEndDiffersFromExactPausedCompletion() {
        val positionMs = mutableStateOf(90_000L)
        val sampledPositionMs = mutableStateOf(89_000L)
        val playbackStatus = mutableStateOf(AudioStatus.PLAYING)
        composeTestRule.setContent {
            AIChatTheme {
                AudioAttachmentCardContent(
                    name = "interview.wav",
                    isPlaying = playbackStatus.value == AudioStatus.PLAYING,
                    positionMs = positionMs.value,
                    durationMs = 90_000L,
                    onPlayPause = {},
                    sampledPositionMs = sampledPositionMs.value,
                    playbackStatus = playbackStatus.value,
                )
            }
        }

        composeTestRule.onNodeWithText("--:--").assertIsDisplayed()
        composeTestRule.onNodeWithText("0:00").assertDoesNotExist()
        assertTrue(sliderProgress() > 0.99f)
        assertTrue(sliderProgress() < 1f)

        composeTestRule.runOnIdle { positionMs.value = 95_000L }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("--:--").assertIsDisplayed()
        composeTestRule.onNodeWithText("0:00").assertDoesNotExist()
        assertTrue(sliderProgress() > 0.99f)
        assertTrue(sliderProgress() < 1f)

        composeTestRule.runOnIdle {
            positionMs.value = 90_000L
            sampledPositionMs.value = 90_000L
            playbackStatus.value = AudioStatus.PAUSED
        }
        composeTestRule.waitForIdle()
        assertEquals(1f, sliderProgress(), 0f)
        composeTestRule.onNodeWithText("0:00").assertIsDisplayed()
    }

    @Test
    fun sentAudioProgressSliderSeeksAndTracksPlayer() {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer()
        val controller = audioController(fakePlayer)
        setSentAudio(attachments, reference, controller)
        val playDescription = context.getString(R.string.play_audio, "interview.wav")
        val pauseDescription = context.getString(R.string.pause_audio, "interview.wav")

        composeTestRule.onNodeWithContentDescription(playDescription).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(pauseDescription).assertIsDisplayed()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).assertIsEnabled()
            .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(0.5f)) }
        composeTestRule.waitForIdle()

        assertEquals(45_000L, fakePlayer.positionMs)
        assertEquals(0.5f, sliderProgress(), 0.02f)

        composeTestRule.onNodeWithContentDescription(pauseDescription).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(playDescription).assertIsDisplayed()
    }

    @Test
    fun endedSliderLandsOnExactDurationAndReplays() {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer().apply { durationMs = 90_100L }
        val controller = audioController(fakePlayer)
        setSentAudio(attachments, reference, controller)
        val playDescription = context.getString(R.string.play_audio, "interview.wav")
        composeTestRule.onNodeWithContentDescription(playDescription).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { fakePlayer.end() }
        composeTestRule.waitForIdle()
        assertEquals(1f, sliderProgress(), 0f)
        composeTestRule.onNodeWithText("0:00").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription(playDescription).performClick()
        composeTestRule.waitForIdle()
        assertTrue(sliderProgress() < 0.1f)
    }

    @Test
    fun pausedSeekUsesExactNonTickAlignedPlayerPosition() {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer().apply { durationMs = 90_100L }
        val controller = audioController(fakePlayer)
        setSentAudio(attachments, reference, controller)
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.pause_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).performSemanticsAction(
            SemanticsActions.SetProgress,
        ) { assertTrue(it(45_100f / 90_100f)) }
        composeTestRule.waitForIdle()

        assertEquals(45_100L, fakePlayer.positionMs)
        assertEquals(
            fakePlayer.positionMs.toFloat() / fakePlayer.durationMs.toFloat(),
            sliderProgress(),
            0.0001f,
        )
    }

    @Test
    fun playingSliderCanBeDraggedToEnd() {
        verifyDragToEnd(paused = false)
    }

    @Test
    fun pausedSliderCanBeDraggedToEnd() {
        verifyDragToEnd(paused = true)
    }

    private fun verifyDragToEnd(paused: Boolean) {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer()
        val controller = audioController(fakePlayer)
        setSentAudio(attachments, reference, controller)
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()
        if (paused) {
            composeTestRule.onNodeWithContentDescription(
                context.getString(R.string.pause_audio, "interview.wav"),
            ).performClick()
            composeTestRule.waitForIdle()
        }

        dragSlider(0.1f, 0.99f, finish = false)
        assertEquals(1f, sliderProgress(), 0.05f)
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).performTouchInput { up() }
        composeTestRule.waitForIdle()
        assertEquals(1f, sliderProgress(), 0.05f)
    }

    @Test
    fun playingSliderKeepsDraggedPositionUntilSeekIsAcknowledged() {
        verifyDelayedTouchSeek(paused = false)
    }

    @Test
    fun pausedSliderKeepsDraggedPositionUntilSeekIsAcknowledged() {
        verifyDelayedTouchSeek(paused = true)
    }

    private fun verifyDelayedTouchSeek(paused: Boolean) {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer()
        val controller = audioController(fakePlayer)
        setSentAudio(attachments, reference, controller)
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()
        if (paused) {
            composeTestRule.onNodeWithContentDescription(
                context.getString(R.string.pause_audio, "interview.wav"),
            ).performClick()
            composeTestRule.waitForIdle()
        }
        composeTestRule.runOnIdle { fakePlayer.delaySeeks = true }

        dragSlider(0.1f, 0.75f, finish = false)
        val draggedFraction = sliderProgress()
        val draggedPosition = (draggedFraction * 90_000f).toLong()
        composeTestRule.waitForIdle()
        assertEquals(draggedFraction, sliderProgress(), 0f)
        composeTestRule.onNodeWithText(formatAudioRemainingTime(draggedPosition, 90_000L))
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).performTouchInput { up() }
        composeTestRule.waitForIdle()

        val target = fakePlayer.pendingSeekPositionMs!!
        assertTrue(target > 45_000L)
        assertEquals(target.toFloat() / 90_000f, sliderProgress(), 0.001f)
        assertEquals(target, controller.positionFor(reference))
        composeTestRule.waitForIdle()
        assertEquals(target.toFloat() / 90_000f, sliderProgress(), 0.001f)
        assertEquals(target, controller.positionFor(reference))
        composeTestRule.onNodeWithText(formatAudioRemainingTime(target, 90_000L)).assertIsDisplayed()

        composeTestRule.runOnIdle { fakePlayer.acknowledgeSeek(54_000L) }
        composeTestRule.waitForIdle()
        assertEquals(0.6f, sliderProgress(), 0.01f)
        assertEquals(54_000L, controller.trackState(reference).value.sampledPositionMs)
    }

    @Test
    fun finishedSeekClearsLocalDragWithoutParentAcknowledgement() {
        setCard(positionMs = 15_000L, seekEnabled = true)

        dragSlider(0.1f, 0.75f)

        assertEquals(15_000f / 90_000f, sliderProgress(), 0.0001f)
        composeTestRule.onNodeWithText("-1:15").assertIsDisplayed()
    }

    @Test
    fun pausedSliderObservesSeekCommandAvailability() {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer()
        val controller = audioController(fakePlayer)
        setSentAudio(attachments, reference, controller)
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.pause_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).assertIsEnabled()

        composeTestRule.runOnIdle { fakePlayer.setSeekCommandAvailable(false) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).assertIsNotEnabled()

        composeTestRule.runOnIdle { fakePlayer.setSeekCommandAvailable(true) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).assertIsEnabled()
    }

    @Test
    fun disablingSeekDuringDragClearsThePreview() {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer()
        val controller = audioController(fakePlayer)
        setSentAudio(attachments, reference, controller)
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.pause_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()
        dragSlider(0.1f, 0.75f, finish = false)
        assertTrue(sliderProgress() > 0.5f)

        composeTestRule.runOnIdle { fakePlayer.setSeekCommandAvailable(false) }
        composeTestRule.waitForIdle()

        assertEquals(0f, sliderProgress(), 0f)
        composeTestRule.onNodeWithText("-1:30").assertIsDisplayed()
        assertNull(fakePlayer.pendingSeekPositionMs)
    }

    @Test
    fun durationChangeDuringDragRejectsTheStaleSeek() {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer()
        val controller = audioController(fakePlayer)
        setSentAudio(attachments, reference, controller)
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.pause_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()
        dragSlider(0.1f, 0.75f, finish = false)

        composeTestRule.runOnIdle {
            fakePlayer.durationMs = 120_000L
            fakePlayer.updatePosition(0L)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).performTouchInput { up() }
        composeTestRule.waitForIdle()

        assertNull(fakePlayer.pendingSeekPositionMs)
        assertFalse(controller.trackState(reference).value.isSeekPending)
    }

    @Test
    fun sentAudioUsesReconciledDurationWithoutReachingTheEndEarly() {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/mpeg", byteArrayOf(1, 2, 3))
        val uri = attachments.playableUri(reference)!!
        ShadowMediaMetadataRetriever.addMetadata(
            uri.toString(),
            MediaMetadataRetriever.METADATA_KEY_DURATION,
            "120000",
        )
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer().apply { durationMs = 96_000L }
        val controller = AudioPlaybackController(
            context,
            playerFactory = { fakePlayer.player },
            metadataDispatcher = Dispatchers.Unconfined,
            delay = { awaitCancellation() },
        ).also(controllers::add)
        setSentAudio(attachments, reference, controller)
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            controller.metadataDurationFor(reference) == 120_000L
        }
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { fakePlayer.player.seekTo(96_000L) }
        composeTestRule.waitForIdle()
        assertEquals(0.8f, sliderProgress(), 0.02f)
        composeTestRule.onNodeWithText("-0:24").assertIsDisplayed()

        composeTestRule.runOnIdle { fakePlayer.updatePosition(100_000L) }
        composeTestRule.waitForIdle()
        assertTrue(sliderProgress() in 0.80f..0.85f)
        composeTestRule.onNodeWithText("-0:20").assertIsDisplayed()

        composeTestRule.runOnIdle { fakePlayer.end(120_000L) }
        composeTestRule.waitForIdle()
        assertEquals(1f, sliderProgress(), 0f)
        composeTestRule.onNodeWithText("0:00").assertIsDisplayed()
    }

    @Test
    fun earlyPlaybackEndUsesActualEndForSliderAndRemainingTime() {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/mpeg", byteArrayOf(1, 2, 3))
        val fakePlayer = AudioPlaybackControllerTest.FakePlayer().apply { durationMs = 120_000L }
        val controller = audioController(fakePlayer)
        setSentAudio(attachments, reference, controller)
        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "interview.wav"),
        ).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { fakePlayer.end(90_000L) }
        composeTestRule.waitForIdle()

        assertEquals(1f, sliderProgress(), 0f)
        composeTestRule.onNodeWithText("0:00").assertIsDisplayed()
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
        val controller = audioController { AudioPlaybackControllerTest.FakePlayer().player }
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
    fun switchingAudioKeepsThePreviousCardsDurationAndPositionAndReusesPlayer() {
        val attachments = ChatAttachments(context.filesDir)
        val firstReference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val secondReference = attachments.save("audio/mpeg", byteArrayOf(4, 5, 6))
        val players = mutableListOf<AudioPlaybackControllerTest.FakePlayer>()
        val controller = audioController(players)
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
        composeTestRule.runOnIdle { players.single().player.seekTo(30_000L) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.play_audio, "two.mp3"),
        ).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, players.size)
        composeTestRule.onNodeWithText("-1:00").assertIsDisplayed()
        composeTestRule.onNodeWithText("-1:30").assertIsDisplayed()
        val sliders = composeTestRule.onAllNodesWithTag(AudioAttachmentSliderTestTag)
        sliders[0].assertIsNotEnabled()
        assertEquals(1f / 3f, sliders[0].fetchSemanticsNode()
            .config[SemanticsProperties.ProgressBarRangeInfo].current, 0.001f)
        sliders[1].assertIsEnabled()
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

    private fun dragSlider(from: Float, to: Float, finish: Boolean = true) {
        composeTestRule.onNodeWithTag(AudioAttachmentSliderTestTag).performTouchInput {
            down(Offset(width * from, center.y))
            moveTo(Offset(width * to, center.y))
            if (finish) up()
        }
        composeTestRule.waitForIdle()
    }

    private fun audioController(player: AudioPlaybackControllerTest.FakePlayer) =
        audioController { player.player }

    private fun audioController(players: MutableList<AudioPlaybackControllerTest.FakePlayer>) =
        audioController {
            AudioPlaybackControllerTest.FakePlayer().also(players::add).player
        }

    private fun audioController(playerFactory: () -> Player): AudioPlaybackController =
        AudioPlaybackController(
            context,
            playerFactory = { playerFactory() },
            metadataReader = { _, _ -> null },
            delay = { awaitCancellation() },
        ).also(controllers::add)

    private fun setSentAudio(
        attachments: ChatAttachments,
        reference: String,
        controller: AudioPlaybackController,
        modifier: Modifier = Modifier,
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                CompositionLocalProvider(LocalChatAttachments provides attachments) {
                    SentAudio(
                        reference = reference,
                        name = "interview.wav",
                        controller = controller,
                        modifier = modifier,
                    )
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
        onSeek: (Float, Long) -> Unit = { _, _ -> },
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
