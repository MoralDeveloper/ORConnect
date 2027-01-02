package com.example.aichat.ui.main

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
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
        verifyConfigurationSurvival(pauseBeforeRecreation = false)
    }

    @Test
    fun pausedAudioSurvivesActivityRecreation() {
        verifyConfigurationSurvival(pauseBeforeRecreation = true)
    }

    @Test
    fun generatedAudioSurvivesActivityRecreation() {
        verifyConfigurationSurvival(pauseBeforeRecreation = false, generated = true)
    }

    @Test
    fun nonConfigurationStopPausesThroughProductionLifecycleWiring() {
        val fixture = audioFixture()
        val factory = FakePlayerFactory()
        val handle = SavedStateHandle()
        val playback = playbackViewModel(handle, factory)
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                TestMainContent(listOf(fixture.message), fixture.attachments, playback)
            }
        }

        composeTestRule.runOnIdle {
            playback.controller.toggle(fixture.reference, fixture.uri, "audio/wav")
            playback.controller.seekTo(fixture.reference, 30_000L)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        composeTestRule.waitForIdle()

        val player = factory.players.single()
        assertFalse(player.playWhenReady)
        assertFalse(player.released)
        assertEquals(30_000L, player.positionMs)
        assertEquals(1, factory.countingPlayers.single().prepareCount)
        assertEquals(fixture.reference, playback.controller.activeReference)

        playback.controller.release()
        val restoredFactory = FakePlayerFactory()
        val restored = playbackViewModel(handle, restoredFactory)
        restored.sync(CHAT_ID, listOf(fixture.message), fixture.attachments)

        assertEquals(1, restoredFactory.players.size)
        assertEquals(30_000L, restoredFactory.players.single().positionMs)
        assertFalse(restoredFactory.players.single().playWhenReady)
        restored.controller.release()
    }

    @Test
    fun savedStateHandleRestoresActualPositionAndPlayStateIntoNewViewModel() {
        val fixture = audioFixture()
        val handle = SavedStateHandle()
        val originalFactory = FakePlayerFactory()
        val original = playbackViewModel(handle, originalFactory)
        original.sync(CHAT_ID, listOf(fixture.message), fixture.attachments)
        original.controller.toggle(fixture.reference, fixture.uri, "audio/wav")
        originalFactory.players.single().positionMs = 42_000L

        original.saveSnapshot()
        original.controller.release()

        val restoredFactory = FakePlayerFactory()
        val restored = playbackViewModel(handle, restoredFactory)
        restored.sync(CHAT_ID, listOf(fixture.message), fixture.attachments)

        assertNotSame(original, restored)
        assertNotSame(original.controller, restored.controller)
        assertEquals(1, restoredFactory.players.size)
        assertEquals(42_000L, restoredFactory.players.single().positionMs)
        assertTrue(restoredFactory.players.single().playWhenReady)
        assertEquals(1, restoredFactory.countingPlayers.single().prepareCount)
        assertEquals(fixture.reference, restored.controller.activeReference)
        restored.controller.release()
    }

    @Test
    fun savedStateHandleRestoresSharedInterpolatedAnchorInsteadOfStalePlayerPosition() {
        val fixture = audioFixture()
        val handle = SavedStateHandle()
        var nowMs = 0L
        val originalFactory = FakePlayerFactory()
        val originalController = AudioPlaybackController(
            context,
            playerFactory = originalFactory,
            clock = { nowMs },
        )
        val original = AudioPlaybackViewModel(originalController, handle)
        original.sync(CHAT_ID, listOf(fixture.message), fixture.attachments)
        original.controller.toggle(fixture.reference, fixture.uri, "audio/wav")
        originalFactory.players.single().updatePosition(10_000L)

        nowMs = 100L
        original.saveSnapshot()

        assertEquals(10_100L, original.controller.positionFor(fixture.reference))
        original.controller.release()

        val restoredFactory = FakePlayerFactory()
        val restoredController = AudioPlaybackController(
            context,
            playerFactory = restoredFactory,
            clock = { nowMs },
        )
        val restored = AudioPlaybackViewModel(restoredController, handle)
        restored.sync(CHAT_ID, listOf(fixture.message), fixture.attachments)

        val restoredPlayer = restoredFactory.players.single()
        assertEquals(10_100L, restored.controller.positionFor(fixture.reference))
        assertEquals(10_100L, restoredPlayer.positionMs)
        assertTrue(restoredPlayer.playWhenReady)
        assertEquals(fixture.reference, restored.controller.activeReference)
        restored.controller.release()
    }

    @Test
    fun initialEmptyChatSyncDoesNotErasePendingRestoration() {
        val fixture = audioFixture()
        val handle = SavedStateHandle()
        val originalFactory = FakePlayerFactory()
        val original = playbackViewModel(handle, originalFactory)
        original.sync(CHAT_ID, listOf(fixture.message), fixture.attachments)
        original.controller.toggle(fixture.reference, fixture.uri, "audio/wav")
        originalFactory.players.single().positionMs = 42_000L
        original.saveSnapshot()
        original.controller.release()

        val restoredFactory = FakePlayerFactory()
        val restored = playbackViewModel(handle, restoredFactory)
        restored.sync(null, emptyList(), fixture.attachments)
        restored.saveSnapshot()
        restored.sync(CHAT_ID, emptyList(), fixture.attachments)
        restored.saveSnapshot()
        restored.sync(null, listOf(fixture.message), fixture.attachments)

        assertEquals(0, restoredFactory.players.size)

        restored.sync(CHAT_ID, listOf(fixture.message), fixture.attachments)

        assertEquals(1, restoredFactory.players.size)
        assertEquals(42_000L, restoredFactory.players.single().positionMs)
        assertTrue(restoredFactory.players.single().playWhenReady)
        assertEquals(fixture.reference, restored.controller.activeReference)
        restored.controller.release()
    }

    @Test
    fun removedAndReaddedAudioDoesNotRestoreAStaleLifecycleSnapshot() {
        val fixture = audioFixture()
        val handle = SavedStateHandle()
        val factory = FakePlayerFactory()
        val playback = playbackViewModel(handle, factory)
        playback.sync(CHAT_ID, listOf(fixture.message), fixture.attachments)
        playback.controller.toggle(fixture.reference, fixture.uri, "audio/wav")
        playback.controller.seekTo(fixture.reference, 30_000L)
        playback.controller.pause()
        playback.saveSnapshot()

        playback.sync(CHAT_ID, emptyList(), fixture.attachments)
        assertNull(playback.controller.activeReference)
        playback.sync(CHAT_ID, listOf(fixture.message), fixture.attachments)

        assertNull(playback.controller.activeReference)
        assertEquals(1, factory.players.size)

        val restoredFactory = FakePlayerFactory()
        val restored = playbackViewModel(handle, restoredFactory)
        restored.sync(CHAT_ID, listOf(fixture.message), fixture.attachments)

        assertNull(restored.controller.activeReference)
        assertEquals(0, restoredFactory.players.size)
        playback.controller.release()
        restored.controller.release()
    }

    @Test
    fun messageUpdateWhilePausedPreservesPlaybackForRestoration() {
        val fixture = audioFixture()
        val updatedMessages = listOf(
            fixture.message,
            ChatMessage(ChatRole.ASSISTANT, "Updated"),
        )
        val handle = SavedStateHandle()
        val originalFactory = FakePlayerFactory()
        val original = playbackViewModel(handle, originalFactory)
        original.sync(CHAT_ID, listOf(fixture.message), fixture.attachments)
        original.controller.toggle(fixture.reference, fixture.uri, "audio/wav")
        originalFactory.players.single().positionMs = 30_000L
        original.controller.pause()
        original.saveSnapshot()

        original.sync(CHAT_ID, updatedMessages, fixture.attachments)
        original.controller.release()

        val restoredFactory = FakePlayerFactory()
        val restored = playbackViewModel(handle, restoredFactory)
        restored.sync(CHAT_ID, updatedMessages, fixture.attachments)

        assertEquals(1, restoredFactory.players.size)
        assertEquals(30_000L, restoredFactory.players.single().positionMs)
        assertFalse(restoredFactory.players.single().playWhenReady)
        assertEquals(fixture.reference, restored.controller.activeReference)
        restored.controller.release()
    }

    private fun verifyConfigurationSurvival(pauseBeforeRecreation: Boolean, generated: Boolean = false) {
        val fixture = audioFixture(generated)
        val messages = listOf(fixture.message)
        val factory = FakePlayerFactory()
        lateinit var playback: AudioPlaybackViewModel

        fun setAudioContent() {
            composeTestRule.setContent {
                val current = viewModel<AudioPlaybackViewModel>(key = VIEW_MODEL_KEY) {
                    AudioPlaybackViewModel(context, createSavedStateHandle(), factory)
                }
                playback = current
                TestMainContent(messages, fixture.attachments, current)
            }
        }

        setAudioContent()
        composeTestRule.runOnIdle {
            playback.controller.toggle(fixture.reference, fixture.uri, "audio/wav")
            playback.controller.seekTo(fixture.reference, 30_000L)
            if (pauseBeforeRecreation) playback.controller.pause()
        }
        composeTestRule.waitForIdle()

        val firstActivity = composeTestRule.activity
        val firstViewModel = playback
        val firstController = playback.controller
        val firstPlayer = firstController.player
        assertEquals(1, factory.players.size)
        assertEquals(1, factory.countingPlayers.single().prepareCount)

        composeTestRule.runOnIdle { firstActivity.recreate() }
        composeTestRule.waitForIdle()
        setAudioContent()
        composeTestRule.waitForIdle()

        assertNotSame(firstActivity, composeTestRule.activity)
        assertSame(firstViewModel, playback)
        assertSame(firstController, playback.controller)
        assertSame(firstPlayer, playback.controller.player)
        assertEquals(1, factory.players.size)
        assertEquals(1, factory.countingPlayers.single().prepareCount)
        assertFalse(factory.players.single().released)
        assertEquals(30_000L, factory.players.single().positionMs)
        assertEquals(fixture.reference, playback.controller.activeReference)
        if (pauseBeforeRecreation) {
            assertFalse(factory.players.single().playWhenReady)
        } else {
            assertTrue(factory.players.single().playWhenReady)
        }
    }

    @Composable
    private fun TestMainContent(
        messages: List<ChatMessage>,
        attachments: ChatAttachments,
        playback: AudioPlaybackViewModel,
    ) {
        CompositionLocalProvider(LocalChatAttachments provides attachments) {
            AIChatTheme {
                MainContent(
                    uiState = MainUiState(currentChatId = CHAT_ID, messages = messages),
                    onInputChange = {},
                    onSend = {},
                    onAddModelOpenChange = {},
                    onModelMenuOpenChange = {},
                    onModelRemove = {},
                    onChatsOpenChange = {},
                    onNewChat = {},
                    onOpenSettings = {},
                    audioPlayback = playback,
                )
            }
        }
    }

    private fun playbackViewModel(
        handle: SavedStateHandle,
        factory: FakePlayerFactory,
    ) = AudioPlaybackViewModel(context, handle, factory)

    private fun audioFixture(generated: Boolean = false): AudioFixture {
        val attachments = ChatAttachments(context.filesDir)
        val reference = attachments.save("audio/wav", byteArrayOf(1, 2, 3))
        val message = if (generated) {
            ChatMessage(ChatRole.ASSISTANT, "", generatedAudios = listOf(reference))
        } else {
            ChatMessage(
                ChatRole.USER,
                "Audio",
                audios = listOf(reference),
                audioNames = listOf("one.wav"),
            )
        }
        return AudioFixture(
            attachments = attachments,
            reference = reference,
            uri = attachments.playableUri(reference)!!,
            message = message,
        )
    }

    private data class AudioFixture(
        val attachments: ChatAttachments,
        val reference: String,
        val uri: Uri,
        val message: ChatMessage,
    )

    private class FakePlayerFactory : (Context) -> Player {
        val players = mutableListOf<AudioPlaybackControllerTest.FakePlayer>()
        val countingPlayers = mutableListOf<PrepareCountingPlayer>()

        override fun invoke(context: Context): Player {
            val player = AudioPlaybackControllerTest.FakePlayer()
            val countingPlayer = PrepareCountingPlayer(player)
            players += player
            countingPlayers += countingPlayer
            return countingPlayer
        }
    }

    private class PrepareCountingPlayer(
        private val fakePlayer: AudioPlaybackControllerTest.FakePlayer,
    ) : Player by fakePlayer.player {
        var prepareCount = 0
            private set

        override fun prepare() {
            prepareCount++
            fakePlayer.player.prepare()
        }

        override fun addListener(listener: Player.Listener) {
            fakePlayer.player.addListener(object : Player.Listener {
                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) {
                    listener.onPositionDiscontinuity(oldPosition, newPosition, reason)
                }

                override fun onEvents(player: Player, events: Player.Events) {
                    listener.onEvents(this@PrepareCountingPlayer, events)
                }

                override fun onPlayerError(error: PlaybackException) {
                    listener.onPlayerError(error)
                }
            })
        }
    }

    private companion object {
        const val CHAT_ID = "chat"
        const val VIEW_MODEL_KEY = "audio-playback-test"
    }
}
