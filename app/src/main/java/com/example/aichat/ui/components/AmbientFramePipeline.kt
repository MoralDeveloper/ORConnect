package com.example.aichat.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.view.TextureView
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

private const val LiveFrameIntervalMillis = 60L
private const val StoryboardFrameIntervalMillis = 500L
private const val MaximumStoryboardFrameIntervalMillis = 30_000L
private const val ThermalRetryIntervalMillis = 1_000L
private const val MaximumCaptureNanos = 50_000_000L
private const val NanosPerMillis = 1_000_000L
private const val GlowRingSize = 4
private const val LiveRetryIntervalMillis = 5_000L
private const val LiveRetryIntervalNanos = LiveRetryIntervalMillis * NanosPerMillis

internal data class AmbientCaptureRequest(
    val canCapture: Boolean,
    val continuous: Boolean,
    val frameRevision: Long,
    val preferStoryboard: Boolean,
)

internal fun captureTextureFrame(surface: TextureView, target: Bitmap): Bitmap? {
    val frame = surface.getBitmap(target.width, target.height) ?: return null
    if (frame === target) return target
    return try {
        target.eraseColor(Color.TRANSPARENT)
        Canvas(target).drawBitmap(
            frame,
            Rect(0, 0, frame.width, frame.height),
            Rect(0, 0, target.width, target.height),
            null,
        )
        target
    } finally {
        frame.recycle()
    }
}

