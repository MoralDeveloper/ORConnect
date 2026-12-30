package com.example.aichat.ui.video

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.ModalityDescriptor
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.ModelsTransport
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.models.VideoGenerationCapabilities
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.testSecretCipher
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
class VideoGenerationViewModelTest {
    private val context = RuntimeEnvironment.getApplication()
    private val preferences = context.getSharedPreferences("video-view-model-test", Context.MODE_PRIVATE)
    private val settings = SettingsRepository(preferences, testSecretCipher())
    private val attachments = ChatAttachments(File(context.filesDir, "video-view-model-attachments"))
    private val service = FakeVideoGenerationService()

    @Before
    fun clearFiles() {
        preferences.edit().clear().commit()
        File(context.filesDir, "video-view-model-attachments").deleteRecursively()
        service.reset()
    }

    @Test
    fun catalogKeepsOnlySupportedTextToVideoModelsAndSelectsTheFirst() {
        val emptyInputs = videoModel("vendor/empty", requiredInputs = emptyList())
        val textInputs = videoModel("vendor/text", requiredInputs = listOf("text"))
        val viewModel = newViewModel(
            catalog = {
                listOf(
                    videoModel("vendor/image", requiredInputs = listOf("text", "image")),
                    emptyInputs,
                    videoModel("vendor/null", withCapabilities = false),
                    textInputs,
                    videoModel("vendor/unsupported", supportsVideo = false),
                )
            },
        )

        assertEquals(listOf("vendor/empty", "vendor/text"), viewModel.uiState.value.models.map { it.id })
        assertEquals(emptyInputs, viewModel.uiState.value.selectedModel)
        assertFalse(viewModel.uiState.value.catalogLoading)
        assertNull(viewModel.uiState.value.catalogError)
    }

    @Test
    fun catalogErrorCanBeRetried() {
        var attempts = 0
        val viewModel = newViewModel(
            catalog = {
                attempts++
                if (attempts == 1) throw IOException("Catalog unavailable")
                listOf(videoModel())
            },
        )

        assertEquals("Catalog unavailable", viewModel.uiState.value.catalogError?.detail)
        assertTrue(viewModel.uiState.value.models.isEmpty())

        viewModel.onRetryCatalog()

        assertEquals(2, attempts)
        assertNull(viewModel.uiState.value.catalogError)
        assertEquals(1, viewModel.uiState.value.models.size)
    }

