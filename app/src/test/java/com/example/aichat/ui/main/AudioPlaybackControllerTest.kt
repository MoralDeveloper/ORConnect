package com.example.aichat.ui.main

import android.net.Uri
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.FlagSet
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.mp3.Mp3Extractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.lang.reflect.Proxy

@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
class AudioPlaybackControllerTest {

    private val context = RuntimeEnvironment.getApplication()
    private val uri = Uri.fromFile(File(context.filesDir, "interview.wav"))

    @Test
    fun audioExtractorsEnableMp3IndexSeeking() {
        val extractor = audioExtractorsFactory()
            .createExtractors(Uri.parse("file:///interview.mp3"), emptyMap())
            .filterIsInstance<Mp3Extractor>()
            .single()
        val flagsField = Mp3Extractor::class.java.getDeclaredField("flags")
        flagsField.isAccessible = true

        val flags = flagsField.getInt(extractor)

        assertTrue(flags and Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING != 0)
    }

    @Test
    fun correctedDurationUsesTheLongestValidValue() {
        assertEquals(120_000L, correctedAudioDuration(90_000L, 120_000L, null))
        assertEquals(90_000L, correctedAudioDuration(90_000L, C.TIME_UNSET, -1L))
        assertNull(correctedAudioDuration(null, C.TIME_UNSET, -1L))
    }

    @Test
    fun correctedDurationPlayerPreservesPositionAndDelegatesSeeking() {
        val fakePlayer = FakePlayer()
        val correctedPlayer = fakePlayer.player.withCorrectedDuration(120_000L)

        assertEquals(120_000L, correctedPlayer.duration)
        assertEquals(120_000L, correctedPlayer.contentDuration)
        fakePlayer.player.seekTo(30_000L)
        assertEquals(30_000L, correctedPlayer.currentPosition)
        correctedPlayer.seekTo(45_000L)
        assertEquals(45_000L, fakePlayer.positionMs)
        correctedPlayer.seekTo(110_000L)
        assertEquals(90_000L, fakePlayer.positionMs)
        assertEquals(90_000L, correctedPlayer.currentPosition)
        assertSame(fakePlayer.player, fakePlayer.player.withCorrectedDuration(60_000L))
    }

    @Test
    fun metadataDurationIsCachedSeparatelyFromPlayerDuration() {
        val controller = controller(mutableListOf())
        controller.cacheDuration("one", 90_000L)
        controller.cacheMetadataDuration("one", 120_000L)

        controller.cacheDuration("one", 80_000L)

        assertEquals(80_000L, controller.durationFor("one"))
        assertEquals(120_000L, controller.metadataDurationFor("one"))
        controller.release()
        assertNull(controller.metadataDurationFor("one"))
    }