internal class AmbientFramePipeline(
    private val surfaceReady: (TextureView) -> Boolean = {
        it.isAvailable && it.width > 0 && it.height > 0
    },
) {
    suspend fun run(
        surface: TextureView,
        preview: ImageBitmap?,
        captureRequests: Flow<AmbientCaptureRequest>,
        positionMillis: () -> Long,
        storyboardFrame: (suspend (Long) -> Bitmap?)?,
        onGlow: (ImageBitmap) -> Unit,
        captureSuspended: () -> Boolean = { false },
        captureFrame: (Bitmap) -> Bitmap? = { target -> captureTextureFrame(surface, target) },
        nowNanos: () -> Long = { System.nanoTime() },
        delayMillis: suspend (Long) -> Unit = { delay(it) },
        processingDispatcher: CoroutineDispatcher = Dispatchers.Default,
        storyboardDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) {
        currentCoroutineContext().ensureActive()
        val storyboard = storyboardFrame
        var previewPending = preview != null
        var handledThroughRevision: Long? = null

        captureRequests.distinctUntilChanged().collectLatest { request ->
            val light = AmbientLinearLight()
            val capture = Bitmap.createBitmap(
                AmbientCaptureWidth,
                AmbientCaptureHeight,
                Bitmap.Config.ARGB_8888,
            )
            val canvas = Canvas(capture)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val sourceBounds = Rect()
            val captureBounds = Rect(0, 0, AmbientCaptureWidth, AmbientCaptureHeight)
            val glowRing = Array(GlowRingSize) {
                Bitmap.createBitmap(AmbientGlowColumns, AmbientGlowRows, Bitmap.Config.ARGB_8888)
            }
            var glowIndex = 0
            var hasPreviousSample = false
            var previousSampleNanos = 0L
            var storyboardMode = false
            var awaitingPreferredStoryboard = false
            var nextLiveAttemptNanos = 0L
            var nextStoryboardAttemptNanos = Long.MAX_VALUE
            var storyboardRetryMillis = StoryboardFrameIntervalMillis

            fun enterStoryboardMode(sampledAtNanos: Long) {
                nextLiveAttemptNanos = sampledAtNanos + LiveRetryIntervalNanos
                if (storyboard != null && !storyboardMode) {
                    storyboardMode = true
                    nextStoryboardAttemptNanos = sampledAtNanos +
                        storyboardRetryMillis * NanosPerMillis
                }
            }

            fun backoffStoryboard() {
                storyboardRetryMillis = (storyboardRetryMillis * 2)
                    .coerceAtMost(MaximumStoryboardFrameIntervalMillis)
            }

            fun scaleIntoCapture(frame: Bitmap) {
                if (frame === capture) return
                capture.eraseColor(Color.TRANSPARENT)
                sourceBounds.set(0, 0, frame.width, frame.height)
                canvas.drawBitmap(frame, sourceBounds, captureBounds, paint)
            }

            suspend fun processFrame(frame: Bitmap, sampledAtNanos: Long) {
                val elapsedMillis = if (hasPreviousSample) {
                    (sampledAtNanos - previousSampleNanos).coerceAtLeast(0L) / NanosPerMillis
                } else {
                    0L
                }
                val output = glowRing[glowIndex]
                var unpublished: Bitmap? = null
                try {
                    withContext(processingDispatcher) {
                        currentCoroutineContext().ensureActive()
                        scaleIntoCapture(frame)
                        if (light.process(capture, output, elapsedMillis)) {
                            unpublished = output.copy(Bitmap.Config.ARGB_8888, false)
                        }
                    }
                    currentCoroutineContext().ensureActive()
                    previousSampleNanos = sampledAtNanos
                    hasPreviousSample = true
                    val published = unpublished
                    if (published != null) {
                        val image = published.asImageBitmap()
                        currentCoroutineContext().ensureActive()
                        unpublished = null
                        onGlow(image)
                        glowIndex = (glowIndex + 1) % GlowRingSize
                    }
                } finally {
                    unpublished?.recycle()
                }
            }

            suspend fun processStoryboard(position: Long): Boolean {
                var frame: Bitmap? = null
                try {
                    withContext(storyboardDispatcher) {
                        currentCoroutineContext().ensureActive()
                        frame = storyboard?.invoke(position)
                        currentCoroutineContext().ensureActive()
                    }
                    currentCoroutineContext().ensureActive()
                    val acquired = frame
                    if (acquired == null) return false
                    processFrame(acquired, nowNanos())
                    return true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failed: Exception) {
                    return false
                } finally {
                    val acquired = frame
                    if (acquired != null && acquired !== capture) {
                        acquired.recycle()
                    }
                }
            }

            suspend fun delayUntilNextAttempt() {
                val remainingNanos = (minOf(nextLiveAttemptNanos, nextStoryboardAttemptNanos) -
                    nowNanos()).coerceAtLeast(0L)
                val remainingMillis = (remainingNanos + NanosPerMillis - 1) / NanosPerMillis
                delayMillis(remainingMillis.coerceAtLeast(1L))
            }

            try {
                if (previewPending && preview != null) {
                    processFrame(preview.asAndroidBitmap(), nowNanos())
                    previewPending = false
                    light.reset()
                    hasPreviousSample = false
                    previousSampleNanos = 0L
                }
                if (!request.canCapture) return@collectLatest
                if (!request.continuous && handledThroughRevision?.let {
                        request.frameRevision <= it
                    } == true
                ) {
                    return@collectLatest
                }
                if (!request.continuous && request.preferStoryboard && storyboard != null) {
                    val requestedAtNanos = nowNanos()
                    awaitingPreferredStoryboard = true
                    storyboardMode = true
                    nextLiveAttemptNanos = requestedAtNanos + LiveRetryIntervalNanos
                    nextStoryboardAttemptNanos = requestedAtNanos
                }

                while (true) {
                    currentCoroutineContext().ensureActive()
                    if (captureSuspended()) {
                        delayMillis(ThermalRetryIntervalMillis)
                        continue
                    }

                    val attemptNanos = nowNanos()
                    val liveDue = !awaitingPreferredStoryboard &&
                        attemptNanos >= nextLiveAttemptNanos
                    val storyboardDue = storyboardMode &&
                        attemptNanos >= nextStoryboardAttemptNanos
                    if (!liveDue && !storyboardDue) {
                        delayUntilNextAttempt()
                        continue
                    }

                    var processed = false
                    if (liveDue) {
                        if (surfaceReady(surface)) {
                            val captureStartedNanos = nowNanos()
                            var captured: Bitmap? = null
                            try {
                                val capturedFrame = try {
                                    captureFrame(capture)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failed: Exception) {
                                    null
                                }
                                captured = capturedFrame
                                val capturedAtNanos = nowNanos()
                                if (capturedFrame == null ||
                                    capturedAtNanos - captureStartedNanos > MaximumCaptureNanos
                                ) {
                                    enterStoryboardMode(capturedAtNanos)
                                } else {
                                    processFrame(capturedFrame, capturedAtNanos)
                                    processed = true
                                    storyboardMode = false
                                    nextStoryboardAttemptNanos = Long.MAX_VALUE
                                    nextLiveAttemptNanos = capturedAtNanos +
                                        LiveFrameIntervalMillis * NanosPerMillis
                                    storyboardRetryMillis = StoryboardFrameIntervalMillis
                                }
                            } finally {
                                val acquired = captured
                                if (acquired != null && acquired !== capture) {
                                    acquired.recycle()
                                }
                            }
                        } else {
                            enterStoryboardMode(nowNanos())
                        }
                    }

                    if (storyboardMode && nowNanos() >= nextStoryboardAttemptNanos) {
                        awaitingPreferredStoryboard = false
                        val succeeded = processStoryboard(positionMillis())
                        val storyboardAtNanos = nowNanos()
                        if (succeeded) {
                            processed = true
                            storyboardRetryMillis = StoryboardFrameIntervalMillis
                        } else {
                            backoffStoryboard()
                        }
                        nextStoryboardAttemptNanos = storyboardAtNanos +
                            storyboardRetryMillis * NanosPerMillis
                    }

                    if (processed) {
                        handledThroughRevision = request.frameRevision
                        if (!request.continuous) return@collectLatest
                    }
                    delayUntilNextAttempt()
                }
            } finally {
                capture.recycle()
                glowRing.forEach { it.recycle() }
            }
        }
    }
}
