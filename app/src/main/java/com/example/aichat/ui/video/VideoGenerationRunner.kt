package com.example.aichat.ui.video

import androidx.lifecycle.SavedStateHandle
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.video.VideoGenerationRequest
import com.example.aichat.data.video.VideoGenerationService
import com.example.aichat.data.video.VideoJob
import com.example.aichat.data.video.VideoJobStatus
import com.example.aichat.data.video.videoContentUrl
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

class VideoGenerationRunner(
    private val service: VideoGenerationService,
    private val attachments: ChatAttachments,
    private val scope: CoroutineScope,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val storageDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val pollDelay: suspend (Long) -> Unit = { milliseconds -> delay(milliseconds) },
    private val uuidSupplier: () -> UUID = UUID::randomUUID,
    private val clock: () -> Long = System::currentTimeMillis,
    private val savedStateKey: String = "shared_video_generation_state",
) : AutoCloseable {
    private val lock = Any()
    private val _state = MutableStateFlow(VideoGenerationRunnerState())
    val state: StateFlow<VideoGenerationRunnerState> = _state.asStateFlow()

    private var generationJob: Job? = null
    private var generationVersion = 0L
    private var activeGeneration: ActiveGeneration? = null
    private var completedGeneration: CompletedGeneration? = null
    private var lastMetadata: GenerationMetadata? = null
    private var lastRetryable = false
    private var closed = false

    init {
        synchronized(lock) { restoreStateLocked() }
    }

    fun start(
        request: VideoGenerationRequest,
        apiKey: String,
        owner: VideoGenerationOwner,
        modelName: String? = null,
    ) {
        synchronized(lock) {
            if (closed) return
            require(owner.chatId.isNotBlank()) { "chatId must not be blank" }
            require(owner.messageIndex >= 0) { "messageIndex must not be negative" }
            if (request.model.isBlank()) {
                showValidationErrorLocked(VideoGenerationError.ModelRequired)
                return
            }
            if (request.prompt.isBlank()) {
                showValidationErrorLocked(VideoGenerationError.PromptRequired)
                return
            }
            if (apiKey.isBlank()) {
                showValidationErrorLocked(VideoGenerationError.ApiKeyRequired)
                return
            }
            val fingerprint = fingerprintRunnerApiKey(apiKey)
            val active = activeGeneration
            if (active != null && active.metadata.request == request && active.metadata.owner == owner) {
                if (active.apiKeyFingerprint != fingerprint) {
                    clearActiveForCredentialChangeLocked(active)
                    return
                }
                if (generationJob?.isActive == true) {
                    _state.value = _state.value.copy(error = null)
                    return
                }
                launchGenerationLocked(active, apiKey)
                return
            }
            val completed = completedGeneration
            if (completed != null &&
                completed.metadata.request == request &&
                completed.metadata.owner == owner
            ) {
                _state.value = stateForLocked(
                    metadata = completed.metadata,
                    phase = VideoGenerationPhase.Completed,
                    job = completed.job,
                    outputReference = completed.outputReference,
                )
                return
            }
            cancelGenerationWorkLocked()
            activeGeneration = null
            lastMetadata = null
            lastRetryable = false
            discardCompletedOutputLocked()
            val generation = ActiveGeneration(
                metadata = GenerationMetadata(
                    request = request,
                    modelName = modelName ?: request.model,
                    owner = owner,
                    createdAt = clock(),
                ),
                idempotencyKey = uuidSupplier().toString(),
                apiKeyFingerprint = fingerprint,
            )
            activeGeneration = generation
            launchGenerationLocked(generation, apiKey)
        }
    }

    fun resume(apiKey: String) {
        synchronized(lock) {
            if (closed) return
            val generation = activeGeneration ?: return
            if (apiKey.isBlank()) {
                showValidationErrorLocked(VideoGenerationError.ApiKeyRequired)
                return
            }
            if (generation.apiKeyFingerprint != fingerprintRunnerApiKey(apiKey)) {
                clearActiveForCredentialChangeLocked(generation)
                return
            }
            if (generationJob?.isActive == true) {
                _state.value = _state.value.copy(error = null)
                return
            }
            launchGenerationLocked(generation, apiKey)
        }
    }

    fun stop() {
        synchronized(lock) {
            if (closed) return
            val generation = activeGeneration ?: return
            cancelGenerationWorkLocked()
            _state.value = stateForLocked(
                metadata = generation.metadata,
                phase = VideoGenerationPhase.Idle,
                job = generation.job,
                resumable = true,
            )
            persistStateLocked()
        }
    }

    fun consumeOutput(): VideoGenerationOutput? {
        synchronized(lock) {
            if (closed) return null
            val completed = completedGeneration ?: return null
            val output = VideoGenerationOutput(
                outputReference = completed.outputReference,
                request = completed.metadata.request,
                modelName = completed.metadata.modelName,
                owner = completed.metadata.owner,
                createdAt = completed.metadata.createdAt,
                jobId = completed.job.id,
            )
            cancelGenerationWorkLocked()
            completedGeneration = null
            lastMetadata = null
            lastRetryable = false
            _state.value = VideoGenerationRunnerState()
            persistStateLocked()
            return output
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            cancelGenerationWorkLocked()
            val ownedReference = completedGeneration?.outputReference
            completedGeneration = null
            lastMetadata = null
            if (ownedReference != null) attachments.delete(listOf(ownedReference))
            val active = activeGeneration
            _state.value = if (active == null) {
                VideoGenerationRunnerState()
            } else {
                stateForLocked(
                    metadata = active.metadata,
                    phase = VideoGenerationPhase.Idle,
                    job = active.job,
                )
            }
            persistStateLocked()
        }
    }

    private fun launchGenerationLocked(generation: ActiveGeneration, apiKey: String) {
        val version = ++generationVersion
        val restoredJob = generation.job
        val initialPhase = when {
            restoredJob == null -> VideoGenerationPhase.Submitting
            restoredJob.status == VideoJobStatus.completed -> VideoGenerationPhase.Downloading
            else -> VideoGenerationPhase.Polling
        }
        _state.value = stateForLocked(
            metadata = generation.metadata,
            phase = initialPhase,
            job = restoredJob,
            resumable = true,
        )
        persistStateLocked()
        lateinit var job: Job
        job = scope.launch(workDispatcher, start = CoroutineStart.LAZY) {
            try {
                if (generation.job == null) {
                    val submitted = service.submit(apiKey, generation.metadata.request, generation.idempotencyKey)
                    currentCoroutineContext().ensureActive()
                    synchronized(lock) {
                        if (!isCurrentLocked(generation, version)) return@launch
                        generation.job = submitted
                        persistStateLocked()
                        showJobLocked(generation, submitted, VideoGenerationPhase.Polling)
                    }
                }
                runGeneration(generation, apiKey, version)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: VideoDownloadFailure) {
                synchronized(lock) {
                    if (isCurrentLocked(generation, version)) {
                        _state.value = stateForLocked(
                            metadata = generation.metadata,
                            phase = VideoGenerationPhase.Idle,
                            job = generation.job,
                            error = VideoGenerationError.DownloadFailed(
                                runnerSafeDetail(failure.cause?.message),
                            ),
                            resumable = true,
                        )
                        persistStateLocked()
                    }
                }
            } catch (error: Exception) {
                synchronized(lock) {
                    if (isCurrentLocked(generation, version)) {
                        _state.value = stateForLocked(
                            metadata = generation.metadata,
                            phase = VideoGenerationPhase.Idle,
                            job = generation.job,
                            error = VideoGenerationError.RequestFailed(runnerSafeDetail(error.message)),
                            resumable = true,
                        )
                        persistStateLocked()
                    }
                }
            } finally {
                synchronized(lock) {
                    if (version == generationVersion) {
                        generationJob = null
                        if (_state.value.isActive) {
                            _state.value = if (activeGeneration === generation) {
                                stateForLocked(
                                    metadata = generation.metadata,
                                    phase = VideoGenerationPhase.Idle,
                                    job = generation.job,
                                    resumable = !closed,
                                )
                            } else {
                                _state.value.copy(phase = VideoGenerationPhase.Idle)
                            }
                        }
                    }
                }
            }
        }
        generationJob = job
        job.start()
    }

    private suspend fun runGeneration(
        generation: ActiveGeneration,
        apiKey: String,
        version: Long,
    ) {
        var job = generation.job ?: return
        while (job.status == VideoJobStatus.pending || job.status == VideoJobStatus.in_progress) {
            synchronized(lock) {
                if (!isCurrentLocked(generation, version)) return
                showJobLocked(generation, job, VideoGenerationPhase.Polling)
            }
            val next = service.status(apiKey, job.pollingUrl)
            currentCoroutineContext().ensureActive()
            synchronized(lock) {
                if (!isCurrentLocked(generation, version)) return
                generation.job = next
                job = next
                persistStateLocked()
            }
            if (job.status == VideoJobStatus.pending || job.status == VideoJobStatus.in_progress) {
                synchronized(lock) {
                    if (!isCurrentLocked(generation, version)) return
                    showJobLocked(generation, job, VideoGenerationPhase.Polling)
                }
                pollDelay(PollIntervalMillis)
                currentCoroutineContext().ensureActive()
            }
        }
        when (job.status) {
            VideoJobStatus.completed -> downloadCompleted(generation, apiKey, job, version)
            VideoJobStatus.failed,
            VideoJobStatus.cancelled,
            VideoJobStatus.expired,
            -> {
                synchronized(lock) {
                    if (!isCurrentLocked(generation, version)) return
                    val metadata = generation.metadata
                    activeGeneration = null
                    lastMetadata = metadata
                    lastRetryable = true
                    persistStateLocked()
                    _state.value = stateForLocked(
                        metadata = metadata,
                        phase = VideoGenerationPhase.Idle,
                        job = job,
                        error = VideoGenerationError.JobEnded(
                            job.status,
                            runnerSafeDetail(job.error ?: job.statusDetail),
                        ),
                        resumable = true,
                    )
                }
            }
            VideoJobStatus.pending,
            VideoJobStatus.in_progress,
            -> Unit
        }
    }

    private suspend fun downloadCompleted(
        generation: ActiveGeneration,
        apiKey: String,
        job: VideoJob,
        version: Long,
    ) {
        synchronized(lock) {
            if (!isCurrentLocked(generation, version)) return
            showJobLocked(generation, job, VideoGenerationPhase.Downloading)
        }
        var committedReference: String? = null
        try {
            val contentUrl = job.unsignedUrls.firstOrNull { it.isNotBlank() }
                ?: videoContentUrl(job.pollingUrl)
            withContext(storageDispatcher) {
                committedReference = attachments.writeStreaming(VideoMimeType) { output ->
                    service.download(apiKey, contentUrl, output)
                }
            }
            currentCoroutineContext().ensureActive()
            val reference = requireNotNull(committedReference)
            val accepted = synchronized(lock) {
                if (!isCurrentLocked(generation, version)) {
                    false
                } else {
                    activeGeneration = null
                    completedGeneration = CompletedGeneration(generation.metadata, reference, job)
                    lastMetadata = null
                    persistStateLocked()
                    _state.value = stateForLocked(
                        metadata = generation.metadata,
                        phase = VideoGenerationPhase.Completed,
                        job = job,
                        outputReference = reference,
                    )
                    committedReference = null
                    true
                }
            }
            if (!accepted) {
                attachments.delete(listOf(reference))
                committedReference = null
            }
        } catch (cancelled: CancellationException) {
            committedReference?.let { attachments.delete(listOf(it)) }
            throw cancelled
        } catch (error: Exception) {
            val reference = committedReference
            if (reference != null && completedGeneration?.outputReference != reference) {
                attachments.delete(listOf(reference))
            }
            throw VideoDownloadFailure(error)
        }
    }

    private fun showJobLocked(
        generation: ActiveGeneration,
        job: VideoJob,
        phase: VideoGenerationPhase,
    ) {
        _state.value = stateForLocked(
            metadata = generation.metadata,
            phase = phase,
            job = job,
            resumable = true,
        )
    }

    private fun showValidationErrorLocked(error: VideoGenerationError) {
        val current = _state.value
        val completed = completedGeneration
        _state.value = when {
            completed != null -> stateForLocked(
                metadata = completed.metadata,
                phase = VideoGenerationPhase.Completed,
                job = completed.job,
                outputReference = completed.outputReference,
                error = error,
            )
            generationJob?.isActive == true -> current.copy(error = error)
            else -> current.copy(
                phase = VideoGenerationPhase.Idle,
                outputReference = null,
                error = error,
                resumable = activeGeneration != null,
            )
        }
    }

    private fun clearActiveForCredentialChangeLocked(generation: ActiveGeneration) {
        cancelGenerationWorkLocked()
        activeGeneration = null
        lastMetadata = generation.metadata
        lastRetryable = true
        _state.value = stateForLocked(
            metadata = generation.metadata,
            phase = VideoGenerationPhase.Idle,
            error = VideoGenerationError.CredentialChanged,
        )
        persistStateLocked()
    }

    private fun cancelGenerationWorkLocked() {
        generationVersion++
        generationJob?.cancel()
        generationJob = null
    }

    private fun discardCompletedOutputLocked() {
        val reference = completedGeneration?.outputReference
        completedGeneration = null
        if (reference != null) attachments.delete(listOf(reference))
    }

    private fun isCurrentLocked(generation: ActiveGeneration, version: Long): Boolean =
        !closed && version == generationVersion && activeGeneration === generation

    private fun currentMetadataLocked(): GenerationMetadata? =
        activeGeneration?.metadata ?: completedGeneration?.metadata ?: lastMetadata

    private fun stateForLocked(
        metadata: GenerationMetadata?,
        phase: VideoGenerationPhase,
        job: VideoJob? = null,
        outputReference: String? = null,
        error: VideoGenerationError? = null,
        resumable: Boolean = false,
    ) = VideoGenerationRunnerState(
        phase = phase,
        request = metadata?.request,
        modelName = metadata?.modelName,
        owner = metadata?.owner,
        createdAt = metadata?.createdAt,
        jobId = job?.id,
        jobStatus = job?.status,
        statusDetail = job?.statusDetail?.let(::runnerSafeDetail),
        progress = job?.fractionalProgress(),
        outputReference = outputReference,
        error = error,
        resumable = resumable,
    )

    private fun restoreStateLocked() {
        val serialized = savedStateHandle.get<String>(savedStateKey) ?: return
        val stored = try {
            RunnerJson.decodeFromString(StoredRunnerState.serializer(), serialized)
        } catch (_: Exception) {
            savedStateHandle.remove<String>(savedStateKey)
            return
        }
        val restoredActive = stored.active?.toActiveGeneration()
        val restoredCompleted = stored.completed?.toCompletedGeneration()
        lastRetryable = stored.retryable
        if (restoredActive != null) {
            activeGeneration = restoredActive
            completedGeneration = null
            lastMetadata = null
            lastRetryable = false
            if (restoredCompleted != null) {
                attachments.delete(listOf(restoredCompleted.outputReference))
            }
            _state.value = stateForLocked(
                metadata = restoredActive.metadata,
                phase = VideoGenerationPhase.Idle,
                job = restoredActive.job,
                resumable = true,
            )
        } else if (restoredCompleted != null &&
            attachments.sizeOf(restoredCompleted.outputReference) != null
        ) {
            activeGeneration = null
            completedGeneration = restoredCompleted
            lastMetadata = null
            lastRetryable = false
            _state.value = stateForLocked(
                metadata = restoredCompleted.metadata,
                phase = VideoGenerationPhase.Completed,
                job = restoredCompleted.job,
                outputReference = restoredCompleted.outputReference,
            )
        } else {
            activeGeneration = null
            completedGeneration = null
            lastMetadata = stored.last?.toMetadata() ?: restoredCompleted?.metadata
            _state.value = stateForLocked(
                metadata = currentMetadataLocked(),
                phase = VideoGenerationPhase.Idle,
                resumable = lastRetryable,
            )
        }
        persistStateLocked()
    }

    private fun persistStateLocked() {
        val active = activeGeneration
        val completed = completedGeneration
        val stored = StoredRunnerState(
            active = active?.let { generation ->
                StoredRunnerActiveGeneration(
                    metadata = generation.metadata.toStoredMetadata(),
                    idempotencyKey = generation.idempotencyKey,
                    apiKeyFingerprint = generation.apiKeyFingerprint,
                    job = generation.job?.toStoredJob(),
                )
            },
            completed = completed?.let { generation ->
                StoredRunnerCompletedGeneration(
                    metadata = generation.metadata.toStoredMetadata(),
                    outputReference = generation.outputReference,
                    job = generation.job.toStoredJob(),
                )
            },
            last = if (active == null && completed == null) {
                lastMetadata?.toStoredMetadata()
            } else {
                null
            },
            retryable = active == null && completed == null && lastRetryable,
        )
        if (stored.active == null && stored.completed == null && stored.last == null) {
            savedStateHandle.remove<String>(savedStateKey)
        } else {
            savedStateHandle[savedStateKey] = RunnerJson.encodeToString(
                StoredRunnerState.serializer(),
                stored,
            )
        }
    }

    private fun VideoJob.fractionalProgress(): Float? = progress
        ?.takeIf { it.isFinite() }
        ?.let { (it / ProgressScale).coerceIn(0.0, 1.0).toFloat() }

    private data class GenerationMetadata(
        val request: VideoGenerationRequest,
        val modelName: String,
        val owner: VideoGenerationOwner,
        val createdAt: Long,
    )

    private data class ActiveGeneration(
        val metadata: GenerationMetadata,
        val idempotencyKey: String,
        val apiKeyFingerprint: String,
        var job: VideoJob? = null,
    )

    private data class CompletedGeneration(
        val metadata: GenerationMetadata,
        val outputReference: String,
        val job: VideoJob,
    )

    private class VideoDownloadFailure(cause: Throwable) : Exception(cause)

    private fun GenerationMetadata.toStoredMetadata() = StoredRunnerMetadata(
        request = StoredRunnerRequest(request.model, request.prompt, request.parameters),
        modelName = modelName,
        owner = owner,
        createdAt = createdAt,
    )

    private fun StoredRunnerMetadata.toMetadata() = GenerationMetadata(
        request = VideoGenerationRequest(request.model, request.prompt, request.parameters),
        modelName = modelName,
        owner = owner,
        createdAt = createdAt,
    )

    private fun StoredRunnerActiveGeneration.toActiveGeneration() = ActiveGeneration(
        metadata = metadata.toMetadata(),
        idempotencyKey = idempotencyKey,
        apiKeyFingerprint = apiKeyFingerprint,
        job = job?.toVideoJob(),
    )

    private fun StoredRunnerCompletedGeneration.toCompletedGeneration() = CompletedGeneration(
        metadata = metadata.toMetadata(),
        outputReference = outputReference,
        job = job.toVideoJob(),
    )

    private fun VideoJob.toStoredJob() = StoredRunnerJob(
        id = id,
        pollingUrl = pollingUrl,
        status = status,
        statusDetail = statusDetail,
        progress = progress,
        error = error,
        unsignedUrls = unsignedUrls,
    )

    private fun StoredRunnerJob.toVideoJob() = VideoJob(
        id = id,
        pollingUrl = pollingUrl,
        status = status,
        statusDetail = statusDetail,
        progress = progress,
        error = error,
        unsignedUrls = unsignedUrls,
    )

    private companion object {
        const val PollIntervalMillis = 15_000L
        const val ProgressScale = 100.0
        const val VideoMimeType = "video/mp4"
        val RunnerJson = Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }
    }
}