    @Test
    fun modelSelectionDropsIncompatibleValuesAndClearsOldOutput() {
        val first = videoModel("vendor/first")
        val second = videoModel(
            "vendor/second",
            parameters = linkedMapOf(
                "duration" to ParameterDescriptor(type = "integer", min = 1.0, max = 3.0),
                "quality" to ParameterDescriptor(
                    type = "enum",
                    values = listOf(JsonPrimitive("high")),
                ),
            ),
        )
        service.submitBlock = { _, _ -> completedJob() }
        val viewModel = newViewModel(catalog = { listOf(first, second) })
        viewModel.onPromptChange("A train crossing a bridge")
        viewModel.onParameterChange("duration", "8")
        viewModel.onParameterChange("resolution", "720p")
        viewModel.onGenerate()
        assertNotNullReference(viewModel.uiState.value.outputReference)

        viewModel.onModelSelect(second.id)

        val state = viewModel.uiState.value
        assertEquals(second, state.selectedModel)
        assertTrue(state.parameterValues.isEmpty())
        assertNull(state.outputReference)
        assertNull(state.error)
        assertEquals(VideoGenerationPhase.Idle, state.phase)
        assertEquals("A train crossing a bridge", state.prompt)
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
                "provider" to "{" ,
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
    fun generateSubmitsExactAdvertisedParametersWithoutChatFields() {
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
        service.submitBlock = { _, _ -> completedJob() }
        val key = UUID(0, 10)
        val viewModel = newViewModel(catalog = { listOf(model) }, uuidSupplier = { key })
        viewModel.onPromptChange("A whale swimming through clouds")
        viewModel.onParameterChange("duration", "8")
        viewModel.onParameterChange("resolution", "1080p")
        viewModel.onParameterChange("generate_audio", "true")
        viewModel.onParameterChange("task", "generate")
        viewModel.onParameterChange("seed", "42")
        viewModel.onParameterChange("score", "0.5")
        viewModel.onParameterChange("style", "cinematic")

        viewModel.onGenerate()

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
        assertFalse(call.request.parameters.keys.any { it in model.supportedParameters })
        assertFalse(call.request.parameters.containsKey("provider"))
        assertFalse(call.request.parameters.containsKey("zdr"))
    }

    @Test
    fun generateValidatesModelPromptAndSavedKey() {
        val noModel = newViewModel(catalog = { emptyList() })
        noModel.onGenerate()
        assertEquals(VideoGenerationError.ModelRequired, noModel.uiState.value.error)

        val noPrompt = newViewModel()
        noPrompt.onGenerate()
        assertEquals(VideoGenerationError.PromptRequired, noPrompt.uiState.value.error)

        val noKey = newViewModel(apiKey = { "" })
        noKey.onPromptChange("Prompt")
        noKey.onGenerate()
        assertEquals(VideoGenerationError.ApiKeyRequired, noKey.uiState.value.error)
        assertTrue(service.submitCalls.isEmpty())
    }

    @Test
    fun pollingUpdatesStatusDetailAndFractionalProgress() {
        lateinit var viewModel: VideoGenerationViewModel
        val delays = mutableListOf<Long>()
        val delayedStates = mutableListOf<VideoGenerationUiState>()
        var statusCount = 0
        service.submitBlock = { _, _ -> pendingJob(progress = 0.0) }
        service.statusBlock = {
            statusCount++
            if (statusCount == 1) {
                pendingJob(status = VideoJobStatus.in_progress, progress = 50.0, detail = "Rendering")
            } else {
                completedJob()
            }
        }
        viewModel = newViewModel(
            pollDelay = { milliseconds ->
                delays += milliseconds
                delayedStates += viewModel.uiState.value
            },
        )
        viewModel.onPromptChange("Prompt")

        viewModel.onGenerate()

        assertEquals(listOf(15_000L), delays)
        assertEquals(2, service.statusCalls.size)
        val delayed = delayedStates.single()
        assertEquals(VideoGenerationPhase.Polling, delayed.phase)
        assertEquals(VideoJobStatus.in_progress, delayed.jobStatus)
        assertEquals("Rendering", delayed.statusDetail)
        assertEquals(0.5f, delayed.progress)
        assertEquals(VideoGenerationPhase.Completed, viewModel.uiState.value.phase)
    }

    @Test
    fun generateAfterStopResumesWithoutDuplicateSubmit() {
        lateinit var viewModel: VideoGenerationViewModel
        var statusCount = 0
        service.submitBlock = { _, _ -> pendingJob() }
        service.statusBlock = {
            statusCount++
            if (statusCount == 1) pendingJob() else completedJob()
        }
        viewModel = newViewModel(
            pollDelay = {
                viewModel.onStop()
                awaitCancellation()
            },
        )
        viewModel.onPromptChange("Prompt")
        viewModel.onGenerate()

        assertEquals(VideoGenerationPhase.Idle, viewModel.uiState.value.phase)
        assertEquals(1, service.submitCalls.size)
        val originalKey = service.submitCalls.single().idempotencyKey

        viewModel.onParameterChange("resolution", "")
        viewModel.onGenerate()

        assertEquals(1, service.submitCalls.size)
        assertEquals(originalKey, service.submitCalls.single().idempotencyKey)
        assertEquals(2, service.statusCalls.size)
        assertEquals(VideoGenerationPhase.Completed, viewModel.uiState.value.phase)
    }

    @Test
    fun changedInputStartsANewJobAndIdempotencyKey() {
        lateinit var viewModel: VideoGenerationViewModel
        val keys = iterator {
            yield(UUID(0, 20))
            yield(UUID(0, 21))
        }
        service.submitBlock = { _, _ -> pendingJob() }
        var statusCount = 0
        service.statusBlock = {
            statusCount++
            if (statusCount == 1) pendingJob() else completedJob()
        }
        viewModel = newViewModel(
            uuidSupplier = { keys.next() },
            pollDelay = {
                viewModel.onStop()
                awaitCancellation()
            },
        )
        viewModel.onPromptChange("First")
        viewModel.onGenerate()

        viewModel.onPromptChange("Second")
        viewModel.onGenerate()

        assertEquals(2, service.submitCalls.size)
        assertNotEquals(
            service.submitCalls[0].idempotencyKey,
            service.submitCalls[1].idempotencyKey,
        )
        assertEquals("Second", service.submitCalls[1].request.prompt)
    }

    @Test
    fun submitFailureRetriesWithTheSameIdempotencyKey() {
        val key = UUID(0, 25)
        var attempts = 0
        service.submitBlock = { _, _ ->
            attempts++
            if (attempts == 1) throw IOException("Timeout") else completedJob()
        }
        val viewModel = newViewModel(uuidSupplier = { key })
        viewModel.onPromptChange("Prompt")

        viewModel.onGenerate()

        assertEquals(VideoGenerationError.RequestFailed("Timeout"), viewModel.uiState.value.error)
        viewModel.onGenerate()
        assertEquals(VideoGenerationPhase.Completed, viewModel.uiState.value.phase)
        assertEquals(2, service.submitCalls.size)
        assertEquals(listOf(key.toString(), key.toString()), service.submitCalls.map { it.idempotencyKey })
    }

    @Test
    fun statusFailureResumesTheSameJobWithoutSubmittingAgain() {
        val key = UUID(0, 26)
        var attempts = 0
        service.submitBlock = { _, _ -> pendingJob() }
        service.statusBlock = {
            attempts++
            if (attempts == 1) throw IOException("Unavailable") else completedJob()
        }
        val viewModel = newViewModel(uuidSupplier = { key })
        viewModel.onPromptChange("Prompt")

        viewModel.onGenerate()

        assertEquals(VideoGenerationError.RequestFailed("Unavailable"), viewModel.uiState.value.error)
        viewModel.onGenerate()
        assertEquals(VideoGenerationPhase.Completed, viewModel.uiState.value.phase)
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
            service.submitBlock = { _, _ ->
                completedJob(status = status, error = "Server detail")
            }
            val viewModel = newViewModel(uuidSupplier = { keys.next() })
            viewModel.onPromptChange("Prompt")
            viewModel.onGenerate()

            assertEquals(
                VideoGenerationError.JobEnded(status, "Server detail"),
                viewModel.uiState.value.error,
            )
            assertTrue(service.downloadCalls.isEmpty())

            service.submitBlock = { _, _ -> completedJob() }
            viewModel.onGenerate()
            assertEquals(2, service.submitCalls.size)
            assertNotEquals(
                service.submitCalls[0].idempotencyKey,
                service.submitCalls[1].idempotencyKey,
            )
        }
    }

