package com.example.aichat.data.audio

import java.io.File

interface AudioTranscriptionService {
    suspend fun transcribe(apiKey: String, modelId: String, file: File): String
}
