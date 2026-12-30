package com.example.aichat.ui.video

import androidx.lifecycle.SavedStateHandle
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.ModalityDescriptor
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.models.VideoGenerationCapabilities
import com.example.aichat.data.video.VideoGenerationRequest
import com.example.aichat.data.video.VideoGenerationService
import com.example.aichat.data.video.VideoJob
import com.example.aichat.data.video.VideoJobStatus
import com.example.aichat.data.video.videoContentUrl
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class VideoGenerationRunnerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val directory = File(context.filesDir, "video-runner-test-attachments")
    private val attachments = ChatAttachments(directory)
    private val service = FakeVideoGenerationService()
    private val scopes = mutableListOf<CoroutineScope>()

    @Before
    fun setUp() {
        directory.deleteRecursively()
        service.reset()
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        directory.deleteRecursively()
    }

    @Test
    fun requestOmitsBlankDefaultsAndUndeclaredValues() {
        val request = buildVideoGenerationRequest(
            videoModel(),
            "  A fox in snow  ",
            mapOf(
                "duration" to " ",
                "resolution" to "",
                "temperature" to "0.9",
                "provider" to "{",
                "zdr" to "true",
                "undeclared" to "value",
            ),
        )

        assertEquals("vendor/video", request.model)
        assertEquals("A fox in snow", request.prompt)
        assertTrue(request.parameters.isEmpty())
    }

    @Test
    fun requestRejectsValuesThatAreNotAdvertised() {
        val model = videoModel()

        assertEquals(
            VideoGenerationError.InvalidParameter("resolution", VideoParameterErrorReason.Choice),
            validationError { buildVideoGenerationRequest(model, "Prompt", mapOf("resolution" to "4k")) },
        )
        assertEquals(
            VideoGenerationError.InvalidParameter("task", VideoParameterErrorReason.Choice),
            validationError { buildVideoGenerationRequest(model, "Prompt", mapOf("task" to "upscale")) },
        )
        assertEquals(
            VideoGenerationError.InvalidParameter("generate_audio", VideoParameterErrorReason.Choice),
            validationError {
                buildVideoGenerationRequest(model, "Prompt", mapOf("generate_audio" to "yes"))
            },
        )
    }

    @Test
    fun requestValidatesNumericSyntaxAndRanges() {
        val model = videoModel(
            parameters = linkedMapOf(
                "duration" to ParameterDescriptor(type = "integer", min = 1.0, max = 10.0),
                "score" to ParameterDescriptor(type = "number", min = 0.0, max = 1.0),
                "ratio" to ParameterDescriptor(type = "range", min = 0.5, max = 2.0),
            ),
        )

        assertEquals(
            VideoParameterErrorReason.Integer,
            (validationError {
                buildVideoGenerationRequest(model, "Prompt", mapOf("duration" to "1.5"))
            } as VideoGenerationError.InvalidParameter).reason,
        )
        assertEquals(
            VideoParameterErrorReason.Number,
            (validationError {
                buildVideoGenerationRequest(model, "Prompt", mapOf("score" to "NaN"))
            } as VideoGenerationError.InvalidParameter).reason,
        )
        assertEquals(
            VideoGenerationError.InvalidParameter(
                "duration",
                VideoParameterErrorReason.Range,
                1.0,
                10.0,
            ),
            validationError { buildVideoGenerationRequest(model, "Prompt", mapOf("duration" to "11")) },
        )
        assertEquals(
            VideoGenerationError.InvalidParameter(
                "ratio",
                VideoParameterErrorReason.Range,
                0.5,
                2.0,
            ),
            validationError { buildVideoGenerationRequest(model, "Prompt", mapOf("ratio" to "3")) },
        )
    }

    @Test
    fun requestRejectsSizeWithResolutionOrAspectRatio() {
        val model = videoModel()

        assertEquals(
            VideoGenerationError.SizeConflict,
            validationError {
                buildVideoGenerationRequest(
                    model,
                    "Prompt",
                    mapOf("size" to "small", "resolution" to "720p"),
                )
            },
        )
        assertEquals(
            VideoGenerationError.SizeConflict,
            validationError {
                buildVideoGenerationRequest(
                    model,
                    "Prompt",
                    mapOf("size" to "small", "aspect_ratio" to "16:9"),
                )
            },
        )
        assertEquals(
            setOf("size"),
            buildVideoGenerationRequest(model, "Prompt", mapOf("size" to "small")).parameters.keys,
        )
    }

    @Test
    fun startSubmitsExactAdvertisedParametersWithoutChatFields() {
        val model = videoModel(
            parameters = linkedMapOf(
                "duration" to ParameterDescriptor(type = "integer", default = JsonPrimitive(5)),
                "resolution" to ParameterDescriptor(
                    type = "enum",
                    values = listOf(JsonPrimitive("720p"), JsonPrimitive("1080p")),
                    default = JsonPrimitive("720p"),
                ),
                "generate_audio" to ParameterDescriptor(type = "boolean", default = JsonPrimitive(false)),
                "task" to ParameterDescriptor(
                    type = "enum",
                    values = listOf(JsonPrimitive("generate"), JsonPrimitive("upscale")),
                ),
                "seed" to ParameterDescriptor(type = "integer"),
                "score" to ParameterDescriptor(type = "number"),
                "style" to ParameterDescriptor(type = "string"),
            ),
        )
        val request = buildVideoGenerationRequest(
            model,
            "A whale swimming through clouds",
            mapOf(
                "duration" to "8",
                "resolution" to "1080p",
                "generate_audio" to "true",
                "task" to "generate",
                "seed" to "42",
                "score" to "0.5",
                "style" to "cinematic",
                "temperature" to "0.9",
                "provider" to "{",
                "zdr" to "true",
            ),
        )
        service.submitBlock = { _, _ -> completedJob() }
        val key = UUID(0, 10)
        val runner = newRunner(uuidSupplier = { key })

        runner.start(request, "sk-test", VideoGenerationOwner("chat-parameters", 1))

        val call = service.submitCalls.single()
        assertEquals("sk-test", call.apiKey)
        assertEquals(key.toString(), call.idempotencyKey)
        assertEquals(
            VideoGenerationRequest(
                model = model.id,
                prompt = "A whale swimming through clouds",
                parameters = mapOf(
                    "duration" to JsonPrimitive(8L),
                    "resolution" to JsonPrimitive("1080p"),
                    "generate_audio" to JsonPrimitive(true),
                    "task" to JsonPrimitive("generate"),
                    "seed" to JsonPrimitive(42L),
                    "score" to JsonPrimitive(0.5),
                    "style" to JsonPrimitive("cinematic"),
                ),
            ),
            call.request,
        )
        assertTrue(service.statusCalls.isEmpty())
        assertFalse(call.request.parameters.containsKey("temperature"))
        assertFalse(call.request.parameters.containsKey("provider"))
        assertFalse(call.request.parameters.containsKey("zdr"))
    }

    @Test
    fun startValidatesModelPromptAndApiKey() {
        val runner = newRunner()
        val owner = VideoGenerationOwner("chat-validation", 0)

        runner.start(request().copy(model = " "), "sk-test", owner)
        assertEquals(VideoGenerationError.ModelRequired, runner.state.value.error)

        runner.start(request().copy(prompt = " "), "sk-test", owner)
        assertEquals(VideoGenerationError.PromptRequired, runner.state.value.error)

        runner.start(request(), " ", owner)
        assertEquals(VideoGenerationError.ApiKeyRequired, runner.state.value.error)
        assertTrue(service.submitCalls.isEmpty())
    }

    @Test
    fun submitPollAndCompletionExposeMetadataAndOwnedOutput() {
        val unsigned = "https://openrouter.ai/unsigned/video-first"
        val signed = "https://openrouter.ai/signed/video?signature=secret"
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        val delays = mutableListOf<Long>()
        val delayedStates = mutableListOf<VideoGenerationRunnerState>()
        var statusCount = 0
        lateinit var runner: VideoGenerationRunner
        val handle = SavedStateHandle()
        service.submitBlock = { _, _ -> pendingJob(progress = 0.0) }
        service.statusBlock = {
            statusCount++
            if (statusCount == 1) {
                pendingJob(
                    status = VideoJobStatus.in_progress,
                    progress = 50.0,
                    detail = "Rendering",
                )
            } else {
                completedJob(unsignedUrls = listOf(unsigned), signedUrls = listOf(signed))
            }
        }
        service.downloadBlock = { _, output -> output.write(payload) }
        runner = newRunner(
            handle = handle,
            pollDelay = { milliseconds ->
                delays += milliseconds
                delayedStates += runner.state.value
            },
        )
        val owner = VideoGenerationOwner("chat-1", 3)

        runner.start(request(), "sk-test", owner, "Video Model")

        assertEquals(1, service.submitCalls.size)
        val submit = service.submitCalls.single()
        assertEquals("sk-test", submit.apiKey)
        assertEquals(request(), submit.request)
        assertEquals(UUID(0, 1).toString(), submit.idempotencyKey)
        assertEquals(2, service.statusCalls.size)
        assertEquals(listOf(15_000L), delays)
        assertEquals(listOf(unsigned), service.downloadCalls)
        val delayed = delayedStates.single()
        assertEquals(VideoGenerationPhase.Polling, delayed.phase)
        assertEquals(VideoJobStatus.in_progress, delayed.jobStatus)
        assertEquals("Rendering", delayed.statusDetail)
        assertEquals(0.5f, delayed.progress)
        assertTrue(delayed.resumable)
        val state = runner.state.value
        assertEquals(VideoGenerationPhase.Completed, state.phase)
        assertEquals(request(), state.request)
        assertEquals("vendor/video", state.modelId)
        assertEquals("Video Model", state.modelName)
        assertEquals(owner, state.owner)
        assertEquals(123_456L, state.createdAt)
        assertEquals("job-1", state.jobId)
        assertEquals(1.0f, state.progress)
        assertTrue(state.hasOwnedOutput)
        assertFalse(state.resumable)
        assertNull(state.error)
        assertArrayEquals(payload, attachments.openInput(state.outputReference!!)?.use { it.readBytes() })
        assertFalse(state.toString().contains(unsigned))
        assertFalse(state.toString().contains(signed))
        assertSavedStateExcludes(handle, "sk-test", signed)
    }

    @Test
    fun ownerRequestAndIdempotencyKeySurviveRecreationAfterSubmitFailure() {
        val handle = SavedStateHandle()
        val owner = VideoGenerationOwner("chat-42", 7)
        var attempts = 0
        service.submitBlock = { _, _ ->
            attempts++
            if (attempts == 1) throw IOException("Timeout") else completedJob()
        }
        val first = newRunner(handle = handle)
        first.start(request(), "sk-test", owner, "Recovered Model")

        assertEquals(VideoGenerationError.RequestFailed("Timeout"), first.state.value.error)
        val recreated = newRunner(
            handle = handle,
            uuidSupplier = { UUID(0, 999) },
            clock = { 999_999L },
        )

        val restored = recreated.state.value
        assertEquals(VideoGenerationPhase.Idle, restored.phase)
        assertEquals(request(), restored.request)
        assertEquals("Recovered Model", restored.modelName)
        assertEquals(owner, restored.owner)
        assertEquals(123_456L, restored.createdAt)
        assertTrue(restored.resumable)
        assertEquals(1, service.submitCalls.size)

        recreated.resume("sk-test")

        assertEquals(VideoGenerationPhase.Completed, recreated.state.value.phase)
        assertEquals(owner, recreated.state.value.owner)
        assertEquals(2, service.submitCalls.size)
        assertEquals(
            listOf(UUID(0, 1).toString(), UUID(0, 1).toString()),
            service.submitCalls.map { it.idempotencyKey },
        )
    }

    @Test
    fun submittedJobAndOwnerRestoreWithoutDuplicateSubmit() {
        val handle = SavedStateHandle()
        val owner = VideoGenerationOwner("chat-restored-job", 8)
        lateinit var first: VideoGenerationRunner
        service.submitBlock = { _, _ -> pendingJob() }
        service.statusBlock = { pendingJob() }
        first = newRunner(
            handle = handle,
            pollDelay = {
                first.stop()
                awaitCancellation()
            },
        )
        first.start(request(), "sk-test", owner, "Restored Model")
        assertEquals(1, service.submitCalls.size)
        assertEquals(1, service.statusCalls.size)
        val recreated = newRunner(handle = handle, uuidSupplier = { UUID(0, 1_000) })

        val restored = recreated.state.value
        assertEquals(VideoGenerationPhase.Idle, restored.phase)
        assertEquals(VideoJobStatus.pending, restored.jobStatus)
        assertEquals("job-1", restored.jobId)
        assertEquals(request(), restored.request)
        assertEquals("Restored Model", restored.modelName)
        assertEquals(owner, restored.owner)
        assertTrue(restored.resumable)
        assertEquals(1, service.submitCalls.size)
        assertEquals(1, service.statusCalls.size)
        service.statusBlock = { completedJob() }

        recreated.resume("sk-test")

        assertEquals(VideoGenerationPhase.Completed, recreated.state.value.phase)
        assertEquals(owner, recreated.state.value.owner)
        assertEquals(1, service.submitCalls.size)
        assertEquals(2, service.statusCalls.size)
        assertEquals(1, service.downloadCalls.size)
    }

    @Test
    fun stopThenStartResumesWithoutDuplicateSubmit() {
        lateinit var runner: VideoGenerationRunner
        var statusCount = 0
        service.submitBlock = { _, _ -> pendingJob() }
        service.statusBlock = {
            statusCount++
            if (statusCount == 1) pendingJob() else completedJob()
        }
        runner = newRunner(pollDelay = {
            runner.stop()
            awaitCancellation()
        })
        val owner = VideoGenerationOwner("chat-stop", 2)
        runner.start(request(), "sk-test", owner, "Video Model")

        assertEquals(VideoGenerationPhase.Idle, runner.state.value.phase)
        assertTrue(runner.state.value.resumable)
        assertEquals(owner, runner.state.value.owner)
        assertEquals(1, service.submitCalls.size)
        assertEquals(1, service.statusCalls.size)

        runner.start(request(), "sk-test", owner, "Video Model")

        assertEquals(VideoGenerationPhase.Completed, runner.state.value.phase)
        assertEquals(1, service.submitCalls.size)
        assertEquals(2, service.statusCalls.size)
        assertEquals(UUID(0, 1).toString(), service.submitCalls.single().idempotencyKey)
    }

    @Test
    fun credentialChangeAfterRecreationClearsActiveAndRequiresAnotherStart() {
        val handle = SavedStateHandle()
        val oldApiKey = "sk-old-credential-secret"
        val newApiKey = "sk-new-credential-secret"
        val owner = VideoGenerationOwner("chat-credential", 4)
        var attempts = 0
        service.submitBlock = { _, _ ->
            attempts++
            if (attempts == 1) throw IOException("Offline") else completedJob()
        }
        val first = newRunner(handle = handle, uuidSupplier = { UUID(0, 10) })
        first.start(request(), oldApiKey, owner, "Video Model")
        val oldFingerprint = sha256(oldApiKey)
        assertSavedStateExcludes(handle, oldApiKey, newApiKey)
        assertTrue(handle.savedJson().contains(oldFingerprint))
        val recreated = newRunner(handle = handle, uuidSupplier = { UUID(0, 11) })

        recreated.start(request(), newApiKey, owner, "Video Model")

        assertEquals(VideoGenerationError.CredentialChanged, recreated.state.value.error)
        assertEquals(VideoGenerationPhase.Idle, recreated.state.value.phase)
        assertFalse(recreated.state.value.resumable)
        assertEquals(owner, recreated.state.value.owner)
        assertEquals(1, service.submitCalls.size)
        assertTrue(service.statusCalls.isEmpty())
        assertTrue(service.downloadCalls.isEmpty())
        assertSavedStateExcludes(handle, oldApiKey, newApiKey, oldFingerprint)

        recreated.start(request(), newApiKey, owner, "Video Model")

        assertEquals(VideoGenerationPhase.Completed, recreated.state.value.phase)
        assertEquals(2, service.submitCalls.size)
        assertEquals(listOf(oldApiKey, newApiKey), service.submitCalls.map { it.apiKey })
        assertNotEquals(
            service.submitCalls[0].idempotencyKey,
            service.submitCalls[1].idempotencyKey,
        )
        assertSavedStateExcludes(handle, oldApiKey, newApiKey)
    }

    @Test
    fun consumeThenCloseDoesNotDeleteTransferredOutput() {
        val payload = byteArrayOf(8, 9, 10)
        service.submitBlock = { _, _ -> completedJob() }
        service.downloadBlock = { _, output -> output.write(payload) }
        val handle = SavedStateHandle()
        val first = newRunner(handle = handle)
        val owner = VideoGenerationOwner("chat-consume", 5)
        first.start(request(), "sk-test", owner, "Consumed Model")
        val reference = first.state.value.outputReference!!
        val runner = newRunner(handle = handle, clock = { 999_999L })
        assertEquals(VideoGenerationPhase.Completed, runner.state.value.phase)
        assertEquals(reference, runner.state.value.outputReference)
        assertEquals(owner, runner.state.value.owner)
        assertEquals(123_456L, runner.state.value.createdAt)
        assertEquals(1, service.submitCalls.size)

        val output = runner.consumeOutput()

        assertEquals(reference, output?.outputReference)
        assertEquals(request(), output?.request)
        assertEquals("vendor/video", output?.modelId)
        assertEquals("Consumed Model", output?.modelName)
        assertEquals(owner, output?.owner)
        assertEquals(123_456L, output?.createdAt)
        assertEquals("job-1", output?.jobId)
        assertEquals(VideoGenerationRunnerState(), runner.state.value)
        assertNull(runner.consumeOutput())
        assertTrue(handle.keys().isEmpty())

        runner.close()

        assertArrayEquals(payload, attachments.openInput(reference)?.use { it.readBytes() })
    }

    @Test
    fun closeDeletesOnlyStillOwnedOutput() {
        service.submitBlock = { _, _ -> completedJob() }
        val handle = SavedStateHandle()
        val runner = newRunner(handle = handle)
        val unrelated = attachments.save("image/png", byteArrayOf(9))
        runner.start(request(), "sk-test", VideoGenerationOwner("chat-close", 1))
        val owned = runner.state.value.outputReference!!

        runner.close()

        assertNull(attachments.openInput(owned))
        assertArrayEquals(byteArrayOf(9), attachments.openInput(unrelated)?.use { it.readBytes() })
        assertTrue(handle.keys().isEmpty())
    }

    @Test
    fun stopDuringDownloadCancelsAndResumeDoesNotSubmitOrPollAgain() {
        service.submitBlock = { _, _ -> completedJob() }
        service.downloadBlock = { _, _ -> awaitCancellation() }
        val runner = newRunner()
        runner.start(request(), "sk-test", VideoGenerationOwner("chat-download", 2))
        assertEquals(VideoGenerationPhase.Downloading, runner.state.value.phase)

        runner.stop()

        assertEquals(VideoGenerationPhase.Idle, runner.state.value.phase)
        assertTrue(runner.state.value.resumable)
        assertEquals(VideoJobStatus.completed, runner.state.value.jobStatus)
        assertTrue(directory.listFiles().orEmpty().isEmpty())
        assertEquals(1, service.submitCalls.size)
        assertTrue(service.statusCalls.isEmpty())
        service.downloadBlock = { _, output -> output.write(7) }

        runner.resume("sk-test")

        assertEquals(VideoGenerationPhase.Completed, runner.state.value.phase)
        assertEquals(1, service.submitCalls.size)
        assertTrue(service.statusCalls.isEmpty())
        assertEquals(2, service.downloadCalls.size)
        assertArrayEquals(
            byteArrayOf(7),
            attachments.openInput(runner.state.value.outputReference!!)?.use { it.readBytes() },
        )
    }

    @Test
    fun downloadFailureIsSanitizedAndRecreationRetriesTheSameCompletedJob() {
        val signed = "https://openrouter.ai/signed/download?signature=secret"
        val job = completedJob(unsignedUrls = emptyList(), signedUrls = listOf(signed))
        service.submitBlock = { _, _ -> job }
        service.downloadBlock = { _, _ -> throw IOException("HTTP 500: storage full\nsecret") }
        val handle = SavedStateHandle()
        val runner = newRunner(handle = handle)
        runner.start(request(), "sk-test", VideoGenerationOwner("chat-error", 6))

        assertEquals(
            VideoGenerationError.DownloadFailed("HTTP 500: storage full secret"),
            runner.state.value.error,
        )
        assertNull(runner.state.value.outputReference)
        assertTrue(runner.state.value.resumable)
        assertEquals(listOf(videoContentUrl(job.pollingUrl)), service.downloadCalls)
        assertSavedStateExcludes(handle, "sk-test", signed)
        val recreated = newRunner(handle = handle)
        assertEquals(VideoGenerationPhase.Idle, recreated.state.value.phase)
        assertEquals(VideoJobStatus.completed, recreated.state.value.jobStatus)
        assertTrue(recreated.state.value.resumable)
        assertEquals(1, service.submitCalls.size)
        assertTrue(service.statusCalls.isEmpty())
        assertEquals(1, service.downloadCalls.size)
        service.downloadBlock = { _, output -> output.write(1) }

        recreated.resume("sk-test")

        assertEquals(VideoGenerationPhase.Completed, recreated.state.value.phase)
        assertEquals(1, service.submitCalls.size)
        assertTrue(service.statusCalls.isEmpty())
        assertEquals(2, service.downloadCalls.size)
    }

    @Test
    fun statusFailureResumesTheSameJobWithoutSubmittingAgain() {
        var attempts = 0
        service.submitBlock = { _, _ -> pendingJob() }
        service.statusBlock = {
            attempts++
            if (attempts == 1) throw IOException("Unavailable") else completedJob()
        }
        val runner = newRunner()
        val owner = VideoGenerationOwner("chat-status-retry", 3)
        runner.start(request(), "sk-test", owner)

        assertEquals(VideoGenerationError.RequestFailed("Unavailable"), runner.state.value.error)
        assertEquals(VideoGenerationPhase.Idle, runner.state.value.phase)
        assertTrue(runner.state.value.resumable)
        assertEquals(VideoJobStatus.pending, runner.state.value.jobStatus)
        assertEquals(1, service.submitCalls.size)
        assertEquals(1, service.statusCalls.size)

        runner.resume("sk-test")

        assertEquals(VideoGenerationPhase.Completed, runner.state.value.phase)
        assertEquals(owner, runner.state.value.owner)
        assertEquals(1, service.submitCalls.size)
        assertEquals(2, service.statusCalls.size)
    }

    @Test
    fun terminalRemoteOutcomesShowErrorsAndAllowANewJob() {
        listOf(
            VideoJobStatus.failed,
            VideoJobStatus.cancelled,
            VideoJobStatus.expired,
        ).forEach { status ->
            service.reset()
            val keys = iterator {
                yield(UUID(0, 30))
                yield(UUID(0, 31))
            }
            service.submitBlock = { _, _ -> completedJob(status = status, error = "Server detail") }
            val handle = SavedStateHandle()
            val runner = newRunner(handle = handle, uuidSupplier = { keys.next() })
            val owner = VideoGenerationOwner("chat-terminal", 2)
            runner.start(request(), "sk-test", owner)

            assertEquals(
                VideoGenerationError.JobEnded(status, "Server detail"),
                runner.state.value.error,
            )
            assertEquals(VideoGenerationPhase.Idle, runner.state.value.phase)
            assertTrue(runner.state.value.resumable)
            assertTrue(service.downloadCalls.isEmpty())

            val recreated = newRunner(handle = handle, uuidSupplier = { keys.next() })
            assertTrue(recreated.state.value.resumable)
            assertEquals(request(), recreated.state.value.request)
            assertEquals(owner, recreated.state.value.owner)
            service.submitBlock = { _, _ -> completedJob() }
            recreated.start(request(), "sk-test", owner)

            assertEquals(VideoGenerationPhase.Completed, recreated.state.value.phase)
            assertEquals(2, service.submitCalls.size)
            assertNotEquals(
                service.submitCalls[0].idempotencyKey,
                service.submitCalls[1].idempotencyKey,
            )
        }
    }

    @Test
    fun stopCancelsTheOngoingStatusCall() {
        var cancelled = false
        service.submitBlock = { _, _ -> pendingJob() }
        service.statusBlock = {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        val runner = newRunner()
        runner.start(request(), "sk-test", VideoGenerationOwner("chat-status-stop", 1))
        assertEquals(VideoGenerationPhase.Polling, runner.state.value.phase)

        runner.stop()

        assertTrue(cancelled)
        assertEquals(VideoGenerationPhase.Idle, runner.state.value.phase)
        assertTrue(runner.state.value.resumable)
        assertEquals(1, service.submitCalls.size)
        assertEquals(1, service.statusCalls.size)
    }

    @Test
    fun changedRequestDeletesOnlyThePreviousOwnedOutputAndUsesANewKey() {
        val handle = SavedStateHandle()
        val keys = iterator {
            yield(UUID(0, 66))
            yield(UUID(0, 67))
        }
        service.submitBlock = { _, _ -> completedJob() }
        val unrelated = attachments.save("image/png", byteArrayOf(9))
        val runner = newRunner(handle = handle, uuidSupplier = { keys.next() })
        val owner = VideoGenerationOwner("chat-edit", 4)
        runner.start(request(), "sk-test", owner)
        val firstReference = runner.state.value.outputReference!!
        val changedRequest = request().copy(prompt = "Edited prompt")

        runner.start(changedRequest, "sk-test", owner)

        val secondReference = runner.state.value.outputReference!!
        assertNotEquals(firstReference, secondReference)
        assertNull(attachments.openInput(firstReference))
        assertArrayEquals(byteArrayOf(9), attachments.openInput(unrelated)?.use { it.readBytes() })
        assertEquals(changedRequest, runner.state.value.request)
        assertEquals(2, service.submitCalls.size)
        assertNotEquals(
            service.submitCalls[0].idempotencyKey,
            service.submitCalls[1].idempotencyKey,
        )
        assertSavedStateExcludes(handle, firstReference)
    }

    @Test
    fun recreationDropsACompletedOutputWhoseAttachmentIsMissing() {
        val handle = SavedStateHandle()
        service.submitBlock = { _, _ -> completedJob() }
        val first = newRunner(handle = handle)
        val owner = VideoGenerationOwner("chat-missing-output", 5)
        first.start(request(), "sk-test", owner, "Recovered Model")
        val reference = first.state.value.outputReference!!
        attachments.delete(listOf(reference))

        val recreated = newRunner(handle = handle)

        val restored = recreated.state.value
        assertEquals(VideoGenerationPhase.Idle, restored.phase)
        assertNull(restored.outputReference)
        assertFalse(restored.hasOwnedOutput)
        assertFalse(restored.resumable)
        assertEquals(request(), restored.request)
        assertEquals(owner, restored.owner)
        assertEquals("Recovered Model", restored.modelName)
        assertEquals(1, service.submitCalls.size)
        assertEquals(1, service.downloadCalls.size)
        assertSavedStateExcludes(handle, reference, "sk-test")
    }

    @Test
    fun cancellationAfterDownloadCommitDeletesOutputAndRetainsCompletedJob() {
        val dispatcher = CancelOnResumeDispatcher()
        try {
            val handle = SavedStateHandle()
            lateinit var runner: VideoGenerationRunner
            service.submitBlock = { _, _ -> completedJob() }
            service.downloadBlock = { _, output ->
                output.write(1)
                dispatcher.beforeResume = { runner.stop() }
            }
            runner = newRunner(
                handle = handle,
                storageDispatcher = Dispatchers.IO,
                workDispatcher = dispatcher,
            )
            runner.start(request(), "sk-test", VideoGenerationOwner("chat-commit-race", 1))

            assertTrue(dispatcher.resumeHandled.await(5, TimeUnit.SECONDS))
            assertEquals(VideoGenerationPhase.Idle, runner.state.value.phase)
            assertTrue(runner.state.value.resumable)
            assertEquals(VideoJobStatus.completed, runner.state.value.jobStatus)
            assertNull(runner.state.value.outputReference)
            assertTrue(directory.listFiles().orEmpty().isEmpty())
            assertEquals(1, service.submitCalls.size)
            assertEquals(1, service.downloadCalls.size)
            assertTrue(handle.savedJson().contains("\"status\":\"completed\""))
            service.downloadBlock = { _, output -> output.write(2) }

            runner.resume("sk-test")
            awaitPhase(runner, VideoGenerationPhase.Completed)

            assertEquals(1, service.submitCalls.size)
            assertTrue(service.statusCalls.isEmpty())
            assertEquals(2, service.downloadCalls.size)
            assertArrayEquals(
                byteArrayOf(2),
                attachments.openInput(runner.state.value.outputReference!!)?.use { it.readBytes() },
            )
        } finally {
            dispatcher.close()
        }
    }

    private fun newRunner(
        handle: SavedStateHandle = SavedStateHandle(),
        uuidSupplier: () -> UUID = { UUID(0, 1) },
        clock: () -> Long = { 123_456L },
        pollDelay: suspend (Long) -> Unit = {},
        storageDispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
        workDispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    ): VideoGenerationRunner {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        scopes += scope
        return VideoGenerationRunner(
            service = service,
            attachments = attachments,
            scope = scope,
            savedStateHandle = handle,
            storageDispatcher = storageDispatcher,
            workDispatcher = workDispatcher,
            pollDelay = pollDelay,
            uuidSupplier = uuidSupplier,
            clock = clock,
        )
    }

    private fun request() = VideoGenerationRequest(
        model = "vendor/video",
        prompt = "A fox in snow",
        parameters = mapOf("duration" to JsonPrimitive(8L)),
    )

    private fun validationError(block: () -> Unit): VideoGenerationError =
        assertThrows(VideoRequestValidationException::class.java, block).error

    private fun awaitPhase(runner: VideoGenerationRunner, phase: VideoGenerationPhase) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (runner.state.value.phase != phase && System.nanoTime() < deadline) {
            Thread.sleep(10)
        }
        assertEquals(phase, runner.state.value.phase)
    }

    private fun SavedStateHandle.savedJson(): String {
        val key = keys().single()
        return get<String>(key)!!
    }

    private fun assertSavedStateExcludes(handle: SavedStateHandle, vararg values: String) {
        val saved = handle.savedJson()
        values.forEach { value -> assertFalse(saved.contains(value)) }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte ->
            String.format(Locale.ROOT, "%02x", byte.toInt() and 0xff)
        }

    private class CancelOnResumeDispatcher : CoroutineDispatcher() {
        private val executor = Executors.newSingleThreadExecutor()
        val resumeHandled = CountDownLatch(1)

        @Volatile
        var beforeResume: (() -> Unit)? = null

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            executor.execute {
                val action = beforeResume
                if (action != null) beforeResume = null
                try {
                    action?.invoke()
                    block.run()
                } finally {
                    if (action != null) resumeHandled.countDown()
                }
            }
        }

        fun close() {
            executor.shutdownNow()
        }
    }

    private class FakeVideoGenerationService : VideoGenerationService {
        data class SubmitCall(
            val apiKey: String,
            val request: VideoGenerationRequest,
            val idempotencyKey: String,
        )

        val submitCalls = mutableListOf<SubmitCall>()
        val statusCalls = mutableListOf<String>()
        val downloadCalls = mutableListOf<String>()
        var submitBlock: suspend (VideoGenerationRequest, String) -> VideoJob = { _, _ -> pendingJob() }
        var statusBlock: suspend (String) -> VideoJob = { completedJob() }
        var downloadBlock: suspend (String, OutputStream) -> Unit = { _, output -> output.write(1) }

        override suspend fun submit(
            apiKey: String,
            request: VideoGenerationRequest,
            idempotencyKey: String,
        ): VideoJob {
            submitCalls += SubmitCall(apiKey, request, idempotencyKey)
            return submitBlock(request, idempotencyKey)
        }

        override suspend fun status(apiKey: String, pollingUrl: String): VideoJob {
            statusCalls += pollingUrl
            return statusBlock(pollingUrl)
        }

        override suspend fun download(apiKey: String, contentUrl: String, output: OutputStream) {
            downloadCalls += contentUrl
            downloadBlock(contentUrl, output)
        }

        fun reset() {
            submitCalls.clear()
            statusCalls.clear()
            downloadCalls.clear()
            submitBlock = { _, _ -> pendingJob() }
            statusBlock = { completedJob() }
            downloadBlock = { _, output -> output.write(1) }
        }
    }

    private companion object {
        fun videoModel(
            id: String = "vendor/video",
            parameters: Map<String, ParameterDescriptor> = defaultParameters(),
        ): OpenRouterModel = OpenRouterModel(
            id = id,
            name = id,
            supportedParameters = listOf("temperature", "tools", "top_p"),
            architecture = ModelArchitecture(
                inputModalities = listOf("text"),
                outputModalities = listOf("video"),
            ),
            endpoints = listOf("/api/v1/videos"),
            videoGeneration = VideoGenerationCapabilities(
                requiredInputModalities = listOf("text"),
                allowedPassthroughParameters = listOf("provider", "zdr"),
                outputModalities = listOf(
                    ModalityDescriptor(type = "video", supportedParameters = parameters),
                ),
            ),
        )

        fun defaultParameters(): Map<String, ParameterDescriptor> = linkedMapOf(
            "duration" to ParameterDescriptor(
                type = "integer",
                default = JsonPrimitive(5),
                min = 1.0,
                max = 10.0,
            ),
            "resolution" to ParameterDescriptor(
                type = "enum",
                values = listOf(JsonPrimitive("720p"), JsonPrimitive("1080p")),
                default = JsonPrimitive("720p"),
            ),
            "generate_audio" to ParameterDescriptor(type = "boolean", default = JsonPrimitive(false)),
            "task" to ParameterDescriptor(
                type = "enum",
                values = listOf(JsonPrimitive("generate"), JsonPrimitive("upscale")),
                default = JsonPrimitive("generate"),
            ),
            "size" to ParameterDescriptor(
                type = "enum",
                values = listOf(JsonPrimitive("small"), JsonPrimitive("large")),
            ),
            "aspect_ratio" to ParameterDescriptor(
                type = "enum",
                values = listOf(JsonPrimitive("16:9"), JsonPrimitive("9:16")),
            ),
        )

        fun pendingJob(
            status: VideoJobStatus = VideoJobStatus.pending,
            progress: Double? = null,
            detail: String? = null,
        ): VideoJob = VideoJob(
            id = "job-1",
            pollingUrl = "https://openrouter.ai/api/v1/videos/job-1",
            status = status,
            statusDetail = detail,
            progress = progress,
        )

        fun completedJob(
            status: VideoJobStatus = VideoJobStatus.completed,
            error: String? = null,
            unsignedUrls: List<String> = listOf("https://openrouter.ai/unsigned/video"),
            signedUrls: List<String> = emptyList(),
        ): VideoJob = VideoJob(
            id = "job-1",
            pollingUrl = "https://openrouter.ai/api/v1/videos/job-1",
            status = status,
            progress = if (status == VideoJobStatus.completed) 100.0 else null,
            error = error,
            unsignedUrls = unsignedUrls,
            urls = signedUrls,
        )
    }
}