    @Test
    fun completedJobStreamsIntoAnAttachmentAndPrefersUnsignedUrls() {
        val unsigned = "https://openrouter.ai/unsigned/video-first"
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        service.submitBlock = { _, _ -> completedJob(unsignedUrls = listOf(unsigned)) }
        service.downloadBlock = { _, output -> output.write(payload) }
        val viewModel = newViewModel()
        viewModel.onPromptChange("Prompt")

        viewModel.onGenerate()

        val state = viewModel.uiState.value
        assertEquals(VideoGenerationPhase.Completed, state.phase)
        assertEquals(listOf(unsigned), service.downloadCalls)
        val reference = state.outputReference
        assertNotNullReference(reference)
        assertArrayEquals(payload, attachments.openInput(reference!!)?.use { it.readBytes() })
        assertFalse(state.toString().contains(unsigned))
    }

    @Test
    fun completedJobFallsBackToThePollingContentUrl() {
        val job = completedJob(unsignedUrls = emptyList())
        service.submitBlock = { _, _ -> job }
        val viewModel = newViewModel()
        viewModel.onPromptChange("Prompt")

        viewModel.onGenerate()

        assertEquals(listOf(videoContentUrl(job.pollingUrl)), service.downloadCalls)
    }

    @Test
    fun downloadFailureShowsSafeErrorAndRetriesTheSameCompletedJob() {
        val key = UUID(0, 40)
        service.submitBlock = { _, _ -> completedJob() }
        service.downloadBlock = { _, _ -> throw IOException("HTTP 500: storage full\nsecret") }
        val viewModel = newViewModel(uuidSupplier = { key })
        viewModel.onPromptChange("Prompt")
        viewModel.onGenerate()

        assertEquals(
            VideoGenerationError.DownloadFailed("HTTP 500: storage full secret"),
            viewModel.uiState.value.error,
        )
        assertNull(viewModel.uiState.value.outputReference)

        service.downloadBlock = { _, output -> output.write(1) }
        viewModel.onGenerate()
        assertEquals(1, service.submitCalls.size)
        assertEquals(key.toString(), service.submitCalls.single().idempotencyKey)
        assertEquals(2, service.downloadCalls.size)
        assertEquals(VideoGenerationPhase.Completed, viewModel.uiState.value.phase)
    }

    @Test
    fun stopDuringDownloadCancelsAndResumeDoesNotSubmitAgain() {
        val downloadStarted = CountDownLatch(1)
        val downloadCancelled = CountDownLatch(1)
        val downloadFinished = CountDownLatch(1)
        service.submitBlock = { _, _ -> completedJob() }
        service.downloadBlock = { _, _ ->
            downloadStarted.countDown()
            try {
                awaitCancellation()
            } finally {
                downloadCancelled.countDown()
            }
        }
        val viewModel = newViewModel(storageDispatcher = Dispatchers.IO)
        awaitCondition(viewModel) { it.selectedModel != null }
        viewModel.onPromptChange("Prompt")
        viewModel.onGenerate()
        assertTrue(viewModel.uiState.value.toString(), downloadStarted.await(5, TimeUnit.SECONDS))

        viewModel.onStop()

        assertTrue(downloadCancelled.await(5, TimeUnit.SECONDS))
        assertEquals(VideoGenerationPhase.Idle, viewModel.uiState.value.phase)
        assertEquals(1, service.submitCalls.size)

        service.downloadBlock = { _, output ->
            output.write(7)
            downloadFinished.countDown()
        }
        viewModel.onGenerate()

        assertTrue(downloadFinished.await(5, TimeUnit.SECONDS))
        awaitPhase(viewModel, VideoGenerationPhase.Completed)
        assertEquals(1, service.submitCalls.size)
        assertTrue(service.statusCalls.isEmpty())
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
        val viewModel = newViewModel()
        viewModel.onPromptChange("Prompt")
        viewModel.onGenerate()
        assertEquals(VideoGenerationPhase.Polling, viewModel.uiState.value.phase)

        viewModel.onStop()

        assertTrue(cancelled)
        assertEquals(1, service.submitCalls.size)
        assertEquals(VideoGenerationPhase.Idle, viewModel.uiState.value.phase)
    }