@Serializable
private data class StoredRunnerState(
    val active: StoredRunnerActiveGeneration? = null,
    val completed: StoredRunnerCompletedGeneration? = null,
    val last: StoredRunnerMetadata? = null,
    val retryable: Boolean = false,
)

@Serializable
private data class StoredRunnerActiveGeneration(
    val metadata: StoredRunnerMetadata,
    val idempotencyKey: String,
    val apiKeyFingerprint: String,
    val job: StoredRunnerJob? = null,
)

@Serializable
private data class StoredRunnerCompletedGeneration(
    val metadata: StoredRunnerMetadata,
    val outputReference: String,
    val job: StoredRunnerJob,
)

@Serializable
private data class StoredRunnerMetadata(
    val request: StoredRunnerRequest,
    val modelName: String,
    val owner: VideoGenerationOwner,
    val createdAt: Long,
)

@Serializable
private data class StoredRunnerRequest(
    val model: String,
    val prompt: String,
    val parameters: Map<String, JsonElement> = emptyMap(),
)

@Serializable
private data class StoredRunnerJob(
    val id: String,
    val pollingUrl: String,
    val status: VideoJobStatus,
    val statusDetail: String? = null,
    val progress: Double? = null,
    val error: String? = null,
    val unsignedUrls: List<String> = emptyList(),
)

private fun fingerprintRunnerApiKey(apiKey: String): String = MessageDigest.getInstance("SHA-256")
    .digest(apiKey.toByteArray(Charsets.UTF_8))
    .joinToString("") { byte ->
        String.format(Locale.ROOT, "%02x", byte.toInt() and 0xff)
    }

private const val RunnerMaxDetailLength = 300
private val RunnerControlCharacters = Regex("\\p{Cntrl}+")

private fun runnerSafeDetail(detail: String?): String? = detail
    ?.replace(RunnerControlCharacters, " ")
    ?.trim()
    ?.take(RunnerMaxDetailLength)
    ?.ifEmpty { null }
