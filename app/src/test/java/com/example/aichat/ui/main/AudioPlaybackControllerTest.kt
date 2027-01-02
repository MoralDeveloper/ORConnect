package com.example.aichat.ui.main

import android.net.Uri
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.FlagSet
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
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
    fun audioPlayerUsesSpeechMediaAttributes() {
        val player = createAudioPlayer(context)
        try {
            assertEquals(C.USAGE_MEDIA, player.audioAttributes.usage)
            assertEquals(C.AUDIO_CONTENT_TYPE_SPEECH, player.audioAttributes.contentType)
        } finally {
            player.release()
        }
    }

    @Test
    fun correctedDurationUsesTheLongestValidValue() {
        assertEquals(150_000L, correctedAudioDuration(90_000L, 120_000L, 150_000L))
        assertEquals(120_000L, correctedAudioDuration(120_000L, 90_000L, 60_000L))
        assertEquals(150_000L, correctedAudioDuration(C.TIME_UNSET, 120_000L, 150_000L))
        assertEquals(150_000L, correctedAudioDuration(0L, -1L, 150_000L))
        assertEquals(90_000L, correctedAudioDuration(90_000L, C.TIME_UNSET, -1L))
        assertNull(correctedAudioDuration(null, C.TIME_UNSET, 0L, -1L))
    }

    @Test
    fun positionClockInterpolatesWithoutDurationAndFreezesWhenNotRendering() {
        var nowMs = 1_000L
        val clock = AudioPositionClock(10_000L, 2f) { nowMs }
        clock.reset(10_000L, timestampMs = nowMs, playbackSpeed = 2f, isRendering = true)

        nowMs += 100L
        assertEquals(10_200L, clock.positionAt())

        clock.reset(clock.positionAt(), timestampMs = nowMs, isRendering = false)
        nowMs += 100L
        assertEquals(10_200L, clock.positionAt())
        assertEquals(90_150L, interpolateAudioPosition(89_950L, 100L, 2f))
    }

    @Test
    fun controllerInterpolatesBetweenRawSamplesAtPlaybackSpeed() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            var nowMs = 0L
            val player = FakePlayer().apply { playbackParameters = PlaybackParameters(2f) }
            val controller = controller(player, scope) { nowMs }
            controller.toggle("one", uri, "audio/wav")
            player.updatePosition(1_000L)

            nowMs = 100L
            advanceTimeBy(16L)
            runCurrent()
            assertEquals(1_200L, controller.trackState("one").value.positionMs)
            assertEquals(1_000L, controller.trackState("one").value.sampledPositionMs)

            nowMs = 200L
            advanceTimeBy(16L)
            runCurrent()
            assertEquals(1_400L, controller.trackState("one").value.positionMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun bufferingFreezesTheSharedAnchorInsteadOfReturningToAStaleRawSample() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            var nowMs = 0L
            val player = FakePlayer()
            val controller = controller(player, scope) { nowMs }
            controller.toggle("one", uri, "audio/wav")
            player.updatePosition(10_000L)
            nowMs = 100L
            advanceTimeBy(16L)
            runCurrent()
            assertEquals(10_100L, controller.trackState("one").value.positionMs)

            player.buffer()
            val buffering = controller.trackState("one").value
            assertEquals(AudioStatus.BUFFERING, buffering.status)
            assertEquals(10_100L, buffering.positionMs)
            assertEquals(10_000L, buffering.sampledPositionMs)

            nowMs = 500L
            advanceTimeBy(16L)
            runCurrent()
            assertEquals(10_100L, controller.trackState("one").value.positionMs)

            player.positionMs = 10_050L
            player.ready()
            assertEquals(10_100L, controller.trackState("one").value.positionMs)
            nowMs = 600L
            advanceTimeBy(16L)
            runCurrent()
            assertEquals(10_200L, controller.trackState("one").value.positionMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun metadataArrivingMidPlayChangesDurationWithoutReanchoringPosition() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            var nowMs = 0L
            val player = FakePlayer()
            val controller = controller(player, scope) { nowMs }
            controller.toggle("one", uri, "audio/mpeg")
            player.updatePosition(10_000L)
            nowMs = 100L
            advanceTimeBy(16L)
            runCurrent()
            assertEquals(10_100L, controller.trackState("one").value.positionMs)

            controller.cacheMetadataDuration("one", 120_000L)
            val updated = controller.trackState("one").value
            assertEquals(10_100L, updated.positionMs)
            assertEquals(10_000L, updated.sampledPositionMs)
            assertEquals(120_000L, updated.durationMs)

            nowMs = 200L
            advanceTimeBy(16L)
            runCurrent()
            assertEquals(10_200L, controller.trackState("one").value.positionMs)
            assertEquals(120_000L, controller.trackState("one").value.durationMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun allWrongDurationsExpandToRawPositionWithoutClampingInterpolation() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            var nowMs = 0L
            val player = FakePlayer().apply { durationMs = 90_000L }
            val controller = controller(player, scope) { nowMs }
            controller.toggle("one", uri, "audio/mpeg")
            controller.cacheDuration("one", 80_000L)
            controller.cacheMetadataDuration("one", 70_000L)
            player.updatePosition(100_000L)
            assertEquals(100_000L, controller.trackState("one").value.durationMs)

            nowMs = 100L
            advanceTimeBy(16L)
            runCurrent()
            val state = controller.trackState("one").value
            assertEquals(AudioStatus.PLAYING, state.status)
            assertEquals(100_000L, state.sampledPositionMs)
            assertEquals(100_100L, state.positionMs)
            assertEquals(100_000L, state.durationMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun pauseAndResumeSeekToTheSharedInterpolatedAnchor() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            var nowMs = 0L
            val player = FakePlayer()
            val controller = controller(player, scope) { nowMs }
            controller.toggle("one", uri, "audio/wav")
            player.updatePosition(10_000L)
            nowMs = 100L
            advanceTimeBy(16L)
            runCurrent()

            controller.pause()
            assertEquals(10_100L, controller.positionFor("one"))
            assertEquals(10_000L, player.positionMs)

            controller.toggle("one", uri, "audio/wav")
            assertTrue(player.playWhenReady)
            assertEquals(10_100L, player.positionMs)
            assertEquals(10_100L, controller.positionFor("one"))

            nowMs = 200L
            advanceTimeBy(16L)
            runCurrent()
            assertEquals(10_200L, controller.positionFor("one"))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun switchingBackRestoresAPausedTracksSharedAnchor() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            var nowMs = 0L
            val player = FakePlayer()
            val controller = controller(player, scope) { nowMs }
            controller.toggle("one", uri, "audio/wav")
            player.updatePosition(10_000L)
            nowMs = 100L
            advanceTimeBy(16L)
            runCurrent()
            controller.pause()

            controller.toggle("two", uri, "audio/mpeg")
            nowMs = 200L
            advanceTimeBy(16L)
            runCurrent()
            assertEquals(10_100L, controller.trackState("one").value.positionMs)
            assertEquals(10_000L, controller.trackState("one").value.sampledPositionMs)

            controller.toggle("one", uri, "audio/wav")
            assertEquals(10_100L, player.positionMs)
            assertEquals(10_100L, controller.positionFor("one"))
        } finally {
            scope.cancel()
        }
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
    fun startingAnotherAudioReusesTheSamePlayer() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)

        controller.toggle("one", uri, "audio/wav")
        val first = players.single()
        controller.toggle("two", uri, "audio/mpeg")

        assertEquals(1, players.size)
        assertFalse(first.released)
        assertTrue(first.playWhenReady)
        assertEquals("two", controller.activeReference)
        assertNull(controller.playerFor("one"))
        assertSame(first.player, controller.playerFor("two"))
        assertEquals("audio/mpeg", first.mediaItem?.localConfiguration?.mimeType)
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
    fun endedAudioReplaysAfterSwitchingAwayAndBack() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        players.single().end()
        controller.toggle("two", uri, "audio/wav")

        controller.toggle("one", uri, "audio/wav")

        assertEquals(0L, players.single().positionMs)
        assertTrue(players.single().playWhenReady)
    }

    @Test
    fun endingEarlyCachesActualPositiveDurationAcrossSwitches() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        players.single().end(positionMs = 60_000L)

        controller.toggle("two", uri, "audio/wav")

        assertEquals(60_000L, controller.durationFor("one"))
    }

    @Test
    fun endingAtZeroDoesNotOverwriteKnownDuration() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        players.single().end(positionMs = 0L)

        controller.toggle("two", uri, "audio/wav")

        assertEquals(90_000L, controller.durationFor("one"))
    }

    @Test
    fun switchingBackRestoresTheSavedPosition() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        controller.seekTo("one", 30_000L)
        controller.toggle("two", uri, "audio/mpeg")

        controller.toggle("one", uri, "audio/wav")

        assertEquals(30_000L, players.single().positionMs)
        assertEquals(90_000L, controller.durationFor("one"))
    }

    @Test
    fun mediaItemResetEventsDoNotOverwriteRestoredPosition() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        controller.seekTo("one", 30_000L)
        controller.toggle("two", uri, "audio/mpeg")
        val player = players.single()
        var positionDuringReset: Long? = null
        player.resetPositionOnSetMediaItem = true
        player.onMediaItemReset = {
            positionDuringReset = controller.positionFor("one")
        }

        controller.toggle("one", uri, "audio/wav")

        assertEquals(1, players.size)
        assertEquals(30_000L, positionDuringReset)
        assertEquals(30_000L, player.positionMs)
        assertEquals(30_000L, controller.positionFor("one"))
    }

    @Test
    fun restoringBeyondEstimatedDurationPreservesTheSnapshotAnchor() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)

        controller.restore(AudioPlaybackSnapshot("one", 110_000L, false), uri, "audio/mpeg")

        assertEquals(90_000L, players.single().positionMs)
        assertEquals(110_000L, controller.positionFor("one"))
        assertEquals(90_000L, controller.trackState("one").value.sampledPositionMs)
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
    fun seekingFallsBackToMetadataWhenPlayerAndCacheAreUnknown() {
        val player = FakePlayer().apply { durationMs = C.TIME_UNSET }
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        controller.cacheMetadataDuration("one", 120_000L)
        player.delaySeeks = true

        controller.seekTo("one", 110_000L)

        assertEquals(110_000L, player.pendingSeekPositionMs)
        assertEquals(110_000L, controller.positionFor("one"))
        assertEquals(0L, controller.snapshot()!!.positionMs)
    }

    @Test
    fun pendingSeekDoesNotReplaceActualSnapshotOrRestorePosition() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        val player = players.single()
        player.delaySeeks = true

        controller.seekTo("one", 45_000L)

        assertEquals(0L, player.positionMs)
        assertEquals(45_000L, controller.positionFor("one"))
        assertEquals(0L, controller.snapshot()!!.positionMs)
        controller.toggle("two", uri, "audio/wav")
        controller.toggle("one", uri, "audio/wav")
        assertEquals(1, players.size)
        assertEquals(0L, player.positionMs)
    }

    @Test
    fun acknowledgedSeekCachesActualPosition() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")
        val player = players.single()
        player.delaySeeks = true
        controller.seekTo("one", 45_000L)

        player.acknowledgeSeek(40_000L)

        assertEquals(40_000L, controller.positionFor("one"))
        assertEquals(40_000L, controller.trackState("one").value.sampledPositionMs)
        assertFalse(controller.trackState("one").value.isSeekPending)
        assertEquals(40_000L, controller.snapshot()!!.positionMs)
    }

    @Test
    fun playerErrorClearsPendingSeekAndPersistsActualPosition() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        player.delaySeeks = true
        controller.seekTo("one", 45_000L)

        player.fail()

        assertEquals(AudioStatus.ERROR, controller.trackState("one").value.status)
        assertEquals(0L, controller.positionFor("one"))
        assertEquals(0L, controller.snapshot()!!.positionMs)
    }

    @Test
    fun seekWithoutDiscontinuityTimesOutAndRestoresActualPosition() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            val player = FakePlayer()
            val controller = AudioPlaybackController(
                context,
                playerFactory = { player.player },
                scope = scope,
            )
            controller.toggle("one", uri, "audio/wav")
            player.positionMs = 10_000L
            player.delaySeeks = true
            controller.seekTo("one", 45_000L)
            assertEquals(45_000L, controller.positionFor("one"))

            advanceTimeBy(1_499L)
            runCurrent()
            assertEquals(45_000L, controller.positionFor("one"))
            advanceTimeBy(1L)
            runCurrent()

            assertEquals(10_000L, controller.positionFor("one"))
            assertEquals(10_000L, controller.snapshot()!!.positionMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun durationAndSeekUseTheSameReconciledMetadataDuration() {
        val player = FakePlayer().apply { durationMs = 96_000L }
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/mpeg")
        controller.cacheMetadataDuration("one", 120_000L)

        val reconciled = controller.trackState("one").value
        assertEquals(120_000L, reconciled.durationMs)
        player.updatePosition(96_000L)
        assertEquals(96_000L, controller.trackState("one").value.positionMs)
        assertEquals(120_000L, controller.trackState("one").value.durationMs)

        player.updatePosition(100_000L)
        val expanded = controller.trackState("one").value
        assertEquals(100_000L, expanded.positionMs)
        assertEquals(120_000L, expanded.durationMs)
        player.delaySeeks = true
        controller.seekTo("one", 110_000L)
        assertEquals(110_000L, player.pendingSeekPositionMs)
        assertEquals(110_000L, controller.positionFor("one"))
    }

    @Test
    fun progressTickerExpandsAnUnderestimatedDurationWithoutClampingPosition() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            val player = FakePlayer()
            val controller = AudioPlaybackController(
                context,
                playerFactory = { player.player },
                scope = scope,
            )
            controller.toggle("one", uri, "audio/wav")
            player.positionMs = 100_000L

            advanceTimeBy(50L)
            runCurrent()

            val state = controller.trackState("one").value
            assertEquals(AudioStatus.PLAYING, state.status)
            assertEquals(100_000L, state.positionMs)
            assertEquals(100_000L, state.durationMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun progressTickerSupportsReducedSamplingInterval() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            val player = FakePlayer()
            val controller = AudioPlaybackController(
                context,
                playerFactory = { player.player },
                scope = scope,
                progressIntervalMs = 150L,
            )
            controller.toggle("one", uri, "audio/wav")
            runCurrent()
            player.positionMs = 1_000L

            advanceTimeBy(50L)
            runCurrent()
            assertEquals(0L, controller.trackState("one").value.sampledPositionMs)

            advanceTimeBy(100L)
            runCurrent()
            assertEquals(1_000L, controller.trackState("one").value.sampledPositionMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun metadataLoadingIsDeduplicated() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            var reads = 0
            val controller = AudioPlaybackController(
                context = context,
                playerFactory = { FakePlayer().player },
                scope = scope,
                metadataDispatcher = StandardTestDispatcher(testScheduler),
                metadataReader = { _, _ ->
                    reads++
                    120_000L
                },
            )

            controller.ensureMetadataLoaded("one", uri)
            controller.ensureMetadataLoaded("one", uri)
            runCurrent()

            assertEquals(1, reads)
            assertEquals(120_000L, controller.metadataDurationFor("one"))
            assertEquals(120_000L, controller.trackState("one").value.durationMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun metadataCompletionAfterRemovalDoesNotBlockReload() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            var reads = 0
            lateinit var controller: AudioPlaybackController
            controller = AudioPlaybackController(
                context = context,
                playerFactory = { FakePlayer().player },
                scope = scope,
                metadataDispatcher = StandardTestDispatcher(testScheduler),
                metadataReader = { _, _ ->
                    reads++
                    if (reads == 1) controller.retain(emptySet())
                    120_000L
                },
            )
            controller.retain(setOf("one"))
            controller.ensureMetadataLoaded("one", uri)
            runCurrent()
            assertNull(controller.metadataDurationFor("one"))

            controller.retain(setOf("one"))
            controller.ensureMetadataLoaded("one", uri)
            runCurrent()

            assertEquals(2, reads)
            assertEquals(120_000L, controller.metadataDurationFor("one"))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun removingTheActiveAttachmentPausesWithoutReleasingThePlayer() {
        val players = mutableListOf<FakePlayer>()
        val controller = controller(players)
        controller.toggle("one", uri, "audio/wav")

        controller.retain(emptySet())

        assertFalse(players.single().released)
        assertFalse(players.single().playWhenReady)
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

    @Test
    fun trackStateSeparatesActualSampleFromPendingDisplayAndSpeed() {
        val player = FakePlayer().apply { playbackParameters = PlaybackParameters(2f) }
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        player.updatePosition(10_000L)
        player.delaySeeks = true

        assertTrue(controller.seekToFraction("one", 0.5f, 90_000L))

        val state = controller.trackState("one").value
        assertEquals(10_000L, state.sampledPositionMs)
        assertEquals(45_000L, state.positionMs)
        assertTrue(state.isSeekPending)
        assertEquals(2f, state.playbackSpeed, 0f)
        assertEquals(10_000L, controller.snapshot()!!.positionMs)
        controller.release()
    }

    @Test
    fun fractionSeekValidatesReferenceDurationFractionAndCommand() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        player.delaySeeks = true

        assertFalse(controller.seekToFraction("missing", 0.5f, 90_000L))
        assertFalse(controller.seekToFraction("one", Float.NaN, 90_000L))
        assertFalse(controller.seekToFraction("one", Float.POSITIVE_INFINITY, 90_000L))
        assertFalse(controller.seekToFraction("one", 0.5f, 80_000L))
        assertNull(player.pendingSeekPositionMs)

        player.setSeekCommandAvailable(false)
        assertFalse(controller.seekToFraction("one", 0.5f, 90_000L))
        assertNull(player.pendingSeekPositionMs)
        player.setSeekCommandAvailable(true)
        player.durationMs = 120_000L
        player.updatePosition(10_000L)

        assertFalse(controller.seekToFraction("one", 0.5f, 90_000L))
        assertTrue(controller.seekToFraction("one", 0.5f, 120_000L))
        assertEquals(60_000L, player.pendingSeekPositionMs)
        controller.release()
    }

    @Test
    fun staleFractionSeekCannotSeekAfterTrackChange() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        controller.toggle("two", uri, "audio/mpeg")
        player.delaySeeks = true

        assertFalse(controller.seekToFraction("one", 0.75f, 90_000L))

        assertEquals("two", controller.activeReference)
        assertNull(player.pendingSeekPositionMs)
        controller.release()
    }

    @Test
    fun unrelatedDiscontinuityDoesNotAcknowledgePendingSeek() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        player.delaySeeks = true
        controller.seekTo("one", 45_000L)

        player.discontinueAt(40_000L, Player.DISCONTINUITY_REASON_INTERNAL)

        val pendingState = controller.trackState("one").value
        assertEquals(45_000L, pendingState.positionMs)
        assertEquals(40_000L, pendingState.sampledPositionMs)
        assertTrue(pendingState.isSeekPending)
        assertEquals(40_000L, controller.snapshot()!!.positionMs)

        player.discontinueAt(40_000L, Player.DISCONTINUITY_REASON_SEEK)

        val acknowledgedState = controller.trackState("one").value
        assertEquals(40_000L, acknowledgedState.positionMs)
        assertFalse(acknowledgedState.isSeekPending)
        controller.release()
    }

    @Test
    fun seekDiscontinuityWaitsUntilActualPositionMovesCloser() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        player.delaySeeks = true
        controller.seekTo("one", 45_000L)

        player.discontinueAt(10_000L, Player.DISCONTINUITY_REASON_SEEK)
        assertEquals(45_000L, controller.positionFor("one"))
        assertTrue(controller.trackState("one").value.isSeekPending)

        player.discontinueAt(40_000L, Player.DISCONTINUITY_REASON_SEEK)
        assertEquals(40_000L, controller.positionFor("one"))
        assertFalse(controller.trackState("one").value.isSeekPending)
        controller.release()
    }

    @Test
    fun unrelatedReadyDiscontinuityDoesNotAcknowledgePendingSeek() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        player.delaySeeks = true
        controller.seekTo("one", 45_000L)

        player.discontinueAt(45_000L, Player.DISCONTINUITY_REASON_INTERNAL, Player.STATE_READY)

        val state = controller.trackState("one").value
        assertTrue(state.isSeekPending)
        assertEquals(45_000L, state.positionMs)
        assertEquals(0L, state.sampledPositionMs)
        assertEquals(0L, controller.snapshot()!!.positionMs)
        controller.release()
    }

    @Test
    fun unattributedDiscontinuityDoesNotAcknowledgePendingSeek() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        player.delaySeeks = true
        controller.seekTo("one", 45_000L)

        player.discontinueWithoutCallbackAt(45_000L, Player.STATE_READY)

        val state = controller.trackState("one").value
        assertTrue(state.isSeekPending)
        assertEquals(45_000L, state.positionMs)
        assertEquals(0L, state.sampledPositionMs)
        assertEquals(0L, controller.snapshot()!!.positionMs)
        controller.release()
    }

    @Test
    fun bufferingPublishesTheLatestActualPlayerSample() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        player.updatePosition(10_000L)
        player.positionMs = 15_000L

        player.buffer()

        val state = controller.trackState("one").value
        assertEquals(AudioStatus.BUFFERING, state.status)
        assertEquals(15_000L, state.sampledPositionMs)
        assertEquals(15_000L, state.positionMs)
        controller.release()
    }

    @Test
    fun trackChangeDiscontinuityClearsPendingSeek() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        player.delaySeeks = true
        controller.seekTo("one", 45_000L)

        player.discontinueAt(40_000L, Player.DISCONTINUITY_REASON_AUTO_TRANSITION)

        assertEquals(40_000L, controller.positionFor("one"))
        assertFalse(controller.trackState("one").value.isSeekPending)
        controller.release()
    }

    @Test
    fun olderSeekTimeoutDoesNotClearNewerSeek() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            val player = FakePlayer()
            val controller = AudioPlaybackController(
                context,
                playerFactory = { player.player },
                scope = scope,
            )
            controller.toggle("one", uri, "audio/wav")
            player.delaySeeks = true
            controller.seekTo("one", 30_000L)
            advanceTimeBy(1_000L)
            controller.seekTo("one", 60_000L)

            advanceTimeBy(500L)
            runCurrent()
            assertEquals(60_000L, controller.positionFor("one"))
            assertTrue(controller.trackState("one").value.isSeekPending)

            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals(0L, controller.positionFor("one"))
            assertFalse(controller.trackState("one").value.isSeekPending)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun maskedSeekTargetIsNotSampledOrSnapshottedUntilReady() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        player.positionMs = 10_000L
        player.maskSeekWhileBuffering = true

        controller.seekTo("one", 45_000L)

        val pendingState = controller.trackState("one").value
        assertEquals(45_000L, pendingState.positionMs)
        assertEquals(10_000L, pendingState.sampledPositionMs)
        assertTrue(pendingState.isSeekPending)
        assertEquals(10_000L, controller.snapshot()!!.positionMs)

        player.completeMaskedSeek()

        val acknowledgedState = controller.trackState("one").value
        assertEquals(45_000L, acknowledgedState.positionMs)
        assertEquals(45_000L, acknowledgedState.sampledPositionMs)
        assertFalse(acknowledgedState.isSeekPending)
        assertEquals(45_000L, controller.snapshot()!!.positionMs)
        controller.release()
    }

    @Test
    fun maskedSeekTimeoutRestoresPreviousActualPosition() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        try {
            val player = FakePlayer()
            val controller = AudioPlaybackController(
                context,
                playerFactory = { player.player },
                scope = scope,
            )
            controller.toggle("one", uri, "audio/wav")
            player.positionMs = 10_000L
            player.maskSeekWhileBuffering = true
            controller.seekTo("one", 45_000L)
            assertTrue(controller.trackState("one").value.isSeekPending)

            advanceTimeBy(1_499L)
            runCurrent()
            assertTrue(controller.trackState("one").value.isSeekPending)
            advanceTimeBy(1L)
            runCurrent()

            val state = controller.trackState("one").value
            assertEquals(10_000L, state.positionMs)
            assertEquals(10_000L, state.sampledPositionMs)
            assertFalse(state.isSeekPending)
            assertEquals(10_000L, controller.snapshot()!!.positionMs)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun seekReasonWithDifferentTrackIdentityClearsPendingSeek() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        player.delaySeeks = true
        controller.seekTo("one", 45_000L)

        player.discontinueTrackAt(10_000L, Player.DISCONTINUITY_REASON_SEEK)

        assertEquals(10_000L, controller.positionFor("one"))
        assertFalse(controller.trackState("one").value.isSeekPending)
        assertEquals(10_000L, controller.snapshot()!!.positionMs)
        controller.release()
    }

    @Test
    fun pausedBufferingSeekKeepsPausedStatus() {
        val player = FakePlayer()
        val controller = AudioPlaybackController(context) { player.player }
        controller.toggle("one", uri, "audio/wav")
        controller.toggle("one", uri, "audio/wav")
        player.positionMs = 10_000L
        player.maskSeekWhileBuffering = true

        controller.seekTo("one", 45_000L)

        assertEquals(AudioStatus.PAUSED, controller.trackState("one").value.status)
        assertTrue(controller.trackState("one").value.isSeekPending)
        controller.release()
    }

    private fun controller(
        player: FakePlayer,
        scope: CoroutineScope,
        clock: () -> Long,
    ) = AudioPlaybackController(
        context,
        scope = scope,
        clock = clock,
        playerFactory = { player.player },
    )

    private fun controller(players: MutableList<FakePlayer>) = AudioPlaybackController(context) {
        FakePlayer().also(players::add).player
    }

    internal class FakePlayer {
        var positionMs = 0L
        var durationMs = 90_000L
        var playWhenReady = false
        var playbackParameters = PlaybackParameters.DEFAULT
        var released = false
        var mediaItem: MediaItem? = null
        var playbackState = Player.STATE_READY
            private set
        var seekCommandAvailable = true
            private set
        var delaySeeks = false
        var maskSeekWhileBuffering = false
        var resetPositionOnSetMediaItem = false
        var onMediaItemReset: () -> Unit = {}
        var pendingSeekPositionMs: Long? = null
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
                    if (resetPositionOnSetMediaItem) {
                        positionMs = 0L
                        dispatch(
                            Player.EVENT_TIMELINE_CHANGED,
                            Player.EVENT_POSITION_DISCONTINUITY,
                        )
                        onMediaItemReset()
                    }
                    null
                }
                "seekTo" -> {
                    pendingSeekPositionMs = args[0] as Long
                    if (maskSeekWhileBuffering) {
                        positionMs = pendingSeekPositionMs!!
                        playbackState = Player.STATE_BUFFERING
                        dispatch(
                            Player.EVENT_POSITION_DISCONTINUITY,
                            Player.EVENT_PLAYBACK_STATE_CHANGED,
                            discontinuityReason = Player.DISCONTINUITY_REASON_SEEK,
                        )
                    } else if (!delaySeeks) {
                        acknowledgeSeek()
                    }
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
                "getPlaybackParameters" -> playbackParameters
                "getCurrentMediaItem" -> mediaItem
                "getCurrentTimeline" -> Timeline.EMPTY
                "getAvailableCommands" -> commands
                "isCommandAvailable" ->
                    if (args[0] == Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM) {
                        seekCommandAvailable
                    } else {
                        true
                    }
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

        fun setSeekCommandAvailable(available: Boolean) {
            seekCommandAvailable = available
            dispatch(Player.EVENT_AVAILABLE_COMMANDS_CHANGED)
        }

        fun setPlaybackSpeed(speed: Float) {
            playbackParameters = PlaybackParameters(speed)
            dispatch(Player.EVENT_PLAYBACK_PARAMETERS_CHANGED)
        }

        fun acknowledgeSeek(positionMs: Long? = null) {
            val requestedPosition = pendingSeekPositionMs ?: return
            pendingSeekPositionMs = null
            this.positionMs = (positionMs ?: requestedPosition).coerceAtLeast(0L).let {
                if (durationMs >= 0L) it.coerceAtMost(durationMs) else it
            }
            if (playbackState == Player.STATE_ENDED) playbackState = Player.STATE_READY
            dispatch(
                Player.EVENT_POSITION_DISCONTINUITY,
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_IS_PLAYING_CHANGED,
                discontinuityReason = Player.DISCONTINUITY_REASON_SEEK,
            )
        }

        fun completeMaskedSeek() {
            pendingSeekPositionMs = null
            playbackState = Player.STATE_READY
            dispatch(Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_IS_PLAYING_CHANGED)
        }

        fun end(positionMs: Long = durationMs) {
            this.positionMs = positionMs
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

        fun updatePosition(positionMs: Long) {
            this.positionMs = positionMs
            dispatch(Player.EVENT_TIMELINE_CHANGED)
        }

        fun discontinueWithoutCallbackAt(positionMs: Long, playbackState: Int? = null) {
            this.positionMs = positionMs
            if (playbackState != null) this.playbackState = playbackState
            val events = if (playbackState == null) {
                intArrayOf(Player.EVENT_POSITION_DISCONTINUITY)
            } else {
                intArrayOf(Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_PLAYBACK_STATE_CHANGED)
            }
            val playerEvents = Player.Events(FlagSet.Builder().addAll(*events).build())
            listeners.toList().forEach { it.onEvents(player, playerEvents) }
        }

        fun discontinueAt(
            positionMs: Long,
            reason: Int = Player.DISCONTINUITY_REASON_INTERNAL,
            playbackState: Int? = null,
        ) {
            this.positionMs = positionMs
            if (playbackState == null) {
                dispatch(
                    Player.EVENT_POSITION_DISCONTINUITY,
                    discontinuityReason = reason,
                )
            } else {
                this.playbackState = playbackState
                dispatch(
                    Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    discontinuityReason = reason,
                )
            }
        }

        fun discontinueTrackAt(
            positionMs: Long,
            reason: Int = Player.DISCONTINUITY_REASON_SEEK,
        ) {
            val oldPosition = positionInfo(this.positionMs)
            this.positionMs = positionMs
            val newPosition = positionInfo(positionMs, mediaItemIndex = 1, periodIndex = 1)
            dispatch(
                Player.EVENT_POSITION_DISCONTINUITY,
                discontinuityReason = reason,
                oldPosition = oldPosition,
                newPosition = newPosition,
            )
        }

        fun fail() {
            val error = PlaybackException(
                "Playback failed",
                null,
                1_000,
            )
            listeners.toList().forEach { it.onPlayerError(error) }
        }

        private fun dispatch(
            vararg events: Int,
            discontinuityReason: Int = Player.DISCONTINUITY_REASON_INTERNAL,
            oldPosition: Player.PositionInfo? = null,
            newPosition: Player.PositionInfo? = null,
        ) {
            val playerEvents = Player.Events(FlagSet.Builder().addAll(*events).build())
            listeners.toList().forEach { listener ->
                if (Player.EVENT_POSITION_DISCONTINUITY in events) {
                    val newInfo = newPosition ?: positionInfo(positionMs)
                    val oldInfo = oldPosition ?: newInfo
                    listener.onPositionDiscontinuity(oldInfo, newInfo, discontinuityReason)
                }
                listener.onEvents(player, playerEvents)
                if (Player.EVENT_PLAYBACK_STATE_CHANGED in events) {
                    listener.onPlaybackStateChanged(playbackState)
                }
            }
        }

        private fun positionInfo(
            positionMs: Long,
            mediaItemIndex: Int = 0,
            periodIndex: Int = 0,
        ) = Player.PositionInfo(
            null,
            mediaItemIndex,
            mediaItem,
            null,
            periodIndex,
            positionMs,
            positionMs,
            C.INDEX_UNSET,
            C.INDEX_UNSET,
        )
    }
}