    @Test
    fun recreationAfterSubmitFailureRestoresRequestAndReusesKeyAndTimestamp() {
        val handle = SavedStateHandle()
        val key = UUID(0, 50)
        val apiKey = "sk-submit-recreation-secret"
        val signedUrl = "https://openrouter.ai/signed/submit?signature=submit-secret"
        val createdAt = 123_456L
        var now = createdAt
        var attempts = 0
        val model = videoModel(
            parameters = defaultParameters() + mapOf(
                "score" to ParameterDescriptor(type = "number"),
                "style" to ParameterDescriptor(type = "string"),
            ),
        )
        val catalog: suspend () -> List<OpenRouterModel> = { listOf(model) }
        service.submitBlock = { _, _ ->
            attempts++
            if (attempts == 1) {
                throw IOException("Timeout")
            } else {
                completedJob(unsignedUrls = emptyList(), signedUrls = listOf(signedUrl))
            }
        }
        val first = newViewModel(
            catalog = catalog,
            apiKey = { apiKey },
            uuidSupplier = { key },
            savedStateHandle = handle,
            clock = { now },
        )
        first.onPromptChange("  A fox in snow  ")
        first.onParameterChange("duration", "8")
        first.onParameterChange("resolution", "1080p")
        first.onParameterChange("generate_audio", "true")
        first.onParameterChange("score", "0.5")
        first.onParameterChange("style", "cinematic")

        first.onGenerate()

        assertEquals(VideoGenerationError.RequestFailed("Timeout"), first.uiState.value.error)
        val originalRequest = service.submitCalls.single().request
        assertEquals(createdAt, handle.activeCreatedAt())
        assertSavedStateExcludes(handle, apiKey, signedUrl)
        now = 999_999L
        val recreated = newViewModel(
            catalog = catalog,
            apiKey = { apiKey },
            uuidSupplier = { UUID(0, 999) },
            savedStateHandle = handle,
            clock = { now },
        )

        val restored = recreated.uiState.value
        assertEquals(VideoGenerationPhase.Idle, restored.phase)
        assertEquals("  A fox in snow  ", restored.prompt)
        assertEquals(model.id, restored.selectedModel?.id)
        assertEquals(
            mapOf(
                "duration" to "8",
                "resolution" to "1080p",
                "generate_audio" to "true",
                "score" to "0.5",
                "style" to "cinematic",
            ),
            restored.parameterValues,
        )
        assertEquals(createdAt, handle.activeCreatedAt())
        assertEquals(1, service.submitCalls.size)
        assertTrue(service.statusCalls.isEmpty())
        assertTrue(service.downloadCalls.isEmpty())

        recreated.onGenerate()

        assertEquals(VideoGenerationPhase.Completed, recreated.uiState.value.phase)
        assertEquals(2, service.submitCalls.size)
        assertEquals(originalRequest, service.submitCalls[1].request)
        assertEquals(
            listOf(key.toString(), key.toString()),
            service.submitCalls.map { it.idempotencyKey },
        )
        assertSavedStateExcludes(handle, apiKey, signedUrl, "idempotencyKey")
    }

    @Test
    fun recreationAfterStopResumesPendingJobWithoutDuplicateSubmit() {
        val handle = SavedStateHandle()
        val key = UUID(0, 51)
        val apiKey = "sk-stop-recreation-secret"
        val signedUrl = "https://openrouter.ai/signed/stop?signature=stop-secret"
        lateinit var first: VideoGenerationViewModel
        service.submitBlock = { _, _ -> pendingJob(signedUrls = listOf(signedUrl)) }
        service.statusBlock = { pendingJob(signedUrls = listOf(signedUrl)) }
        first = newViewModel(
            apiKey = { apiKey },
            uuidSupplier = { key },
            savedStateHandle = handle,
            pollDelay = {
                first.onStop()
                awaitCancellation()
            },
        )
        first.onPromptChange("Stopped prompt")
        first.onGenerate()

        assertEquals(VideoGenerationPhase.Idle, first.uiState.value.phase)
        assertEquals(1, service.submitCalls.size)
        assertEquals(1, service.statusCalls.size)
        assertTrue(handle.savedJson().contains(key.toString()))
        assertSavedStateExcludes(handle, apiKey, signedUrl)
        service.statusBlock = { completedJob(signedUrls = listOf(signedUrl)) }
        val recreated = newViewModel(
            apiKey = { apiKey },
            uuidSupplier = { UUID(0, 1_000) },
            savedStateHandle = handle,
        )

        assertEquals(VideoGenerationPhase.Idle, recreated.uiState.value.phase)
        assertEquals("Stopped prompt", recreated.uiState.value.prompt)
        assertEquals(1, service.submitCalls.size)
        assertEquals(1, service.statusCalls.size)
        assertTrue(service.downloadCalls.isEmpty())

        recreated.onGenerate()

        assertEquals(VideoGenerationPhase.Completed, recreated.uiState.value.phase)
        assertEquals(1, service.submitCalls.size)
        assertEquals(2, service.statusCalls.size)
        assertSavedStateExcludes(handle, apiKey, signedUrl, key.toString())
    }

