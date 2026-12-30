package com.example.aichat.ui.video

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.OutputModality
import com.example.aichat.data.settings.SettingsRepository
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

class VideoGenerationViewModel(
    modelsRepository: ModelsRepository,
    settingsRepository: SettingsRepository,
    private val service: VideoGenerationService,
    private val attachments: ChatAttachments,
    private val storageDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val pollDelay: suspend (Long) -> Unit = { milliseconds -> delay(milliseconds) },
    private val uuidSupplier: () -> UUID = UUID::randomUUID,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val loadModels: suspend () -> List<OpenRouterModel> = {
        modelsRepository.loadModels(OutputModality.Video)
    },
    private val loadApiKey: () -> String = settingsRepository::loadOpenRouterKey,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val _uiState = MutableStateFlow(VideoGenerationUiState())
    val uiState: StateFlow<VideoGenerationUiState> = _uiState

    private var catalogJob: Job? = null
    private var generationJob: Job? = null
    private var generationVersion = 0L
    private var activeGeneration: ActiveGeneration? = null
    private var completedGeneration: CompletedGeneration? = null
    private var restoredSelectedModelId: String? = null

    init {
        restoreState()
        onRetryCatalog()
    }

    fun onRetryCatalog() {
        if (catalogJob?.isActive == true) return
        _uiState.update { it.copy(catalogLoading = true, catalogError = null) }
        catalogJob = viewModelScope.launch(workDispatcher) {
            try {
                val models = withContext(storageDispatcher) { loadModels() }.filter(::isTextToVideoModel)
                val current = _uiState.value
                val selectedId = current.selectedModel?.id ?: restoredSelectedModelId
                val selected = models.firstOrNull { it.id == selectedId } ?: models.firstOrNull()
                val selectionChanged = selected != current.selectedModel
                val restoredSelection = current.selectedModel == null &&
                    restoredSelectedModelId != null &&
                    selected?.id == restoredSelectedModelId
                val clearGeneration = selectionChanged && !restoredSelection &&
                    (current.selectedModel != null || restoredSelectedModelId != null)
                if (clearGeneration) {
                    cancelGenerationWork()
                    discardCompletedOutput()
                }
                _uiState.update { state ->
                    val valuesByModel = state.parameterValuesByModel.toMutableMap()
                    if (selected != null) {
                        valuesByModel[selected.id] = filterCompatibleVideoParameters(
                            selected,
                            valuesByModel[selected.id].orEmpty(),
                        )
                    }
                    val next = state.copy(
                        catalogLoading = false,
                        catalogError = null,
                        models = models,
                        selectedModel = selected,
                        parameterValuesByModel = valuesByModel,
                    )
                    if (clearGeneration) next.clearGeneration() else next
                }
                if (selected != null) restoredSelectedModelId = null
                persistState()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        catalogLoading = false,
                        catalogError = VideoCatalogError(safeDetail(error.message)),
                    )
                }
            } finally {
                catalogJob = null
            }
        }
    }

    fun onPromptChange(prompt: String) {
        if (_uiState.value.prompt == prompt) return
        cancelGenerationWork()
        discardCompletedOutput()
        _uiState.update { it.copy(prompt = prompt).clearGeneration() }
        persistState()
    }

    fun onParameterChange(name: String, value: String) {
        val state = _uiState.value
        val model = state.selectedModel ?: return
        if (name !in state.parameters || state.parameterValues[name].orEmpty() == value) return
        cancelGenerationWork()
        discardCompletedOutput()
        _uiState.update { current ->
            val modelValues = current.parameterValues.toMutableMap()
            if (value.isBlank()) {
                modelValues.remove(name)
            } else {
                modelValues[name] = value
            }
            val valuesByModel = current.parameterValuesByModel.toMutableMap()
            valuesByModel[model.id] = modelValues
            current.copy(parameterValuesByModel = valuesByModel).clearGeneration()
        }
        persistState()
    }

    fun onModelSelect(modelId: String) {
        val state = _uiState.value
        val model = state.models.firstOrNull { it.id == modelId } ?: return
        if (model == state.selectedModel) return
        cancelGenerationWork()
        discardCompletedOutput()
        _uiState.update { current ->
            val valuesByModel = current.parameterValuesByModel.toMutableMap()
            valuesByModel[model.id] = filterCompatibleVideoParameters(
                model,
                valuesByModel[model.id].orEmpty(),
            )
            current.copy(
                selectedModel = model,
                parameterValuesByModel = valuesByModel,
            ).clearGeneration()
        }
        persistState()
    }

    fun onGenerate() {
        val state = _uiState.value
        if (state.isActive) return
        val model = state.selectedModel
        if (model == null) {
            showValidationError(VideoGenerationError.ModelRequired)
            return
        }
        if (state.prompt.isBlank()) {
            showValidationError(VideoGenerationError.PromptRequired)
            return
        }
        val apiKey = loadApiKey()
        if (apiKey.isBlank()) {
            showValidationError(VideoGenerationError.ApiKeyRequired)
            return
        }
        val request = try {
            buildVideoGenerationRequest(model, state.prompt, state.parameterValues)
        } catch (validation: VideoRequestValidationException) {
            showValidationError(validation.error)
            return
        }
        val apiKeyFingerprint = fingerprintApiKey(apiKey)
        val matchingGeneration = activeGeneration?.takeIf { it.request == request }
        if (matchingGeneration != null && matchingGeneration.apiKeyFingerprint != apiKeyFingerprint) {
            cancelGenerationWork()
            activeGeneration = null
            _uiState.update {
                it.clearGeneration().copy(error = VideoGenerationError.CredentialChanged)
            }
            persistState()
            return
        }
        val generation = matchingGeneration ?: run {
            cancelGenerationWork()
            discardCompletedOutput()
            ActiveGeneration(
                request = request,
                idempotencyKey = uuidSupplier().toString(),
                apiKeyFingerprint = apiKeyFingerprint,
                createdAt = clock(),
            ).also { activeGeneration = it }
        }
        persistState()
        val version = ++generationVersion
        _uiState.update {
            it.copy(
                phase = if (generation.job == null) {
                    VideoGenerationPhase.Submitting
                } else {
                    VideoGenerationPhase.Polling
                },
                jobStatus = generation.job?.status,
                statusDetail = generation.job?.statusDetail?.let(::safeDetail),
                progress = generation.job?.fractionalProgress(),
                outputReference = null,
                error = null,
            )
        }
        generationJob = viewModelScope.launch(workDispatcher) {
            try {
                if (generation.job == null) {
                    val submitted = service.submit(apiKey, request, generation.idempotencyKey)
                    currentCoroutineContext().ensureActive()
                    if (activeGeneration !== generation) return@launch
                    generation.job = submitted
                    persistState()
                    showJob(submitted, VideoGenerationPhase.Polling)
                }
                runGeneration(generation, apiKey)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: VideoDownloadFailure) {
                if (version == generationVersion) {
                    persistState()
                    _uiState.update {
                        it.copy(
                            phase = VideoGenerationPhase.Idle,
                            progress = null,
                            outputReference = null,
                            error = VideoGenerationError.DownloadFailed(
                                safeDetail(failure.cause?.message),
                            ),
                        )
                    }
                }
            } catch (error: Exception) {
                if (version == generationVersion) {
                    persistState()
                    _uiState.update {
                        it.copy(
                            phase = VideoGenerationPhase.Idle,
                            progress = null,
                            outputReference = null,
                            error = VideoGenerationError.RequestFailed(safeDetail(error.message)),
                        )
                    }
                }
            } finally {
                if (version == generationVersion) {
                    generationJob = null
                    if (_uiState.value.isActive) {
                        _uiState.update { it.copy(phase = VideoGenerationPhase.Idle) }
                    }
                }
            }
        }
    }

    fun onStop() {
        if (!_uiState.value.isActive) return
        cancelGenerationWork()
        _uiState.update { it.copy(phase = VideoGenerationPhase.Idle, error = null) }
        persistState()
    }

    override fun onCleared() {
        catalogJob?.cancel()
        generationJob?.cancel()
        discardCompletedOutput()
        super.onCleared()
    }

    private suspend fun runGeneration(generation: ActiveGeneration, apiKey: String) {
        var job = generation.job ?: return
        while (job.status == VideoJobStatus.pending || job.status == VideoJobStatus.in_progress) {
            if (activeGeneration !== generation) return
            showJob(job, VideoGenerationPhase.Polling)
            val next = service.status(apiKey, job.pollingUrl)
            currentCoroutineContext().ensureActive()
            if (activeGeneration !== generation) return
            generation.job = next
            persistState()
            job = next
            if (job.status == VideoJobStatus.pending || job.status == VideoJobStatus.in_progress) {
                showJob(job, VideoGenerationPhase.Polling)
                pollDelay(PollIntervalMillis)
                currentCoroutineContext().ensureActive()
            }
        }
        when (job.status) {
            VideoJobStatus.completed -> downloadCompleted(generation, apiKey, job)
            VideoJobStatus.failed,
            VideoJobStatus.cancelled,
            VideoJobStatus.expired,
            -> {
                if (activeGeneration !== generation) return
                activeGeneration = null
                discardCompletedOutput()
                persistState()
                val detail = safeDetail(job.error ?: job.statusDetail)
                _uiState.update {
                    it.copy(
                        phase = VideoGenerationPhase.Idle,
                        jobStatus = job.status,
                        statusDetail = safeDetail(job.statusDetail),
                        progress = null,
                        outputReference = null,
                        error = VideoGenerationError.JobEnded(job.status, detail),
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
    ) {
        showJob(job, VideoGenerationPhase.Downloading)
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
            if (activeGeneration !== generation) {
                attachments.delete(listOf(reference))
                committedReference = null
                return
            }
            activeGeneration = null
            completedGeneration = CompletedGeneration(generation.request, reference, job)
            persistState()
            _uiState.update {
                it.copy(
                    phase = VideoGenerationPhase.Completed,
                    jobStatus = job.status,
                    statusDetail = safeDetail(job.statusDetail),
                    progress = job.fractionalProgress(),
                    outputReference = reference,
                    error = null,
                )
            }
            committedReference = null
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

    private fun showJob(job: VideoJob, phase: VideoGenerationPhase) {
        _uiState.update {
            it.copy(
                phase = phase,
                jobStatus = job.status,
                statusDetail = safeDetail(job.statusDetail),
                progress = job.fractionalProgress(),
                error = null,
            )
        }
    }

    private fun showValidationError(error: VideoGenerationError) {
        val completed = completedGeneration
        _uiState.update {
            if (completed == null) {
                it.copy(
                    phase = VideoGenerationPhase.Idle,
                    progress = null,
                    outputReference = null,
                    error = error,
                )
            } else {
                it.copy(
                    phase = VideoGenerationPhase.Completed,
                    outputReference = completed.outputReference,
                    error = error,
                )
            }
        }
    }

    private fun cancelGenerationWork() {
        generationVersion++
        generationJob?.cancel()
        generationJob = null
    }

    private fun discardCompletedOutput() {
        val reference = completedGeneration?.outputReference ?: _uiState.value.outputReference
        completedGeneration = null
        if (reference != null) attachments.delete(listOf(reference))
    }

    private fun restoreState() {
        val serialized = savedStateHandle.get<String>(SavedStateKey) ?: return
        val stored = try {
            SavedStateJson.decodeFromString(StoredVideoState.serializer(), serialized)
        } catch (_: Exception) {
            savedStateHandle.remove<String>(SavedStateKey)
            return
        }
        val restoredActive = stored.activeGeneration?.let { storedGeneration ->
            ActiveGeneration(
                request = storedGeneration.request.toRequest(),
                idempotencyKey = storedGeneration.idempotencyKey,
                apiKeyFingerprint = storedGeneration.apiKeyFingerprint,
                createdAt = storedGeneration.createdAt,
                job = storedGeneration.job?.toVideoJob(),
            )
        }
        val restoredCompleted = stored.completedGeneration
            ?.takeIf { restoredActive == null && attachments.sizeOf(it.outputReference) != null }
            ?.let { storedGeneration ->
                CompletedGeneration(
                    request = storedGeneration.request.toRequest(),
                    outputReference = storedGeneration.outputReference,
                    job = storedGeneration.job?.toVideoJob(),
                )
            }
        activeGeneration = restoredActive
        completedGeneration = restoredCompleted
        val restoredRequest = restoredActive?.request
            ?: stored.completedGeneration?.request?.toRequest()
        val valuesByModel = stored.parameterValuesByModel.toMutableMap()
        if (restoredRequest != null && !valuesByModel.containsKey(restoredRequest.model)) {
            valuesByModel[restoredRequest.model] = restoredRequest.parameters.mapNotNull { (name, value) ->
                videoParameterRawValue(value)?.let { raw -> name to raw }
            }.toMap()
        }
        restoredSelectedModelId = stored.selectedModelId ?: restoredRequest?.model
        val restoredJob = restoredActive?.job ?: restoredCompleted?.job
        _uiState.update {
            it.copy(
                prompt = stored.prompt,
                parameterValuesByModel = valuesByModel,
                phase = if (restoredCompleted != null) {
                    VideoGenerationPhase.Completed
                } else {
                    VideoGenerationPhase.Idle
                },
                jobStatus = restoredJob?.status,
                statusDetail = restoredJob?.statusDetail?.let(::safeDetail),
                progress = restoredJob?.fractionalProgress(),
                outputReference = restoredCompleted?.outputReference,
                error = null,
            )
        }
        persistState()
    }

    private fun persistState() {
        val state = _uiState.value
        val stored = StoredVideoState(
            prompt = state.prompt,
            parameterValuesByModel = state.parameterValuesByModel,
            selectedModelId = state.selectedModel?.id ?: restoredSelectedModelId,
            activeGeneration = activeGeneration?.let { generation ->
                StoredActiveGeneration(
                    request = generation.request.toStoredRequest(),
                    idempotencyKey = generation.idempotencyKey,
                    apiKeyFingerprint = generation.apiKeyFingerprint,
                    createdAt = generation.createdAt,
                    job = generation.job?.toStoredJob(),
                )
            },
            completedGeneration = completedGeneration?.let { generation ->
                StoredCompletedGeneration(
                    request = generation.request.toStoredRequest(),
                    outputReference = generation.outputReference,
                    job = generation.job?.toStoredJob(),
                )
            },
        )
        savedStateHandle[SavedStateKey] = SavedStateJson.encodeToString(
            StoredVideoState.serializer(),
            stored,
        )
    }

    private fun isTextToVideoModel(model: OpenRouterModel): Boolean =
        model.supportsVideoGeneration &&
            model.videoGeneration?.requiredInputModalities?.all { it == TextModality } == true

    private fun VideoJob.fractionalProgress(): Float? = progress
        ?.takeIf { it.isFinite() }
        ?.let { (it / ProgressScale).coerceIn(0.0, 1.0).toFloat() }

    private fun VideoGenerationUiState.clearGeneration(): VideoGenerationUiState = copy(
        phase = VideoGenerationPhase.Idle,
        jobStatus = null,
        statusDetail = null,
        progress = null,
        outputReference = null,
        error = null,
    )

    private data class ActiveGeneration(
        val request: VideoGenerationRequest,
        val idempotencyKey: String,
        val apiKeyFingerprint: String,
        val createdAt: Long,
        var job: VideoJob? = null,
    )

    private data class CompletedGeneration(
        val request: VideoGenerationRequest,
        val outputReference: String,
        val job: VideoJob?,
    )

    private class VideoDownloadFailure(cause: Throwable) : Exception(cause)

    private companion object {
        const val PollIntervalMillis = 15_000L
        const val ProgressScale = 100.0
        const val VideoMimeType = "video/mp4"
        const val TextModality = "text"
        const val SavedStateKey = "video_generation_state"
        val SavedStateJson = Json { encodeDefaults = true }
    }
}

@Serializable
private data class StoredVideoState(
    val prompt: String = "",
    val parameterValuesByModel: Map<String, Map<String, String>> = emptyMap(),
    val selectedModelId: String? = null,
    val activeGeneration: StoredActiveGeneration? = null,
    val completedGeneration: StoredCompletedGeneration? = null,
)

@Serializable
private data class StoredActiveGeneration(
    val request: StoredVideoRequest,
    val idempotencyKey: String,
    val createdAt: Long,
    val apiKeyFingerprint: String = "",
    val job: StoredVideoJob? = null,
)

@Serializable
private data class StoredCompletedGeneration(
    val request: StoredVideoRequest,
    val outputReference: String,
    val job: StoredVideoJob? = null,
)

@Serializable
private data class StoredVideoRequest(
    val model: String,
    val prompt: String,
    val parameters: Map<String, JsonElement> = emptyMap(),
)

@Serializable
private data class StoredVideoJob(
    val id: String,
    val pollingUrl: String,
    val status: VideoJobStatus,
    val statusDetail: String? = null,
    val progress: Double? = null,
    val error: String? = null,
    val unsignedUrls: List<String> = emptyList(),
)

private fun VideoGenerationRequest.toStoredRequest() = StoredVideoRequest(
    model = model,
    prompt = prompt,
    parameters = parameters,
)

private fun StoredVideoRequest.toRequest() = VideoGenerationRequest(
    model = model,
    prompt = prompt,
    parameters = parameters,
)

private fun VideoJob.toStoredJob() = StoredVideoJob(
    id = id,
    pollingUrl = pollingUrl,
    status = status,
    statusDetail = statusDetail,
    progress = progress,
    error = error,
    unsignedUrls = unsignedUrls,
)

private fun StoredVideoJob.toVideoJob() = VideoJob(
    id = id,
    pollingUrl = pollingUrl,
    status = status,
    statusDetail = statusDetail,
    progress = progress,
    error = error,
    unsignedUrls = unsignedUrls,
)

private fun fingerprintApiKey(apiKey: String): String = MessageDigest.getInstance("SHA-256")
    .digest(apiKey.toByteArray(Charsets.UTF_8))
    .joinToString("") { byte ->
        String.format(Locale.ROOT, "%02x", byte.toInt() and 0xff)
    }

private const val MaxDetailLength = 300
private val ControlCharacters = Regex("\\p{Cntrl}+")

private fun safeDetail(detail: String?): String? = detail
    ?.replace(ControlCharacters, " ")
    ?.trim()
    ?.take(MaxDetailLength)
    ?.ifEmpty { null }