    @Test
    fun startingAnotherAudioReleasesThePreviousPlayer() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)

        controller.toggle("one", uri, "audio/wav")
        val first = players.single()
        controller.toggle("two", uri, "audio/mpeg")
        val second = players[1]

        assertTrue(first.released)
        assertTrue(second.playWhenReady)
        assertEquals("two", controller.activeReference)
        assertNull(controller.playerFor("one"))
        assertSame(second.player, controller.playerFor("two"))
    }

    @Test
    fun pauseAndToggleResumeTheSamePlayer() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        val player = players.single()

        controller.pause()
        assertFalse(player.playWhenReady)

        controller.toggle("one", uri, "audio/wav")
        assertTrue(player.playWhenReady)
        assertEquals(1, players.size)
    }

    @Test
    fun endedAudioReplaysWithOneTap() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        val player = players.single()
        player.end()

        controller.toggle("one", uri, "audio/wav")

        assertEquals(0L, player.positionMs)
        assertTrue(player.playWhenReady)
        assertEquals(Player.STATE_READY, player.playbackState)
    }

    @Test
    fun switchingBackRestoresTheSavedPosition() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        controller.seekTo("one", 30_000L)
        controller.toggle("two", uri, "audio/mpeg")

        controller.toggle("one", uri, "audio/wav")

        assertEquals(30_000L, players[2].positionMs)
        assertEquals(90_000L, controller.durationFor("one"))
    }

    @Test
    fun restoringBeyondPlayerDurationClampsToTheActualPosition() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)

        controller.restore(AudioPlaybackSnapshot("one", 110_000L, false), uri, "audio/mpeg")

        assertEquals(90_000L, players.single().positionMs)
        assertEquals(90_000L, controller.positionFor("one"))
    }

    @Test
    fun seekingIsLimitedToTheDuration() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")

        controller.seekTo("one", Long.MAX_VALUE)

        assertEquals(90_000L, players.single().positionMs)
    }

    @Test
    fun removingTheActiveAttachmentStopsAndReleasesIt() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")

        controller.retain(emptySet())

        assertTrue(players.single().released)
        assertNull(controller.activeReference)
        assertNull(controller.playerFor("one"))
    }

    @Test
    fun aPlayerCreationFailureCanBeRetried() {
        val players = mutableListOf<FakePlayer>()
        var attempts = 0
        val controller = AudioPlaybackController(context) {
            if (attempts++ == 0) throw IllegalStateException("No player")
            FakePlayer().also(players::add).player
        }

        controller.toggle("one", uri, "audio/wav")
        assertTrue(controller.hasError("one"))
        assertNull(controller.playerFor("one"))

        controller.toggle("one", uri, "audio/wav")
        assertFalse(controller.hasError("one"))
        assertNotNull(controller.playerFor("one"))
        assertEquals(2, attempts)
    }

    @Test
    fun aPlayingSnapshotRestoresItsPositionAndPlaybackState() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        controller.seekTo("one", 30_000L)

        val snapshot = controller.snapshot()!!
        val restoredPlayers = mutableListOf<FakePlayer>()
        controller(restoredPlayers).restore(snapshot, uri, "audio/wav")

        assertEquals(30_000L, restoredPlayers.single().positionMs)
        assertTrue(restoredPlayers.single().playWhenReady)
    }

    @Test
    fun aPausedSnapshotRemainsPausedAfterRestoration() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        controller.seekTo("one", 30_000L)
        controller.pause()

        val snapshot = controller.snapshot()!!
        val restoredPlayers = mutableListOf<FakePlayer>()
        controller(restoredPlayers).restore(snapshot, uri, "audio/wav")

        assertEquals(30_000L, restoredPlayers.single().positionMs)
        assertFalse(restoredPlayers.single().playWhenReady)
    }

    private fun controller(players: MutableList<FakePlayer>) = AudioPlaybackController(context) {
        FakePlayer().also(players::add).player
    }

    internal class FakePlayer {
        var positionMs = 0L
        var durationMs = 90_000L
        var playWhenReady = false
        var released = false
        var mediaItem: MediaItem? = null
        var playbackState = Player.STATE_READY
            private set
        private val listeners = mutableListOf<Player.Listener>()

        private val commands = Player.Commands.Builder()
            .addAll(
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                Player.COMMAND_GET_TIMELINE,
                Player.COMMAND_SEEK_TO_MEDIA_ITEM,
            )
            .build()

        val player: Player = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
        ) { proxy, method, args ->
            when (method.name) {
                "addListener" -> {
                    listeners += args[0] as Player.Listener
                    null
                }
                "removeListener" -> {
                    listeners -= args[0] as Player.Listener
                    null
                }
                "setMediaItem" -> {
                    mediaItem = args[0] as MediaItem
                    null
                }
                "seekTo" -> {
                    positionMs = (args[0] as Long).coerceIn(0L, durationMs)
                    if (playbackState == Player.STATE_ENDED) playbackState = Player.STATE_READY
                    dispatch(
                        Player.EVENT_POSITION_DISCONTINUITY,
                        Player.EVENT_PLAYBACK_STATE_CHANGED,
                        Player.EVENT_IS_PLAYING_CHANGED,
                    )
                    null
                }
                "prepare" -> {
                    dispatch(Player.EVENT_PLAYBACK_STATE_CHANGED)
                    null
                }
                "play" -> {
                    playWhenReady = true
                    dispatch(Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_IS_PLAYING_CHANGED)
                    null
                }
                "pause" -> {
                    playWhenReady = false
                    dispatch(Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_IS_PLAYING_CHANGED)
                    null
                }
                "getPlayWhenReady" -> playWhenReady
                "isPlaying" -> playWhenReady && playbackState == Player.STATE_READY
                "getCurrentPosition" -> positionMs
                "getBufferedPosition" -> positionMs
                "getDuration" -> durationMs
                "getPlaybackState" -> playbackState
                "getPlaybackSuppressionReason" -> Player.PLAYBACK_SUPPRESSION_REASON_NONE
                "getPlaybackParameters" -> PlaybackParameters.DEFAULT
                "getCurrentMediaItem" -> mediaItem
                "getCurrentTimeline" -> Timeline.EMPTY
                "getAvailableCommands" -> commands
                "isCommandAvailable" -> true
                "getApplicationLooper" -> Looper.getMainLooper()
                "release" -> {
                    released = true
                    playWhenReady = false
                    null
                }
                "equals" -> proxy === args[0]
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "FakePlayer"
                else -> throw UnsupportedOperationException(method.name)
            }
        } as Player

        fun end() {
            positionMs = durationMs
            playbackState = Player.STATE_ENDED
            dispatch(Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_IS_PLAYING_CHANGED)
        }

        fun buffer() {
            playbackState = Player.STATE_BUFFERING
            dispatch(Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_IS_PLAYING_CHANGED)
        }

        fun ready() {
            playbackState = Player.STATE_READY
            dispatch(Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_IS_PLAYING_CHANGED)
        }

        private fun dispatch(vararg events: Int) {
            val playerEvents = Player.Events(FlagSet.Builder().addAll(*events).build())
            listeners.toList().forEach { listener ->
                listener.onEvents(player, playerEvents)
                if (Player.EVENT_PLAYBACK_STATE_CHANGED in events) {
                    listener.onPlaybackStateChanged(playbackState)
                }
            }
        }
    }
}
