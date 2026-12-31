package com.example.aichat.ui.main

import com.example.aichat.data.audio.AudioRecorder
import com.example.aichat.data.audio.AudioTranscriptionService
import com.example.aichat.data.settings.SettingsRepository
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class VoiceInputStatus {
    Idle,
    Starting,
    Recording,
    Transcribing,
}

data class VoiceInputUiState(
    val status: VoiceInputStatus = VoiceInputStatus.Idle,
    val samples: List<Float> = emptyList(),
    val sampleCount: Long = 0L,
)

internal class VoiceInputController(
    private val settingsRepository: SettingsRepository,
    private val transcriptionService: AudioTranscriptionService,
    private val recordingDirectory: File,
    private val recorderFactory: () -> AudioRecorder,
    private val permissionGranted: () -> Boolean,
    private val scope: CoroutineScope,
    private val storageDispatcher: CoroutineDispatcher,
    private val onTranscription: (chatId: String?, text: String) -> Unit,
    private val onError: (ReplyError) -> Unit,
    private val startCancelTimeoutMs: Long = START_CANCEL_TIMEOUT_MS,
) {
    private val _state = MutableStateFlow(VoiceInputUiState())
    val state: StateFlow<VoiceInputUiState> = _state.asStateFlow()

    private val cleanupScope = CoroutineScope(SupervisorJob() + storageDispatcher)
    private var recorder: AudioRecorder? = null
    private var audioFile: File? = null
    private var recordingChatId: String? = null
    private var tickerJob: Job? = null
    private var startupJob: Job? = null
    private var workJob: Job? = null
    private var generation = 0L
    private var cancelledStartup: CancelledStartup? = null

    private data class CancelledStartup(
        val startGeneration: Long,
        val cancelGeneration: Long,
    )

    @Volatile
    private var cleanupFailed = false

    fun start(chatId: String?) {
        if (_state.value.status != VoiceInputStatus.Idle) return
        if (cleanupFailed) {
            onError(ReplyError.MicrophoneCaptureFailed)
            return
        }
        if (!permissionGranted()) {
            onError(ReplyError.MicrophonePermissionDenied)
            return
        }
        settingsProblem()?.let {
            onError(it)
            return
        }
        workJob?.cancel()
        cancelledStartup = null
        val startGeneration = ++generation
        _state.update { VoiceInputUiState(status = VoiceInputStatus.Starting) }
        startupJob = scope.launch {
            var active: AudioRecorder? = null
            var file: File? = null
            try {
                val started = withContext(storageDispatcher) {
                    if (!permissionGranted()) throw SecurityException("Microphone permission was revoked")
                    if (!recordingDirectory.exists() && !recordingDirectory.mkdirs()) {
                        throw IOException("Could not create the recording directory")
                    }
                    recordingDirectory.listFiles()?.forEach { stale ->
                        if (stale.isFile && stale.extension == "m4a" && !deleteFile(stale)) {
                            throw IOException("Could not delete a stale recording")
                        }
                    }
                    val newFile = File(recordingDirectory, "${UUID.randomUUID()}.m4a")
                    file = newFile
                    val newRecorder = recorderFactory()
                    active = newRecorder
                    try {
                        newRecorder.start(newFile)
                    } catch (error: SecurityException) {
                        throw error
                    } catch (_: Exception) {
                        false
                    }
                }
                if (startGeneration != generation) return@launch
                if (!started) {
                    onError(ReplyError.MicrophoneCaptureFailed)
                    return@launch
                }
                val recording = checkNotNull(active)
                recorder = recording
                audioFile = file
                recordingChatId = chatId
                _state.update { VoiceInputUiState(status = VoiceInputStatus.Recording) }
                tickerJob = launch {
                    while (true) {
                        delay(SAMPLE_INTERVAL_MS)
                        if (startGeneration != generation) return@launch
                        if (recording.terminalFailure() != null) {
                            finish(transcribe = false)
                            onError(ReplyError.MicrophoneCaptureFailed)
                            return@launch
                        }
                        val amplitude = recording.maxAmplitude().coerceIn(0, AudioRecorder.MAX_AMPLITUDE)
                        val level = sqrt(amplitude / AudioRecorder.MAX_AMPLITUDE.toFloat())
                        val sampleCount = _state.value.sampleCount + 1
                        _state.update { state ->
                            state.copy(
                                samples = (state.samples + level).takeLast(MAX_SAMPLES),
                                sampleCount = sampleCount,
                            )
                        }
                        if (sampleCount >= MAX_RECORDING_SAMPLES) {
                            stop()
                            return@launch
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: SecurityException) {
                if (startGeneration == generation) onError(ReplyError.MicrophonePermissionDenied)
            } catch (_: Exception) {
                if (startGeneration == generation) onError(ReplyError.MicrophoneCaptureFailed)
            } finally {
                if (startGeneration != generation || _state.value.status != VoiceInputStatus.Recording) {
                    val cleaned = cleanup(active, file)
                    val resetsCancelledStartup = cancelledStartup?.let { cancelled ->
                        cancelled.startGeneration == startGeneration && cancelled.cancelGeneration == generation
                    } == true
                    val reset = startGeneration == generation || resetsCancelledStartup
                    if (!cleaned && reset) onError(ReplyError.MicrophoneCaptureFailed)
                    if (reset) {
                        cancelledStartup = null
                        workJob?.cancel()
                        _state.update { VoiceInputUiState() }
                    }
                }
            }
        }
    }

    fun stop() {
        when (_state.value.status) {
            VoiceInputStatus.Starting -> cancelStarting()
            VoiceInputStatus.Recording -> finish(transcribe = true)
            else -> Unit
        }
    }

    fun cancel() {
        when (_state.value.status) {
            VoiceInputStatus.Starting -> cancelStarting()
            VoiceInputStatus.Recording -> finish(transcribe = false)
            VoiceInputStatus.Transcribing -> {
                if (cancelledStartup == null) workJob?.cancel() else startupJob?.cancel()
            }
            VoiceInputStatus.Idle -> Unit
        }
    }

    fun close() {
        generation++
        cancelledStartup = null
        tickerJob?.cancel()
        startupJob?.cancel()
        workJob?.cancel()
        val active = recorder
        val file = audioFile
        recorder = null
        audioFile = null
        recordingChatId = null
        _state.update { VoiceInputUiState() }
        cleanupScope.launch { cleanup(active, file) }
    }

    private fun cancelStarting() {
        val startingJob = startupJob
        val startGeneration = generation
        val cancelGeneration = ++generation
        cancelledStartup = CancelledStartup(startGeneration, cancelGeneration)
        _state.update { it.copy(status = VoiceInputStatus.Transcribing) }
        startingJob?.cancel()
        if (startingJob == null || startingJob.isCompleted) {
            cancelledStartup = null
            _state.update { VoiceInputUiState() }
            return
        }
        workJob?.cancel()
        workJob = scope.launch {
            delay(startCancelTimeoutMs)
            if (generation == cancelGeneration && cancelledStartup?.cancelGeneration == cancelGeneration) {
                cancelledStartup = null
                _state.update { VoiceInputUiState() }
            }
        }
    }

    private fun finish(transcribe: Boolean) {
        if (_state.value.status != VoiceInputStatus.Recording) return
        val active = recorder ?: return
        val file = audioFile ?: return
        val chatId = recordingChatId
        recorder = null
        audioFile = null
        recordingChatId = null
        tickerJob?.cancel()
        tickerJob = null
        _state.update { it.copy(status = VoiceInputStatus.Transcribing) }
        workJob = scope.launch {
            try {
                val duration = try {
                    withContext(storageDispatcher) { active.stop() }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
                if (transcribe) {
                    val apiKey = settingsRepository.loadOpenRouterKey()
                    val model = settingsRepository.loadAudioModel()
                    when {
                        duration == null -> onError(ReplyError.MicrophoneCaptureFailed)
                        apiKey.isBlank() -> onError(ReplyError.MissingApiKey)
                        model == null -> onError(ReplyError.NoMicrophoneModelSelected)
                        file.length() > MAX_UPLOAD_BYTES -> onError(ReplyError.RecordingTooLong)
                        else -> {
                            val text = transcriptionService.transcribe(apiKey, model.id, file).trim()
                            if (text.isEmpty()) {
                                onError(ReplyError.EmptyTranscription)
                            } else {
                                onTranscription(chatId, text)
                            }
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (transcribe) {
                    val detail = error.message?.takeIf { it.isNotBlank() }?.take(MAX_ERROR_DETAIL)
                        ?: error.javaClass.simpleName
                    onError(ReplyError.TranscriptionFailed(detail))
                }
            } finally {
                val cleaned = cleanup(active, file)
                if (!cleaned) onError(ReplyError.MicrophoneCaptureFailed)
                _state.update { VoiceInputUiState() }
            }
        }
    }

    private suspend fun cleanup(active: AudioRecorder?, file: File?): Boolean {
        val cleaned = withContext(NonCancellable) {
            withContext(storageDispatcher) {
                val released = try {
                    active?.release() ?: true
                } catch (_: Exception) {
                    false
                }
                released && deleteFile(file)
            }
        }
        if (!cleaned) cleanupFailed = true
        return cleaned
    }

    private fun deleteFile(file: File?): Boolean = try {
        file == null || !file.exists() || file.delete() || !file.exists()
    } catch (_: Exception) {
        false
    }

    private fun settingsProblem(): ReplyError? = when {
        settingsRepository.loadOpenRouterKey().isBlank() -> ReplyError.MissingApiKey
        settingsRepository.loadAudioModel() == null -> ReplyError.NoMicrophoneModelSelected
        else -> null
    }

    internal companion object {
        const val SAMPLE_INTERVAL_MS = 100L
        const val MAX_SAMPLES = 64
        const val MAX_RECORDING_SAMPLES = 20 * 60 * 10
        const val MAX_UPLOAD_BYTES = 20_000_000L
        const val START_CANCEL_TIMEOUT_MS = 5_000L
        private const val MAX_ERROR_DETAIL = 300
    }
}
