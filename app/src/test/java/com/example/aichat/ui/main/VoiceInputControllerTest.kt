package com.example.aichat.ui.main

import android.content.Context
import com.example.aichat.data.audio.AudioRecorder
import com.example.aichat.data.audio.AudioTranscriptionService
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.testSecretCipher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class VoiceInputControllerTest {

    private val preferences = RuntimeEnvironment.getApplication()
        .getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE)
    private val settings = SettingsRepository(preferences, testSecretCipher())
    private val recordingDirectory = File(RuntimeEnvironment.getApplication().filesDir, "voice-input")

    @Before
    fun clearStorage() {
        preferences.edit().clear().commit()
        recordingDirectory.deleteRecursively()
    }

    @Test
    fun startRecordsIntoAnM4aFile() = runTest {
        withFixture { fixture ->
            fixture.controller.start("chat-1")
            runCurrent()

            val file = fixture.recorder.startedFiles.single()
            assertEquals(VoiceInputUiState(status = VoiceInputStatus.Recording), fixture.controller.state.value)
            assertEquals(recordingDirectory, file.parentFile)
            assertTrue(file.name.endsWith(".m4a"))
            assertTrue(file.exists())
            assertEquals(1, fixture.recorder.startCount)
        }
    }

    @Test
    fun waveformSamplesAreScaledEvery100Milliseconds() = runTest {
        withFixture { fixture ->
            val quarterPeak = AudioRecorder.MAX_AMPLITUDE / 4
            fixture.recorder.amplitudes += quarterPeak
            fixture.recorder.amplitudes += AudioRecorder.MAX_AMPLITUDE
            fixture.controller.start(null)
            runCurrent()

            advanceTimeBy(99)
            runCurrent()
            assertEquals(0L, fixture.controller.state.value.sampleCount)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(
                sqrt(quarterPeak / AudioRecorder.MAX_AMPLITUDE.toFloat()),
                fixture.controller.state.value.samples.single(),
                0.0001f,
            )

            advanceTimeBy(100)
            runCurrent()
            val state = fixture.controller.state.value
            assertEquals(2L, state.sampleCount)
            assertEquals(2, state.samples.size)
            assertEquals(1f, state.samples.last(), 0f)
        }
    }

    @Test
    fun waveformHistoryKeepsOnlyTheLatest64Samples() = runTest {
        withFixture { fixture ->
            repeat(70) { index ->
                fixture.recorder.amplitudes += if (index % 2 == 0) 0 else AudioRecorder.MAX_AMPLITUDE
            }
            fixture.controller.start(null)
            runCurrent()

            repeat(70) {
                advanceTimeBy(100)
                runCurrent()
            }

            val expected = List(64) { index -> if ((index + 6) % 2 == 0) 0f else 1f }
            assertEquals(70L, fixture.controller.state.value.sampleCount)
            assertEquals(expected, fixture.controller.state.value.samples)
        }
    }

    @Test
    fun stopFinalizesBeforeTranscribingWithTheSavedKeyAndAudioModel() = runTest {
        withFixture(apiKey = "sk-saved") { fixture ->
            fixture.controller.start("chat-1")
            runCurrent()
            val file = fixture.recorder.startedFiles.single()

            fixture.controller.stop()

            assertEquals(VoiceInputStatus.Transcribing, fixture.controller.state.value.status)
            assertEquals(0, fixture.recorder.stopCount)
            assertTrue(fixture.transcriptionService.requests.isEmpty())

            runCurrent()

            val request = fixture.transcriptionService.requests.single()
            assertEquals("sk-saved", request.apiKey)
            assertEquals(AUDIO_MODEL.id, request.modelId)
            assertEquals(file, request.file)
            assertEquals(listOf("start", "stop", "transcribe", "release"), fixture.events)
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
        }
    }

    @Test
    fun transcriptionCallbackUsesTheOriginatingChatIdAndTrimmedText() = runTest {
        withFixture { fixture ->
            fixture.transcriptionService.result = "  transcribed text\n"
            fixture.controller.start("originating-chat")
            runCurrent()

            fixture.controller.stop()
            runCurrent()

            assertEquals(
                listOf("originating-chat" to "transcribed text"),
                fixture.transcriptions,
            )
            assertTrue(fixture.errors.isEmpty())
        }
    }

    @Test
    fun successfulTranscriptionDeletesTheFileAndReleasesTheRecorder() = runTest {
        withFixture { fixture ->
            fixture.controller.start(null)
            runCurrent()
            val file = fixture.recorder.startedFiles.single()

            fixture.controller.stop()
            runCurrent()

            assertFalse(file.exists())
            assertEquals(1, fixture.recorder.releaseCount)
            assertEquals(VoiceInputStatus.Idle, fixture.controller.state.value.status)
        }
    }

    @Test
    fun aMissingKeyPreventsCapture() = runTest {
        withFixture(apiKey = " ") { fixture ->
            fixture.controller.start("chat-1")
            runCurrent()

            assertEquals(listOf(ReplyError.MissingApiKey), fixture.errors)
            assertEquals(0, fixture.recorderFactoryCalls)
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
            assertTrue(fixture.transcriptionService.requests.isEmpty())
        }
    }

    @Test
    fun aMissingAudioModelPreventsCapture() = runTest {
        withFixture(audioModel = null) { fixture ->
            fixture.controller.start("chat-1")
            runCurrent()

            assertEquals(listOf(ReplyError.NoMicrophoneModelSelected), fixture.errors)
            assertEquals(0, fixture.recorderFactoryCalls)
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
            assertTrue(fixture.transcriptionService.requests.isEmpty())
        }
    }

    @Test
    fun captureFailureIsNotAPermissionErrorAndCleansUp() = runTest {
        withFixture { fixture ->
            fixture.recorder.startResult = false

            fixture.controller.start("chat-1")
            runCurrent()

            val file = fixture.recorder.startedFiles.single()
            assertEquals(listOf(ReplyError.MicrophoneCaptureFailed), fixture.errors)
            assertFalse(file.exists())
            assertEquals(1, fixture.recorder.releaseCount)
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
            assertTrue(fixture.transcriptionService.requests.isEmpty())
        }
    }

    @Test
    fun blankTranscriptionReportsAnErrorWithoutACallback() = runTest {
        withFixture { fixture ->
            fixture.transcriptionService.result = " \n\t "
            fixture.controller.start("chat-1")
            runCurrent()
            val file = fixture.recorder.startedFiles.single()

            fixture.controller.stop()
            runCurrent()

            assertEquals(listOf(ReplyError.EmptyTranscription), fixture.errors)
            assertTrue(fixture.transcriptions.isEmpty())
            assertFalse(file.exists())
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
        }
    }

    @Test
    fun recorderStopFailureSkipsTranscriptionAndCleansUp() = runTest {
        withFixture { fixture ->
            fixture.recorder.stopResult = null
            fixture.controller.start("chat-1")
            runCurrent()
            val file = fixture.recorder.startedFiles.single()

            fixture.controller.stop()
            runCurrent()

            assertEquals(listOf(ReplyError.MicrophoneCaptureFailed), fixture.errors)
            assertTrue(fixture.transcriptionService.requests.isEmpty())
            assertTrue(fixture.transcriptions.isEmpty())
            assertFalse(file.exists())
            assertEquals(1, fixture.recorder.releaseCount)
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
        }
    }

    @Test
    fun transcriptionFailureReportsTheDetailAndCleansUp() = runTest {
        withFixture { fixture ->
            fixture.transcriptionService.error = IOException("offline")
            fixture.controller.start("chat-1")
            runCurrent()
            val file = fixture.recorder.startedFiles.single()

            fixture.controller.stop()
            runCurrent()

            assertEquals(listOf(ReplyError.TranscriptionFailed("offline")), fixture.errors)
            assertTrue(fixture.transcriptions.isEmpty())
            assertFalse(file.exists())
            assertEquals(1, fixture.recorder.releaseCount)
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
        }
    }

    @Test
    fun aSecondStartIsIgnoredWhileRecording() = runTest {
        withFixture { fixture ->
            fixture.controller.start("first-chat")
            runCurrent()
            fixture.controller.start("second-chat")

            assertEquals(1, fixture.recorderFactoryCalls)
            assertEquals(1, fixture.recorder.startCount)
            assertEquals(VoiceInputStatus.Recording, fixture.controller.state.value.status)
            assertTrue(fixture.errors.isEmpty())
        }
    }

    @Test
    fun aSecondStopIsIgnoredWhileFinalizationIsPending() = runTest {
        withFixture { fixture ->
            fixture.controller.start("chat-1")
            runCurrent()
            fixture.controller.stop()
            fixture.controller.stop()
            runCurrent()

            assertEquals(1, fixture.recorder.stopCount)
            assertEquals(1, fixture.transcriptionService.requests.size)
            assertEquals(1, fixture.transcriptions.size)
        }
    }

    @Test
    fun cancelStopsAndCleansUpWithoutUpload() = runTest {
        withFixture { fixture ->
            fixture.controller.start("chat-1")
            runCurrent()
            val file = fixture.recorder.startedFiles.single()

            fixture.controller.cancel()

            assertEquals(VoiceInputStatus.Transcribing, fixture.controller.state.value.status)
            assertEquals(0, fixture.recorder.stopCount)
            runCurrent()

            assertEquals(1, fixture.recorder.stopCount)
            assertEquals(listOf("start", "stop", "release"), fixture.events)
            assertTrue(fixture.transcriptionService.requests.isEmpty())
            assertTrue(fixture.transcriptions.isEmpty())
            assertTrue(fixture.errors.isEmpty())
            assertFalse(file.exists())
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
        }
    }

    @Test
    fun stopThenCancelDuringStartupReturnsToIdle() = runTest {
        withFixture { fixture ->
            fixture.controller.start("chat-1")
            assertEquals(VoiceInputStatus.Starting, fixture.controller.state.value.status)

            fixture.controller.stop()
            fixture.controller.cancel()
            advanceTimeBy(VoiceInputController.START_CANCEL_TIMEOUT_MS)
            runCurrent()

            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
            assertTrue(fixture.recorder.startedFiles.isEmpty())
            assertTrue(fixture.transcriptionService.requests.isEmpty())
        }
    }

    @Test
    fun stopDuringBlockingStartupCleansUpBeforeCancelTimeout() = runTest {
        withFixture(realDispatchers = true) { fixture ->
            val startEntered = CountDownLatch(1)
            val finishStart = CountDownLatch(1)
            fixture.recorder.startEntered = startEntered
            fixture.recorder.finishStart = finishStart
            try {
                fixture.controller.start("chat-1")
                assertTrue(startEntered.await(5, TimeUnit.SECONDS))
                fixture.controller.stop()
                assertEquals(VoiceInputStatus.Transcribing, fixture.controller.state.value.status)
            } finally {
                finishStart.countDown()
            }

            withContext(Dispatchers.Default) {
                withTimeout(2_000) {
                    while (fixture.controller.state.value.status != VoiceInputStatus.Idle) delay(10)
                }
            }

            assertEquals(1, fixture.recorder.releaseCount)
            assertFalse(fixture.recorder.startedFiles.single().exists())
            assertTrue(fixture.errors.isEmpty())
        }
    }

    @Test
    fun staleStartupCleanupDoesNotResetANewerCancellation() = runTest {
        withFixture(realDispatchers = true, startCancelTimeoutMs = 2_000) { fixture ->
            val first = FakeAudioRecorder(fixture.events)
            val second = FakeAudioRecorder(fixture.events)
            val recorders = mutableListOf(first, second)
            fixture.recorderProvider = { recorders.removeAt(0) }
            val firstStartEntered = CountDownLatch(1)
            val finishFirstStart = CountDownLatch(1)
            val firstReleaseEntered = CountDownLatch(1)
            val finishFirstRelease = CountDownLatch(1)
            val secondStartEntered = CountDownLatch(1)
            val finishSecondStart = CountDownLatch(1)
            val secondReleaseEntered = CountDownLatch(1)
            val finishSecondRelease = CountDownLatch(1)
            first.startEntered = firstStartEntered
            first.finishStart = finishFirstStart
            first.releaseEntered = firstReleaseEntered
            first.finishRelease = finishFirstRelease
            second.startEntered = secondStartEntered
            second.finishStart = finishSecondStart
            second.releaseEntered = secondReleaseEntered
            second.finishRelease = finishSecondRelease
            try {
                fixture.controller.start("first-chat")
                assertTrue(firstStartEntered.await(5, TimeUnit.SECONDS))
                fixture.controller.stop()
                withContext(Dispatchers.Default) {
                    withTimeout(4_000) {
                        while (fixture.controller.state.value.status != VoiceInputStatus.Idle) delay(10)
                    }
                }

                fixture.controller.start("second-chat")
                assertTrue(secondStartEntered.await(5, TimeUnit.SECONDS))
                fixture.controller.stop()
                finishSecondStart.countDown()
                assertTrue(secondReleaseEntered.await(5, TimeUnit.SECONDS))
                finishFirstStart.countDown()
                assertTrue(firstReleaseEntered.await(5, TimeUnit.SECONDS))
                finishFirstRelease.countDown()
                withContext(Dispatchers.Default) { delay(100) }

                assertEquals(VoiceInputStatus.Transcribing, fixture.controller.state.value.status)
                finishSecondRelease.countDown()
                withContext(Dispatchers.Default) {
                    withTimeout(4_000) {
                        while (fixture.controller.state.value.status != VoiceInputStatus.Idle) delay(10)
                    }
                }
                assertFalse(first.startedFiles.single().exists())
                assertFalse(second.startedFiles.single().exists())
                assertTrue(fixture.errors.isEmpty())
            } finally {
                finishFirstStart.countDown()
                finishSecondStart.countDown()
                finishFirstRelease.countDown()
                finishSecondRelease.countDown()
            }
        }
    }

    @Test
    fun failedFileDeletionRetainsTheFileAndBlocksAnotherRecording() = runTest {
        withFixture { fixture ->
            fixture.controller.start("chat-1")
            runCurrent()
            val file = fixture.recorder.startedFiles.single()
            try {
                assertTrue(file.delete())
                assertTrue(file.mkdirs())
                File(file, "child").writeText("keep")

                fixture.controller.cancel()
                runCurrent()

                assertTrue(file.exists())
                assertEquals(listOf(ReplyError.MicrophoneCaptureFailed), fixture.errors)
                assertEquals(VoiceInputUiState(), fixture.controller.state.value)
                fixture.controller.start("another-chat")
                assertEquals(1, fixture.recorderFactoryCalls)
                assertEquals(2, fixture.errors.size)
            } finally {
                file.deleteRecursively()
            }
        }
    }

    @Test
    fun failedCaptureCleanupRetainsTheFileAndBlocksAnotherRecording() = runTest {
        withFixture { fixture ->
            fixture.recorder.releaseResult = false
            fixture.controller.start("chat-1")
            runCurrent()
            val file = fixture.recorder.startedFiles.single()

            fixture.controller.cancel()
            runCurrent()

            assertTrue(file.exists())
            assertEquals(listOf(ReplyError.MicrophoneCaptureFailed), fixture.errors)
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
            fixture.controller.start("another-chat")
            assertEquals(1, fixture.recorderFactoryCalls)
            assertEquals(2, fixture.errors.size)
        }
    }

    @Test
    fun permissionRevokedDuringStartupReportsPermissionDenied() = runTest {
        withFixture { fixture ->
            fixture.controller.start("chat-1")
            fixture.permissionGranted = false
            runCurrent()

            assertEquals(listOf(ReplyError.MicrophonePermissionDenied), fixture.errors)
            assertEquals(0, fixture.recorder.startCount)
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
        }
    }

    @Test
    fun terminalCaptureFailureStopsAndCleansUp() = runTest {
        withFixture { fixture ->
            fixture.controller.start("chat-1")
            runCurrent()
            val file = fixture.recorder.startedFiles.single()
            fixture.recorder.terminalFailure = IOException("microphone lost")

            advanceTimeBy(100)
            runCurrent()

            assertEquals(listOf(ReplyError.MicrophoneCaptureFailed), fixture.errors)
            assertTrue(fixture.transcriptionService.requests.isEmpty())
            assertFalse(file.exists())
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
        }
    }

    @Test
    fun oversizedRecordingIsNotUploaded() = runTest {
        withFixture { fixture ->
            fixture.controller.start("chat-1")
            runCurrent()
            val file = fixture.recorder.startedFiles.single()
            RandomAccessFile(file, "rw").use { it.setLength(VoiceInputController.MAX_UPLOAD_BYTES + 1) }

            fixture.controller.stop()
            runCurrent()

            assertEquals(listOf(ReplyError.RecordingTooLong), fixture.errors)
            assertTrue(fixture.transcriptionService.requests.isEmpty())
            assertFalse(file.exists())
        }
    }

    @Test
    fun staleRecordingIsDeletedBeforeANewCapture() = runTest {
        withFixture { fixture ->
            recordingDirectory.mkdirs()
            val stale = File(recordingDirectory, "stale.m4a").apply { writeText("stale") }

            fixture.controller.start(null)
            runCurrent()

            assertFalse(stale.exists())
            fixture.controller.cancel()
            runCurrent()
        }
    }

    @Test
    fun maximumDurationStopsAndUploadsTheRecording() = runTest {
        withFixture { fixture ->
            fixture.controller.start(null)
            runCurrent()

            advanceTimeBy(
                VoiceInputController.MAX_RECORDING_SAMPLES * VoiceInputController.SAMPLE_INTERVAL_MS,
            )
            runCurrent()

            assertEquals(1, fixture.recorder.stopCount)
            assertEquals(1, fixture.transcriptionService.requests.size)
            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
        }
    }

    @Test
    fun cancelDuringTranscriptionCleansUpWithoutADraftCallback() = runTest {
        withFixture { fixture ->
            fixture.transcriptionService.await = true
            fixture.controller.start("chat-1")
            runCurrent()
            val file = fixture.recorder.startedFiles.single()
            fixture.controller.stop()
            runCurrent()
            assertEquals(VoiceInputStatus.Transcribing, fixture.controller.state.value.status)

            fixture.controller.cancel()
            runCurrent()

            assertEquals(VoiceInputUiState(), fixture.controller.state.value)
            assertTrue(fixture.transcriptions.isEmpty())
            assertTrue(fixture.errors.isEmpty())
            assertFalse(file.exists())
        }
    }

    private suspend fun TestScope.withFixture(
        apiKey: String = "sk-test",
        audioModel: OpenRouterModel? = AUDIO_MODEL,
        realDispatchers: Boolean = false,
        startCancelTimeoutMs: Long = VoiceInputController.START_CANCEL_TIMEOUT_MS,
        block: suspend TestScope.(Fixture) -> Unit,
    ) {
        val fixture = Fixture(this, apiKey, audioModel, realDispatchers, startCancelTimeoutMs)
        try {
            this.block(fixture)
        } finally {
            fixture.close()
        }
    }

    private inner class Fixture(
        testScope: TestScope,
        apiKey: String,
        audioModel: OpenRouterModel?,
        realDispatchers: Boolean,
        startCancelTimeoutMs: Long,
    ) {
        val events = mutableListOf<String>()
        var permissionGranted = true
        val recorder = FakeAudioRecorder(events)
        var recorderProvider: () -> FakeAudioRecorder = { recorder }
        val transcriptionService = FakeAudioTranscriptionService(events)
        val transcriptions = mutableListOf<Pair<String?, String>>()
        val errors = mutableListOf<ReplyError>()
        var recorderFactoryCalls = 0
            private set

        private val dispatcher: CoroutineDispatcher = if (realDispatchers) {
            Dispatchers.IO
        } else {
            StandardTestDispatcher(testScope.testScheduler)
        }
        private val scope = CoroutineScope(
            SupervisorJob() + if (realDispatchers) Dispatchers.Default else dispatcher,
        )
        val controller: VoiceInputController

        init {
            settings.saveOpenRouterKey(apiKey)
            if (audioModel != null) settings.saveAudioModel(audioModel)
            controller = VoiceInputController(
                settingsRepository = settings,
                transcriptionService = transcriptionService,
                recordingDirectory = recordingDirectory,
                recorderFactory = {
                    recorderFactoryCalls++
                    recorderProvider()
                },
                permissionGranted = { permissionGranted },
                scope = scope,
                storageDispatcher = dispatcher,
                onTranscription = { chatId, text -> transcriptions.add(chatId to text) },
                onError = { error -> errors.add(error) },
                startCancelTimeoutMs = startCancelTimeoutMs,
            )
        }

        fun close() {
            controller.close()
            scope.cancel()
        }
    }

    private class FakeAudioRecorder(
        private val events: MutableList<String>,
    ) : AudioRecorder {
        var startResult = true
        var releaseResult = true
        var startError: Exception? = null
        var startEntered: CountDownLatch? = null
        var finishStart: CountDownLatch? = null
        var releaseEntered: CountDownLatch? = null
        var finishRelease: CountDownLatch? = null
        var stopResult: Long? = 1_000L
        var stopError: Exception? = null
        var terminalFailure: Exception? = null
        var amplitude = 0
        val amplitudes = mutableListOf<Int>()
        val startedFiles = mutableListOf<File>()
        var startCount = 0
        var stopCount = 0
        var releaseCount = 0

        override fun start(file: File): Boolean {
            events.add("start")
            startCount++
            startedFiles.add(file)
            file.writeText("audio")
            startEntered?.countDown()
            finishStart?.let { check(it.await(5, TimeUnit.SECONDS)) }
            startError?.let { throw it }
            return startResult
        }

        override fun stop(): Long? {
            events.add("stop")
            stopCount++
            stopError?.let { throw it }
            return stopResult
        }

        override fun maxAmplitude(): Int = if (amplitudes.isEmpty()) amplitude else amplitudes.removeAt(0)

        override fun terminalFailure(): Exception? = terminalFailure

        override fun release(): Boolean {
            events.add("release")
            releaseCount++
            releaseEntered?.countDown()
            finishRelease?.let { check(it.await(5, TimeUnit.SECONDS)) }
            return releaseResult
        }
    }

    private class FakeAudioTranscriptionService(
        private val events: MutableList<String>,
    ) : AudioTranscriptionService {
        var result = "transcribed text"
        var error: Exception? = null
        var await = false
        val requests = mutableListOf<TranscriptionRequest>()

        override suspend fun transcribe(apiKey: String, modelId: String, file: File): String {
            events.add("transcribe")
            requests.add(TranscriptionRequest(apiKey, modelId, file))
            if (await) awaitCancellation()
            error?.let { throw it }
            return result
        }
    }

    private data class TranscriptionRequest(
        val apiKey: String,
        val modelId: String,
        val file: File,
    )

    private companion object {
        val AUDIO_MODEL = OpenRouterModel(
            id = "openai/gpt-4o-mini-transcribe",
            name = "OpenAI: Transcription",
        )
    }
}
