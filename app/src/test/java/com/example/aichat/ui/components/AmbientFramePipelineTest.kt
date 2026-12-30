package com.example.aichat.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import android.view.TextureView
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalCoroutinesApi::class)
class AmbientFramePipelineTest {

    private val surface = TextureView(RuntimeEnvironment.getApplication())
    private val pipeline = AmbientFramePipeline(surfaceReady = { true })
    private val clock = FakeClock()

    @Test
    fun previewSeedsGlowBeforeLiveCapture() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val delays = clock.delays
        val glows = mutableListOf<ImageBitmap>()
        var captures = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = solidBitmap(Color.RED, width = 2, height = 2).asImageBitmap(),
                captureRequests = MutableStateFlow(
                    captureRequest(canCapture = false, continuous = false),
                ),
                positionMillis = { 0L },
                storyboardFrame = null,
                onGlow = { glows += it },
                captureFrame = { captures++; it },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()

        assertEquals(0, captures)
        assertEquals(emptyList<Long>(), delays)
        assertEquals(1, glows.size)
        val glow = glows.single().asAndroidBitmap()
        assertEquals(AmbientGlowColumns, glow.width)
        assertEquals(AmbientGlowRows, glow.height)
        val pixel = glow.getPixel(16, 9)
        assertTrue(Color.red(pixel) in 142..146)
        assertEquals(0, Color.green(pixel))
        assertEquals(0, Color.blue(pixel))
    }

    @Test
    fun oneShotCaptureDoesNotRetainPreviewTemporalState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val glows = mutableListOf<ImageBitmap>()
        val preview = solidBitmap(Color.RED).asImageBitmap()

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = preview,
                captureRequests = MutableStateFlow(
                    captureRequest(canCapture = true, continuous = false),
                ),
                positionMillis = { 0L },
                storyboardFrame = null,
                onGlow = { glows += it },
                captureFrame = {
                    it.eraseColor(Color.BLUE)
                    it
                },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()

        assertEquals(2, glows.size)
        val pixel = glows.last().asAndroidBitmap().getPixel(16, 9)
        assertEquals(0, Color.red(pixel))
        assertEquals(0, Color.green(pixel))
        assertTrue(Color.blue(pixel) in 142..146)
    }

    @Test
    fun disabledCaptureDoesNotCaptureOrUseStoryboard() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val delays = clock.delays
        var captures = 0
        var storyboardCalls = 0
        var glows = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(
                    captureRequest(canCapture = false, continuous = false),
                ),
                positionMillis = { 0L },
                storyboardFrame = { storyboardCalls++; null },
                onGlow = { glows++ },
                captureFrame = { captures++; it },
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()

        assertEquals(0, captures)
        assertEquals(0, storyboardCalls)
        assertEquals(0, glows)
        assertEquals(emptyList<Long>(), delays)
    }

    @Test
    fun failedCaptureSwitchesToStoryboardAtSlowInterval() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val delays = clock.delays
        val positions = mutableListOf<Long>()
        val glows = mutableListOf<ImageBitmap>()
        var captures = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(captureRequest()),
                positionMillis = { 1234L },
                storyboardFrame = {
                    positions += it
                    solidBitmap(Color.BLUE)
                },
                onGlow = { glows += it },
                captureFrame = { captures++; null },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()

        assertEquals(1, captures)
        assertEquals(0, positions.size)
        assertEquals(0, glows.size)
        assertEquals(listOf(500L), delays)

        advanceTimeBy(499L)
        runCurrent()
        assertEquals(0, positions.size)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(listOf(1234L), positions)
        assertEquals(1, captures)
        assertEquals(1, glows.size)
        assertEquals(listOf(500L, 500L), delays)
        val pixel = glows.single().asAndroidBitmap().getPixel(16, 9)
        assertEquals(0, Color.red(pixel))
        assertEquals(0, Color.green(pixel))
        assertTrue(Color.blue(pixel) in 142..146)

        advanceTimeBy(500L)
        runCurrent()
        assertEquals(2, positions.size)
        assertEquals(1, captures)
        assertEquals(1, glows.size)
    }

    @Test
    fun slowCaptureIsDiscardedAndSwitchesToStoryboard() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val delays = clock.delays
        val positions = mutableListOf<Long>()
        val glows = mutableListOf<ImageBitmap>()
        var captures = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(captureRequest()),
                positionMillis = { 88L },
                storyboardFrame = {
                    positions += it
                    solidBitmap(Color.GREEN)
                },
                onGlow = { glows += it },
                captureFrame = {
                    captures++
                    clock.now += 51_000_000L
                    it.eraseColor(Color.RED)
                    it
                },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()

        assertEquals(1, captures)
        assertEquals(0, positions.size)
        assertEquals(0, glows.size)
        assertEquals(listOf(500L), delays)

        advanceTimeBy(500L)
        runCurrent()

        assertEquals(listOf(88L), positions)
        assertEquals(1, captures)
        assertEquals(1, glows.size)
        val pixel = glows.single().asAndroidBitmap().getPixel(16, 9)
        assertEquals(0, Color.red(pixel))
        assertTrue(Color.green(pixel) in 142..146)
        assertEquals(0, Color.blue(pixel))
    }

    @Test
    fun thrownCaptureAlsoSwitchesToStoryboard() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var storyboardCalls = 0
        var glows = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(captureRequest()),
                positionMillis = { 0L },
                storyboardFrame = {
                    storyboardCalls++
                    solidBitmap(Color.BLUE)
                },
                onGlow = { glows++ },
                captureFrame = { error("capture") },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()
        assertEquals(0, storyboardCalls)

        advanceTimeBy(500L)
        runCurrent()

        assertEquals(1, storyboardCalls)
        assertEquals(1, glows)
    }

    @Test
    fun captureIsReusedAndPublishedGlowSnapshotsAreStable() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val captures = mutableListOf<Bitmap>()
        val glows = mutableListOf<Bitmap>()
        val publishedPixels = mutableListOf<Int>()
        val colors = intArrayOf(Color.RED, Color.BLUE, Color.GREEN, Color.YELLOW, Color.MAGENTA)

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(captureRequest()),
                positionMillis = { 0L },
                storyboardFrame = null,
                onGlow = {
                    val bitmap = it.asAndroidBitmap()
                    glows += bitmap
                    publishedPixels += bitmap.getPixel(16, 9)
                },
                captureFrame = {
                    captures += it
                    clock.now += 1_000_000L
                    it.eraseColor(colors[captures.lastIndex])
                    it
                },
                nowNanos = clock::nowNanos,
                delayMillis = {
                    clock.now += 600_000_000L
                    clock.delayMillis(it)
                },
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }

        repeat(colors.size) { index ->
            runCurrent()
            assertEquals(index + 1, captures.size)
            assertEquals(index + 1, glows.size)
            if (index < colors.lastIndex) advanceTimeBy(60L)
        }

        assertEquals(AmbientCaptureWidth, captures.first().width)
        assertEquals(AmbientCaptureHeight, captures.first().height)
        assertEquals(Bitmap.Config.ARGB_8888, captures.first().config)
        assertSame(captures.first(), captures.last())
        assertEquals(colors.size, glows.distinct().size)
        glows.forEachIndexed { index, bitmap ->
            assertEquals(publishedPixels[index], bitmap.getPixel(16, 9))
        }
    }

    @Test
    fun unavailableSurfaceUsesStoryboardInsteadOfWaitingForever() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val unavailablePipeline = AmbientFramePipeline(surfaceReady = { false })
        var captures = 0
        var storyboardCalls = 0
        var glows = 0

        backgroundScope.launch {
            unavailablePipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(captureRequest()),
                positionMillis = { 0L },
                storyboardFrame = {
                    storyboardCalls++
                    solidBitmap(Color.BLUE)
                },
                onGlow = { glows++ },
                captureFrame = { captures++; it },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()
        assertEquals(0, captures)
        assertEquals(0, storyboardCalls)

        advanceTimeBy(500L)
        runCurrent()

        assertEquals(0, captures)
        assertEquals(1, storyboardCalls)
        assertEquals(1, glows)
    }

    @Test
    fun cancellationPreventsCapturedFrameFromPublishing() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val glows = mutableListOf<ImageBitmap>()
        lateinit var job: Job

        job = backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(captureRequest()),
                positionMillis = { 0L },
                storyboardFrame = null,
                onGlow = { glows += it },
                captureFrame = {
                    job.cancel()
                    it
                },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()
        job.join()

        assertTrue(job.isCancelled)
        assertEquals(0, glows.size)
    }

    @Test
    fun requestChangeCancelsStoryboardWork() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val requests = MutableStateFlow(captureRequest())
        val started = CompletableDeferred<Unit>()
        val extractionCancelled = CompletableDeferred<Unit>()
        val neverReleased = CompletableDeferred<Unit>()
        val frame = solidBitmap(Color.BLUE)
        val glows = mutableListOf<ImageBitmap>()
        var captures = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = requests,
                positionMillis = { 0L },
                storyboardFrame = {
                    started.complete(Unit)
                    try {
                        neverReleased.await()
                        frame
                    } catch (cancelled: CancellationException) {
                        extractionCancelled.complete(Unit)
                        throw cancelled
                    }
                },
                onGlow = { glows += it },
                captureFrame = { captures++; null },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()
        advanceTimeBy(500L)
        runCurrent()
        started.await()

        requests.value = captureRequest(canCapture = false, continuous = false)
        runCurrent()
        extractionCancelled.await()

        assertEquals(1, captures)
        assertEquals(0, glows.size)
        assertFalse(frame.isRecycled)
    }

    @Test
    fun thermalSuspensionRetainsGlowWithoutStoryboardDecoding() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val delays = clock.delays
        var throttled = true
        var captures = 0
        var storyboardCalls = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = solidBitmap(Color.RED).asImageBitmap(),
                captureRequests = MutableStateFlow(captureRequest()),
                positionMillis = { 0L },
                storyboardFrame = { storyboardCalls++; solidBitmap(Color.BLUE) },
                onGlow = {},
                captureSuspended = { throttled },
                captureFrame = { captures++; it },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()
        advanceTimeBy(5_000L)
        runCurrent()

        assertEquals(0, captures)
        assertEquals(0, storyboardCalls)
        assertEquals(List(6) { 1_000L }, delays)

        throttled = false
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1, captures)
        assertEquals(0, storyboardCalls)
    }

    @Test
    fun failedStoryboardReadsBackOff() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val delays = clock.delays
        var storyboardCalls = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(captureRequest()),
                positionMillis = { 0L },
                storyboardFrame = { storyboardCalls++; null },
                onGlow = {},
                captureFrame = { null },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()
        advanceTimeBy(500L)
        runCurrent()
        assertEquals(1, storyboardCalls)
        assertEquals(listOf(500L, 1_000L), delays)

        advanceTimeBy(999L)
        runCurrent()
        assertEquals(1, storyboardCalls)
        advanceTimeBy(1L)
        runCurrent()
        assertEquals(2, storyboardCalls)
        assertEquals(listOf(500L, 1_000L, 2_000L), delays)
    }

    @Test
    fun cancellationRecyclesStoryboardFrameDuringHandoff() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val frame = solidBitmap(Color.BLUE)
        val glows = mutableListOf<ImageBitmap>()
        lateinit var job: Job

        job = backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(captureRequest()),
                positionMillis = { 0L },
                storyboardFrame = {
                    job.cancel()
                    frame
                },
                onGlow = { glows += it },
                captureFrame = { null },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()
        advanceTimeBy(500L)
        runCurrent()
        job.join()

        assertTrue(job.isCancelled)
        assertTrue(frame.isRecycled)
        assertEquals(0, glows.size)
    }

    @Test
    fun pausedRevisionCapturesOnceAndNewRevisionCapturesAgain() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val requests = MutableStateFlow(captureRequest(continuous = false))
        val captures = mutableListOf<Bitmap>()
        val glows = mutableListOf<ImageBitmap>()

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = requests,
                positionMillis = { 0L },
                storyboardFrame = null,
                onGlow = { glows += it },
                captureFrame = {
                    captures += it
                    it.eraseColor(if (captures.size == 1) Color.RED else Color.BLUE)
                    it
                },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()

        assertEquals(1, captures.size)
        assertEquals(1, glows.size)
        assertEquals(emptyList<Long>(), clock.delays)

        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(1, captures.size)
        assertEquals(1, glows.size)
        assertEquals(emptyList<Long>(), clock.delays)

        requests.value = captureRequest(continuous = false, frameRevision = 1L)
        runCurrent()

        assertEquals(2, captures.size)
        assertEquals(2, glows.size)
        assertNotSame(captures.first(), captures.last())
        assertTrue(captures.first().isRecycled)
        assertFalse(glows.first().asAndroidBitmap().isRecycled)

        requests.value = captureRequest(
            canCapture = false,
            continuous = false,
            frameRevision = 1L,
        )
        runCurrent()
        requests.value = captureRequest(continuous = false, frameRevision = 1L)
        runCurrent()

        assertEquals(2, captures.size)
        assertEquals(2, glows.size)
        assertEquals(emptyList<Long>(), clock.delays)
    }

    @Test
    fun failedPausedRevisionRetriesThenStopsWithoutPolling() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val glows = mutableListOf<ImageBitmap>()
        var captures = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(captureRequest(continuous = false)),
                positionMillis = { 0L },
                storyboardFrame = null,
                onGlow = { glows += it },
                captureFrame = {
                    captures++
                    if (captures == 1) {
                        null
                    } else {
                        it.eraseColor(Color.GREEN)
                        it
                    }
                },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()

        assertEquals(1, captures)
        assertEquals(listOf(5_000L), clock.delays)

        advanceTimeBy(4_999L)
        runCurrent()
        assertEquals(1, captures)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(2, captures)
        assertEquals(1, glows.size)
        assertEquals(listOf(5_000L), clock.delays)

        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(2, captures)
        assertEquals(1, glows.size)
        assertEquals(listOf(5_000L), clock.delays)
    }

    @Test
    fun storyboardDeadlineSurvivesLongerBackoffThanLiveRetry() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var captures = 0
        var storyboardCalls = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(captureRequest()),
                positionMillis = { 0L },
                storyboardFrame = {
                    storyboardCalls++
                    null
                },
                onGlow = {},
                captureFrame = {
                    captures++
                    null
                },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()
        advanceTimeBy(500L)
        runCurrent()
        assertEquals(1, storyboardCalls)

        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(2, storyboardCalls)

        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(3, storyboardCalls)
        assertEquals(1, captures)

        advanceTimeBy(1_500L)
        runCurrent()
        assertEquals(2, captures)
        assertEquals(3, storyboardCalls)

        advanceTimeBy(2_500L)
        runCurrent()
        assertEquals(2, captures)
        assertEquals(4, storyboardCalls)
        assertEquals(
            listOf(500L, 1_000L, 2_000L, 1_500L, 2_500L, 2_500L),
            clock.delays,
        )
    }

    @Test
    fun rapidCancellationDuringBlockingStoryboardIsolatesGenerations() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val requests = MutableStateFlow(captureRequest())
        val started = CompletableDeferred<Unit>()
        val nextCaptureStarted = CompletableDeferred<Unit>()
        val releaseStoryboard = CountDownLatch(1)
        val staleFrame = solidBitmap(Color.BLUE)
        val captures = mutableListOf<Bitmap>()
        val glows = mutableListOf<ImageBitmap>()

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = requests,
                positionMillis = { 0L },
                storyboardFrame = {
                    started.complete(Unit)
                    releaseStoryboard.await()
                    staleFrame
                },
                onGlow = { glows += it },
                captureFrame = {
                    captures += it
                    if (captures.size == 1) {
                        null
                    } else {
                        it.eraseColor(Color.GREEN)
                        nextCaptureStarted.complete(Unit)
                        it
                    }
                },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = Dispatchers.IO,
            )
        }
        runCurrent()
        advanceTimeBy(500L)
        runCurrent()
        started.await()

        try {
            requests.value = captureRequest(canCapture = false, continuous = false, frameRevision = 1L)
            runCurrent()
            requests.value = captureRequest(frameRevision = 2L)
            runCurrent()
        } finally {
            releaseStoryboard.countDown()
        }
        nextCaptureStarted.await()
        runCurrent()

        assertEquals(2, captures.size)
        assertNotSame(captures.first(), captures.last())
        assertTrue(captures.first().isRecycled)
        assertTrue(staleFrame.isRecycled)
        assertEquals(1, glows.size)
        assertFalse(glows.single().asAndroidBitmap().isRecycled)
        val pixel = glows.single().asAndroidBitmap().getPixel(16, 9)
        assertEquals(0, Color.red(pixel))
        assertTrue(Color.green(pixel) in 142..146)
        assertEquals(0, Color.blue(pixel))
    }

    @Test
    fun pausedSeekPrefersStoryboardThenRenderedRevisionUsesLive() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val requests = MutableStateFlow(
            captureRequest(continuous = false, preferStoryboard = true),
        )
        val positions = mutableListOf<Long>()
        val glows = mutableListOf<ImageBitmap>()
        var captures = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = requests,
                positionMillis = { 1234L },
                storyboardFrame = {
                    positions += it
                    solidBitmap(Color.BLUE)
                },
                onGlow = { glows += it },
                captureFrame = {
                    captures++
                    it.eraseColor(Color.RED)
                    it
                },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()

        assertEquals(listOf(1234L), positions)
        assertEquals(0, captures)
        assertEquals(1, glows.size)
        assertEquals(emptyList<Long>(), clock.delays)
        val storyboardPixel = glows.single().asAndroidBitmap().getPixel(16, 9)
        assertEquals(0, Color.red(storyboardPixel))
        assertTrue(Color.blue(storyboardPixel) in 142..146)

        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(listOf(1234L), positions)
        assertEquals(0, captures)
        assertEquals(1, glows.size)

        requests.value = captureRequest(continuous = false, frameRevision = 1L)
        runCurrent()

        assertEquals(listOf(1234L), positions)
        assertEquals(1, captures)
        assertEquals(2, glows.size)
        assertEquals(emptyList<Long>(), clock.delays)
        val livePixel = glows.last().asAndroidBitmap().getPixel(16, 9)
        assertTrue(Color.red(livePixel) in 142..146)
        assertEquals(0, Color.blue(livePixel))
    }

    @Test
    fun pausedSeekFallsBackToLiveWhenStoryboardIsUnavailable() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val glows = mutableListOf<ImageBitmap>()
        var captures = 0
        var positionReads = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(
                    captureRequest(continuous = false, preferStoryboard = true),
                ),
                positionMillis = {
                    positionReads++
                    0L
                },
                storyboardFrame = null,
                onGlow = { glows += it },
                captureFrame = {
                    captures++
                    it.eraseColor(Color.GREEN)
                    it
                },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()

        assertEquals(1, captures)
        assertEquals(0, positionReads)
        assertEquals(1, glows.size)
        assertEquals(emptyList<Long>(), clock.delays)

        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(1, captures)
        assertEquals(1, glows.size)
        assertEquals(emptyList<Long>(), clock.delays)
    }

    @Test
    fun failedPreferredStoryboardRetriesThenFallsBackToLive() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val glows = mutableListOf<ImageBitmap>()
        var captures = 0
        var storyboardCalls = 0

        backgroundScope.launch {
            pipeline.run(
                surface = surface,
                preview = null,
                captureRequests = MutableStateFlow(
                    captureRequest(continuous = false, preferStoryboard = true),
                ),
                positionMillis = { 0L },
                storyboardFrame = {
                    storyboardCalls++
                    null
                },
                onGlow = { glows += it },
                captureFrame = {
                    captures++
                    it.eraseColor(Color.RED)
                    it
                },
                nowNanos = clock::nowNanos,
                delayMillis = clock::delayMillis,
                processingDispatcher = dispatcher,
                storyboardDispatcher = dispatcher,
            )
        }
        runCurrent()
        assertEquals(1, storyboardCalls)
        assertEquals(0, captures)
        assertEquals(listOf(1_000L), clock.delays)

        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(2, storyboardCalls)
        assertEquals(0, captures)

        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(3, storyboardCalls)
        assertEquals(0, captures)
        assertEquals(listOf(1_000L, 2_000L, 2_000L), clock.delays)

        advanceTimeBy(1_999L)
        runCurrent()
        assertEquals(0, captures)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(3, storyboardCalls)
        assertEquals(1, captures)
        assertEquals(1, glows.size)
        assertEquals(listOf(1_000L, 2_000L, 2_000L), clock.delays)

        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(3, storyboardCalls)
        assertEquals(1, captures)
        assertEquals(1, glows.size)
        assertEquals(listOf(1_000L, 2_000L, 2_000L), clock.delays)
    }

    private fun captureRequest(
        canCapture: Boolean = true,
        continuous: Boolean = true,
        frameRevision: Long = 0L,
        preferStoryboard: Boolean = false,
    ) = AmbientCaptureRequest(
        canCapture = canCapture,
        continuous = continuous,
        frameRevision = frameRevision,
        preferStoryboard = preferStoryboard,
    )

    private class FakeClock {
        var now = 0L
        val delays = mutableListOf<Long>()

        fun nowNanos() = now

        suspend fun delayMillis(millis: Long) {
            delays += millis
            delay(millis)
            now += millis * 1_000_000L
        }
    }

    private fun solidBitmap(
        color: Int,
        width: Int = AmbientCaptureWidth,
        height: Int = AmbientCaptureHeight,
    ) = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        eraseColor(color)
    }
}
