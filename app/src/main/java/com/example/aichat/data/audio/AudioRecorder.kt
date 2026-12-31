package com.example.aichat.data.audio

import java.io.File

interface AudioRecorder {
    fun start(file: File): Boolean

    fun stop(): Long?

    fun maxAmplitude(): Int

    fun terminalFailure(): Exception? = null

    fun release(): Boolean

    companion object {
        const val SAMPLE_RATE_HZ = 44_100
        const val MAX_AMPLITUDE = 32_767
    }
}