    @Test
    fun recreationAfterDownloadFailureRetriesCompletedJobWithContentUrlFallback() {
        val handle = SavedStateHandle()
        val key = UUID(0, 52)
        val apiKey = "sk-download-recreation-secret"
        val signedUrl = "https://openrouter.ai/signed/download?signature=download-secret"
        val job = completedJob(unsignedUrls = emptyList(), signedUrls = listOf(signedUrl))
        val contentUrl = videoContentUrl(job.pollingUrl)
        service.submitBlock = { _, _ -> job }
        service.downloadBlock = { _, _ -> throw IOException("Storage full") }
        val first = newViewModel(
            apiKey = { apiKey },
            uuidSupplier = { key },
            savedStateHandle = handle,
        )
        first.onPromptChange("Download recovery")
        first.onParameterChange("generate_audio", "false")
        first.onGenerate()

        assertEquals(VideoGenerationPhase.Idle, first.uiState.value.phase)
        assertEquals(listOf(contentUrl), service.downloadCalls)
        assertSavedStateExcludes(handle, apiKey, signedUrl)
        val recreated = newViewModel(
            apiKey = { apiKey },
            uuidSupplier = { UUID(0, 1_001) },
            savedStateHandle = handle,
        )

        val restored = recreated.uiState.value
        assertEquals(VideoGenerationPhase.Idle, restored.phase)
        assertEquals(VideoJobStatus.completed, restored.jobStatus)
        assertEquals("Download recovery", restored.prompt)
        assertEquals("false", restored.parameterValues["generate_audio"])
        assertEquals(1, service.submitCalls.size)
        assertTrue(service.statusCalls.isEmpty())
        assertEquals(1, service.downloadCalls.size)
        service.downloadBlock = { _, output -> output.write(7) }

        recreated.onGenerate()

        assertEquals(VideoGenerationPhase.Completed, recreated.uiState.value.phase)
        assertEquals(1, service.submitCalls.size)
        assertTrue(service.statusCalls.isEmpty())
        assertEquals(listOf(contentUrl, contentUrl), service.downloadCalls)
        assertSavedStateExcludes(handle, apiKey, signedUrl, key.toString())
    }

    @Test
    fun recreationAfterSuccessRestoresCompletedOutputAndDropsMissingAttachment() {
        val handle = SavedStateHandle()
        val key = UUID(0, 53)
        val apiKey = "sk-success-recreation-secret"
        val signedUrl = "https://openrouter.ai/signed/success?signature=success-secret"
        val unsignedUrl = "https://openrouter.ai/unsigned/success"
        val other = videoModel("vendor/other")
        val selected = videoModel("vendor/selected")
        val catalog: suspend () -> List<OpenRouterModel> = { listOf(other, selected) }
        service.submitBlock = { _, _ ->
            completedJob(unsignedUrls = listOf(unsignedUrl), signedUrls = listOf(signedUrl))
        }
        val first = newViewModel(
            catalog = catalog,
            apiKey = { apiKey },
            uuidSupplier = { key },
            savedStateHandle = handle,
        )
        first.onModelSelect(selected.id)
        first.onPromptChange("Completed prompt")
        first.onParameterChange("duration", "7")
        first.onParameterChange("resolution", "1080p")
        first.onGenerate()

        assertEquals(VideoGenerationPhase.Completed, first.uiState.value.phase)
        val reference = first.uiState.value.outputReference!!
        assertNotNullReference(reference)
        val saved = handle.savedJson()
        assertTrue(saved.contains(reference))
        assertSavedStateExcludes(handle, apiKey, signedUrl, key.toString(), "idempotencyKey")
        val recreated = newViewModel(
            catalog = catalog,
            apiKey = { apiKey },
            uuidSupplier = { UUID(0, 1_002) },
            savedStateHandle = handle,
        )

        val restored = recreated.uiState.value
        assertEquals(VideoGenerationPhase.Completed, restored.phase)
        assertEquals(reference, restored.outputReference)
        assertEquals("Completed prompt", restored.prompt)
        assertEquals(selected.id, restored.selectedModel?.id)
        assertEquals(
            mapOf("duration" to "7", "resolution" to "1080p"),
            restored.parameterValues,
        )
        assertEquals(VideoJobStatus.completed, restored.jobStatus)
        assertEquals(1.0f, restored.progress)
        assertNotNullReference(restored.outputReference)
        assertEquals(1, service.submitCalls.size)
        assertTrue(service.statusCalls.isEmpty())
        assertEquals(1, service.downloadCalls.size)
        assertSavedStateExcludes(handle, apiKey, signedUrl, key.toString())

        attachments.delete(listOf(reference))
        val afterMissing = newViewModel(
            catalog = catalog,
            apiKey = { apiKey },
            savedStateHandle = handle,
        )

        assertEquals(VideoGenerationPhase.Idle, afterMissing.uiState.value.phase)
        assertNull(afterMissing.uiState.value.outputReference)
        assertEquals("Completed prompt", afterMissing.uiState.value.prompt)
        assertEquals(selected.id, afterMissing.uiState.value.selectedModel?.id)
        assertFalse(handle.savedJson().contains(reference))
        assertEquals(1, service.submitCalls.size)
        assertEquals(1, service.downloadCalls.size)
        assertSavedStateExcludes(handle, apiKey, signedUrl, key.toString())
    }

