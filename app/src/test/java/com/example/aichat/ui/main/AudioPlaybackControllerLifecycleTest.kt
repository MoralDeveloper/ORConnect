package com.example.aichat.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AudioPlaybackControllerLifecycleTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun playingAudioSurvivesActivityRecreation() {
        verifyRestoration(pauseBeforeRecreation = false)
    }

    @Test
    fun pausedAudioSurvivesActivityRecreation() {
        verifyRestoration(pauseBeforeRecreation = true)
    }

    @Test
    fun generatedAudioSurvivesActivityRecreation() {
        verifyRestoration(pauseBeforeRecreation = false, generated = true)
    }

    private fun verifyRestoration(pauseBeforeRecreation: Boolean, generated: Boolean = false) {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val uri = attachments.playableUri(reference)!!
        val messages = if (generated) {
            listOf(ChatMessage(ChatRole.ASSISTANT, "", generatedAudios = listOf(reference)))
        } else {
            listOf(
                ChatMessage(ChatRole.USER, "Audio", audios = listOf(reference), audioNames = listOf("one.wav")),
            )
        }
        val players = mutableListOf<AudioPlaybackControllerTest.FakePlayer>()
        lateinit var controller: AudioPlaybackController
        fun setAudioContent() {
            composeTestRule.setContent {
                CompositionLocalProvider(LocalChatAttachments provides attachments) {
                    controller = rememberAudioPlaybackController(messages) {
                        AudioPlaybackControllerTest.FakePlayer().also(players::add).player
                    }
                }
            }
        }
        setAudioContent()
        composeTestRule.runOnIdle {
            controller.toggle(reference, uri, "audio/wav")
            controller.seekTo(reference, 30_000L)
            if (pauseBeforeRecreation) controller.pause()
        }

        val firstActivity = composeTestRule.activity
        val firstController = controller
        composeTestRule.runOnIdle { firstActivity.recreate() }
        composeTestRule.waitForIdle()
        setAudioContent()
        composeTestRule.waitForIdle()

        assertNotSame(firstActivity, composeTestRule.activity)
        assertNotSame(firstController, controller)
        assertEquals(2, players.size)
        assertEquals(30_000L, players.last().positionMs)
        assertEquals(!pauseBeforeRecreation, players.last().playWhenReady)
    }
}
