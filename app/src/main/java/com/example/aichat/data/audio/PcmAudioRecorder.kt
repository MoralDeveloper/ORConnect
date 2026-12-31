package com.example.aichat.data.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal class PcmAudioRecorder(
    private val openEncoder: (File) -> PcmEncoder?,
) : AudioRecorder {
    private var capture: Capture? = null

    override fun start(file: File): Boolean {
        if (capture != null) return false
        val opened = Capture.open(file, openEncoder) ?: return false
        capture = opened
        opened.startThread()
        return true
    }

    override fun stop(): Long? {
        val active = capture ?: return null
        return active.finish().also { capture = null }
    }

    override fun maxAmplitude(): Int = capture?.takePeak() ?: 0

    override fun terminalFailure(): Exception? = capture?.terminalFailure()

    override fun release(): Boolean {
        val active = capture ?: return true
        return try {
            active.finish()
            capture = null
            true
        } catch (e: Exception) {
            Log.w(TAG, "Could not release the capture", e)
            false
        }
    }

    private class Capture private constructor(
        private val record: AudioRecord,
        private val encoder: PcmEncoder,
    ) {
        @Volatile
        private var running = true
        private val peak = AtomicInteger(0)
        private val thread = Thread { captureLoop() }.apply { name = "PcmAudioRecorder" }
        private var recordedMillis: Long? = null
        private var totalFrames = 0L

        @Volatile
        private var failure: Exception? = null

        fun startThread() {
            thread.start()
        }

        fun takePeak(): Int = peak.getAndSet(0)

        fun terminalFailure(): Exception? = failure

        fun finish(): Long? {
            running = false
            stopRecord()
            thread.join(STOP_TIMEOUT_MS)
            if (thread.isAlive) {
                releaseRecord()
                thread.join(STOP_TIMEOUT_MS)
            }
            if (thread.isAlive) {
                releaseEncoder()
                thread.join(STOP_TIMEOUT_MS)
            }
            check(!thread.isAlive) { "Recording did not stop" }
            return recordedMillis
        }

        private fun captureLoop() {
            var succeeded = false
            try {
                val block = ShortArray(BLOCK_FRAMES)
                while (running) {
                    val read = record.read(block, 0, block.size)
                    if (read < 0) {
                        if (!running) break
                        error("AudioRecord.read failed with $read")
                    }
                    if (read > 0) process(block, read)
                }
                if (totalFrames > 0) {
                    encoder.finish()
                    succeeded = true
                }
            } catch (e: Exception) {
                if (running) failure = e
                Log.w(TAG, "Recording failed", e)
            } finally {
                recordedMillis = if (succeeded) {
                    totalFrames * 1_000L / AudioRecorder.SAMPLE_RATE_HZ
                } else {
                    null
                }
                releaseAll()
            }
        }

        private fun process(block: ShortArray, count: Int) {
            var blockPeak = 0
            for (i in 0 until count) {
                val value = block[i].toInt()
                blockPeak = max(blockPeak, min(abs(value), AudioRecorder.MAX_AMPLITUDE))
            }
            peak.accumulateAndGet(blockPeak) { a, b -> max(a, b) }
            encoder.encode(block, count)
            totalFrames += count
        }

        private fun stopRecord() {
            try {
                record.stop()
            } catch (e: Exception) {
                Log.w(TAG, "Could not stop the audio source", e)
            }
        }

        private fun releaseRecord() {
            try {
                record.release()
            } catch (e: Exception) {
                Log.w(TAG, "Could not release the audio source", e)
            }
        }

        private fun releaseEncoder() {
            try {
                encoder.release()
            } catch (e: Exception) {
                Log.w(TAG, "Could not release the encoder", e)
            }
        }

        private fun releaseAll() {
            releaseRecord()
            releaseEncoder()
        }

        companion object {
            @SuppressLint("MissingPermission")
            fun open(file: File, openEncoder: (File) -> PcmEncoder?): Capture? {
                val minBufferBytes = AudioRecord.getMinBufferSize(
                    AudioRecorder.SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                if (minBufferBytes <= 0) return null
                val record = try {
                    AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        AudioRecorder.SAMPLE_RATE_HZ,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        max(minBufferBytes, BLOCK_FRAMES * BYTES_PER_FRAME * 2),
                    )
                } catch (e: SecurityException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Could not create the audio source", e)
                    return null
                }
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    record.release()
                    return null
                }

                var encoder: PcmEncoder? = null
                try {
                    encoder = openEncoder(file)
                    if (encoder == null) {
                        record.release()
                        return null
                    }
                    record.startRecording()
                    check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        "Microphone is busy"
                    }
                    return Capture(record, encoder)
                } catch (e: SecurityException) {
                    record.release()
                    encoder?.release()
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Could not start recording", e)
                    record.release()
                    encoder?.release()
                    return null
                }
            }
        }
    }

    private companion object {
        const val TAG = "PcmAudioRecorder"
        const val BLOCK_FRAMES = 1_024
        const val BYTES_PER_FRAME = 2
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