    @Test
    fun whitespacePromptEditCancelsWorkAndResumesCanonicalJobAfterRecreation() {
        val handle = SavedStateHandle()
        val key = UUID(0, 60)
        lateinit var first: VideoGenerationViewModel
        service.submitBlock = { _, _ -> pendingJob() }
        service.statusBlock = { pendingJob() }
        first = newViewModel(
            apiKey = { "sk-test" },
            uuidSupplier = { key },
            savedStateHandle = handle,
            pollDelay = {
                first.onPromptChange("Prompt ")
                awaitCancellation()
            },
        )
        first.onPromptChange("Prompt")
        first.onGenerate()

        assertEquals(VideoGenerationPhase.Idle, first.uiState.value.phase)
        assertEquals("Prompt ", first.uiState.value.prompt)
        assertEquals(1, service.submitCalls.size)
        assertEquals(1, service.statusCalls.size)
        assertEquals(key.toString(), handle.activeValue("idempotencyKey").jsonPrimitive.content)
        service.statusBlock = { completedJob() }
        val recreated = newViewModel(
            apiKey = { "sk-test" },
            uuidSupplier = { UUID(0, 600) },
            savedStateHandle = handle,
        )

        assertEquals(VideoGenerationPhase.Idle, recreated.uiState.value.phase)
        assertEquals("Prompt ", recreated.uiState.value.prompt)
        recreated.onGenerate()

        assertEquals(VideoGenerationPhase.Completed, recreated.uiState.value.phase)
        assertEquals(1, service.submitCalls.size)
        assertEquals(2, service.statusCalls.size)
    }

    @Test
    fun integerFormattingEditRestoresRawValueAndResumesTheSameJob() {
        val handle = SavedStateHandle()
        val key = UUID(0, 61)
        lateinit var first: VideoGenerationViewModel
        service.submitBlock = { _, _ -> pendingJob() }
        service.statusBlock = { pendingJob() }
        first = newViewModel(
            uuidSupplier = { key },
            savedStateHandle = handle,
            pollDelay = {
                first.onStop()
                awaitCancellation()
            },
        )
        first.onPromptChange("Prompt")
        first.onParameterChange("duration", "8")
        first.onGenerate()
        first.onParameterChange("duration", "08")

        assertEquals(key.toString(), handle.activeValue("idempotencyKey").jsonPrimitive.content)
        assertTrue(handle.savedJson().contains("\"08\""))
        service.statusBlock = { completedJob() }
        val recreated = newViewModel(
            uuidSupplier = { UUID(0, 601) },
            savedStateHandle = handle,
        )

        assertEquals("08", recreated.uiState.value.parameterValues["duration"])
        recreated.onGenerate()

        assertEquals(VideoGenerationPhase.Completed, recreated.uiState.value.phase)
        assertEquals(1, service.submitCalls.size)
        assertEquals(2, service.statusCalls.size)
    }

    @Test
    fun modelEditRetainsActiveUntilCanonicalComparisonThenUsesANewKey() {
        val handle = SavedStateHandle()
        val firstKey = UUID(0, 62)
        val secondKey = UUID(0, 63)
        val keys = iterator {
            yield(firstKey)
            yield(secondKey)
        }
        val firstModel = videoModel("vendor/first")
        val secondModel = videoModel("vendor/second")
        lateinit var viewModel: VideoGenerationViewModel
        service.submitBlock = { _, _ -> pendingJob() }
        service.statusBlock = { pendingJob() }
        viewModel = newViewModel(
            catalog = { listOf(firstModel, secondModel) },
            uuidSupplier = { keys.next() },
            savedStateHandle = handle,
            pollDelay = {
                viewModel.onStop()
                awaitCancellation()
            },
        )
        viewModel.onPromptChange("Prompt")
        viewModel.onGenerate()
        viewModel.onModelSelect(secondModel.id)

        assertEquals(firstModel.id, handle.activeValue("request").jsonObject.getValue("model").jsonPrimitive.content)
        assertEquals(firstKey.toString(), handle.activeValue("idempotencyKey").jsonPrimitive.content)
        assertEquals(
            secondModel.id,
            Json.parseToJsonElement(handle.savedJson()).jsonObject.getValue("selectedModelId").jsonPrimitive.content,
        )
        viewModel.onGenerate()

        assertEquals(2, service.submitCalls.size)
        assertEquals(secondModel.id, service.submitCalls[1].request.model)
        assertEquals(firstKey.toString(), service.submitCalls[0].idempotencyKey)
        assertEquals(secondKey.toString(), service.submitCalls[1].idempotencyKey)
    }

    @Test
    fun credentialRotationClearsMatchingActiveAndRequiresAnotherGenerate() {
        val handle = SavedStateHandle()
        val oldApiKey = "sk-old-credential-secret"
        val newApiKey = "sk-new-credential-secret"
        val firstKey = UUID(0, 64)
        val secondKey = UUID(0, 65)
        val keys = iterator {
            yield(firstKey)
            yield(secondKey)
        }
        service.submitBlock = { _, _ ->
            if (service.submitCalls.size == 1) {
                throw IOException("Offline")
            } else {
                completedJob()
            }
        }
        val first = newViewModel(
            apiKey = { oldApiKey },
            uuidSupplier = { keys.next() },
            savedStateHandle = handle,
        )
        first.onPromptChange("Prompt")
        first.onGenerate()

        val fingerprint = handle.activeValue("apiKeyFingerprint").jsonPrimitive.content
        assertEquals(sha256(oldApiKey), fingerprint)
        assertSavedStateExcludes(handle, oldApiKey, newApiKey)
        val recreated = newViewModel(
            apiKey = { newApiKey },
            uuidSupplier = { keys.next() },
            savedStateHandle = handle,
        )
        recreated.onGenerate()

        assertEquals(VideoGenerationError.CredentialChanged, recreated.uiState.value.error)
        assertEquals(VideoGenerationPhase.Idle, recreated.uiState.value.phase)
        assertEquals(1, service.submitCalls.size)
        assertTrue(service.statusCalls.isEmpty())
        assertTrue(service.downloadCalls.isEmpty())
        assertFalse(handle.savedJson().contains(fingerprint))
        assertSavedStateExcludes(handle, oldApiKey, newApiKey)
        recreated.onGenerate()

        assertEquals(VideoGenerationPhase.Completed, recreated.uiState.value.phase)
        assertEquals(2, service.submitCalls.size)
        assertEquals(listOf(oldApiKey, newApiKey), service.submitCalls.map { it.apiKey })
        assertEquals(firstKey.toString(), service.submitCalls[0].idempotencyKey)
        assertEquals(secondKey.toString(), service.submitCalls[1].idempotencyKey)
        assertSavedStateExcludes(handle, oldApiKey, newApiKey)
    }

    @Test
    fun editAfterCompletionDeletesOnlyTheOwnedVideoOutput() {
        val handle = SavedStateHandle()
        val firstKey = UUID(0, 66)
        val secondKey = UUID(0, 67)
        val keys = iterator {
            yield(firstKey)
            yield(secondKey)
        }
        val chatReference = attachments.save("image/png", byteArrayOf(9))
        service.submitBlock = { _, _ -> completedJob() }
        val first = newViewModel(
            uuidSupplier = { keys.next() },
            savedStateHandle = handle,
        )
        first.onPromptChange("Original")
        first.onGenerate()
        val reference = first.uiState.value.outputReference!!
        assertNotNullReference(reference)
        first.onPromptChange("Edited")

        assertNull(attachments.openInput(reference))
        assertArrayEquals(
            byteArrayOf(9),
            attachments.openInput(chatReference)?.use { it.readBytes() },
        )
        assertNull(first.uiState.value.outputReference)
        assertFalse(handle.savedJson().contains(reference))
        val recreated = newViewModel(
            uuidSupplier = { keys.next() },
            savedStateHandle = handle,
        )

        assertEquals(VideoGenerationPhase.Idle, recreated.uiState.value.phase)
        assertNull(recreated.uiState.value.outputReference)
        assertEquals("Edited", recreated.uiState.value.prompt)
        recreated.onGenerate()

        assertEquals(2, service.submitCalls.size)
        assertEquals(firstKey.toString(), service.submitCalls[0].idempotencyKey)
        assertEquals(secondKey.toString(), service.submitCalls[1].idempotencyKey)
        assertArrayEquals(
            byteArrayOf(9),
            attachments.openInput(chatReference)?.use { it.readBytes() },
        )
    }

    @Test
    fun newGenerationDeletesThePreviousCompletedOutput() {
        val handle = SavedStateHandle()
        val firstKey = UUID(0, 68)
        val secondKey = UUID(0, 69)
        val keys = iterator {
            yield(firstKey)
            yield(secondKey)
        }
        service.submitBlock = { _, _ -> completedJob() }
        val viewModel = newViewModel(
            uuidSupplier = { keys.next() },
            savedStateHandle = handle,
        )
        viewModel.onPromptChange("Prompt")
        viewModel.onGenerate()
        val firstReference = viewModel.uiState.value.outputReference!!
        viewModel.onGenerate()

        val secondReference = viewModel.uiState.value.outputReference!!
        assertNotEquals(firstReference, secondReference)
        assertNull(attachments.openInput(firstReference))
        assertNotNullReference(secondReference)
        assertFalse(handle.savedJson().contains(firstReference))
        assertEquals(2, service.submitCalls.size)
        assertEquals(firstKey.toString(), service.submitCalls[0].idempotencyKey)
        assertEquals(secondKey.toString(), service.submitCalls[1].idempotencyKey)
    }

    @Test
    fun finalViewModelClearDeletesTheOwnedCompletedOutput() {
        service.submitBlock = { _, _ -> completedJob() }
        val viewModel = newViewModel()
        viewModel.onPromptChange("Prompt")
        viewModel.onGenerate()
        val reference = viewModel.uiState.value.outputReference!!
        val clear = VideoGenerationViewModel::class.java.getDeclaredMethod("onCleared")
        clear.isAccessible = true

        clear.invoke(viewModel)

        assertNull(attachments.openInput(reference))
    }

    @Test
    fun cancellationAfterDownloadCommitDeletesOutputAndRetainsCompletedJob() {
        val handle = SavedStateHandle()
        val dispatcher = CancelOnResumeDispatcher()
        try {
            lateinit var viewModel: VideoGenerationViewModel
            service.submitBlock = { _, _ -> completedJob() }
            service.downloadBlock = { _, output ->
                output.write(1)
                dispatcher.beforeResume = { viewModel.onStop() }
            }
            viewModel = newViewModel(
                savedStateHandle = handle,
                storageDispatcher = Dispatchers.IO,
                workDispatcher = dispatcher,
            )
            awaitCondition(viewModel) { it.selectedModel != null }
            viewModel.onPromptChange("Race")
            viewModel.onGenerate()

            assertTrue(dispatcher.resumeHandled.await(5, TimeUnit.SECONDS))
            assertEquals(VideoGenerationPhase.Idle, viewModel.uiState.value.phase)
            assertNull(viewModel.uiState.value.outputReference)
            assertTrue(
                File(context.filesDir, "video-view-model-attachments").listFiles().orEmpty().isEmpty(),
            )
            assertEquals(1, service.submitCalls.size)
            assertEquals(1, service.downloadCalls.size)
            assertTrue(handle.savedJson().contains("\"status\":\"completed\""))
            service.downloadBlock = { _, output -> output.write(2) }
            viewModel.onGenerate()
            awaitPhase(viewModel, VideoGenerationPhase.Completed)

            assertEquals(1, service.submitCalls.size)
            assertEquals(2, service.downloadCalls.size)
            assertNotNullReference(viewModel.uiState.value.outputReference)
        } finally {
            dispatcher.close()
        }
    }

    private fun newViewModel(
        catalog: suspend () -> List<OpenRouterModel> = { listOf(videoModel()) },
        apiKey: () -> String = { "sk-test" },
        uuidSupplier: () -> UUID = { UUID(0, 1) },
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        clock: () -> Long = System::currentTimeMillis,
        pollDelay: suspend (Long) -> Unit = {},
        storageDispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
        workDispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    ): VideoGenerationViewModel = VideoGenerationViewModel(
        modelsRepository = ModelsRepository(settings, NoCatalogTransport),
        settingsRepository = settings,
        service = service,
        attachments = attachments,
        savedStateHandle = savedStateHandle,
        clock = clock,
        storageDispatcher = storageDispatcher,
        pollDelay = pollDelay,
        uuidSupplier = uuidSupplier,
        workDispatcher = workDispatcher,
        loadModels = catalog,
        loadApiKey = apiKey,
    )

    private fun SavedStateHandle.savedJson(): String {
        val key = keys().single()
        return get<String>(key)!!
    }

    private fun SavedStateHandle.activeValue(name: String) = Json.parseToJsonElement(savedJson())
        .jsonObject
        .getValue("activeGeneration")
        .jsonObject
        .getValue(name)

    private fun SavedStateHandle.activeCreatedAt(): Long = activeValue("createdAt")
        .jsonPrimitive
        .content
        .toLong()

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte ->
            String.format(Locale.ROOT, "%02x", byte.toInt() and 0xff)
        }

    private fun assertSavedStateExcludes(handle: SavedStateHandle, vararg values: String) {
        val saved = handle.savedJson()
        values.forEach { value -> assertFalse(saved.contains(value)) }
    }

    private fun awaitPhase(viewModel: VideoGenerationViewModel, phase: VideoGenerationPhase) {
        awaitCondition(viewModel) { it.phase == phase }
        assertEquals(phase, viewModel.uiState.value.phase)
    }

    private fun awaitCondition(
        viewModel: VideoGenerationViewModel,
        predicate: (VideoGenerationUiState) -> Boolean,
    ) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!predicate(viewModel.uiState.value) && System.nanoTime() < deadline) {
            Thread.sleep(10)
        }
        assertTrue(predicate(viewModel.uiState.value))
    }

    private fun validationError(block: () -> Unit): VideoGenerationError =
        assertThrows(VideoRequestValidationException::class.java, block).error

    private fun assertNotNullReference(reference: String?) {
        assertTrue(reference != null)
        val input = attachments.openInput(reference!!)
        assertTrue(input != null)
        input?.close()
    }

    private object NoCatalogTransport : ModelsTransport {
        override suspend fun get(url: String, bearerToken: String?): String =
            error("Unexpected catalog HTTP request")
    }

    private class CancelOnResumeDispatcher : CoroutineDispatcher() {
        private val executor = Executors.newSingleThreadExecutor()
        val resumeHandled = CountDownLatch(1)

        @Volatile
        var beforeResume: (() -> Unit)? = null

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            executor.execute {
                val action = beforeResume
                if (action != null) {
                    beforeResume = null
                    action()
                }
                try {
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
            requiredInputs: List<String> = listOf("text"),
            supportsVideo: Boolean = true,
            withCapabilities: Boolean = true,
            parameters: Map<String, ParameterDescriptor> = defaultParameters(),
        ): OpenRouterModel = OpenRouterModel(
            id = id,
            name = id,
            supportedParameters = listOf("temperature", "tools", "top_p"),
            architecture = ModelArchitecture(
                inputModalities = listOf("text"),
                outputModalities = if (supportsVideo) listOf("video") else emptyList(),
            ),
            endpoints = if (supportsVideo) listOf("/api/v1/videos") else emptyList(),
            videoGeneration = if (withCapabilities) {
                VideoGenerationCapabilities(
                    requiredInputModalities = requiredInputs,
                    allowedPassthroughParameters = listOf("provider", "zdr"),
                    outputModalities = listOf(
                        ModalityDescriptor(type = "video", supportedParameters = parameters),
                    ),
                )
            } else {
                null
            },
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
            signedUrls: List<String> = emptyList(),
        ): VideoJob = VideoJob(
            id = "job-1",
            pollingUrl = "https://openrouter.ai/api/v1/videos/job-1",
            status = status,
            statusDetail = detail,
            progress = progress,
            urls = signedUrls,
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
