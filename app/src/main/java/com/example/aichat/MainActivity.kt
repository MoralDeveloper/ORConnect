package com.example.aichat

import android.content.Context.MODE_PRIVATE
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.aichat.data.audio.OpenRouterAudioGenerationService
import com.example.aichat.data.audio.OpenRouterAudioTranscriptionService
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatHistoryRepository
import com.example.aichat.data.chat.OpenRouterChatService
import com.example.aichat.data.image.OpenRouterImageGenerationService
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.video.OpenRouterVideoGenerationService
import com.example.aichat.ui.navigation.AppNavigation
import com.example.aichat.ui.theme.AIChatTheme
import okhttp3.OkHttpClient
import java.io.File
import kotlin.time.Duration.Companion.seconds

private const val ChatDirectoryName = "chats"
private const val LegacyChatHistoryFileName = "chats.json"
private const val AttachmentsDirectoryName = "attachments"
private const val StreamLogTag = "OpenRouterStream"
private const val FilesLogTag = "OpenRouterFiles"
private const val RequestLogTag = "OpenRouterRequest"

// Logcat drops lines longer than about 4000 bytes, so a long JSON is logged in pieces of this many characters.
private const val LogChunk = 3000

/** Logs a JSON string to logcat in pieces. Callers log only in debuggable builds, since the text holds the chat. */
private fun logJson(tag: String, json: String) {
    json.chunked(LogChunk).forEachIndexed { index, chunk -> Log.d(tag, "[$index] $chunk") }
}

/** Logs each line of [text] to logcat, so a summary of several lines reads as one line per entry. */
private fun logLines(tag: String, text: String) {
    text.lines().forEach { line -> Log.d(tag, line) }
}

class MainActivity : ComponentActivity() {
    private val settingsRepository by lazy {
        SettingsRepository(getSharedPreferences(SettingsRepository.PreferencesName, MODE_PRIVATE))
    }
    private val modelsRepository by lazy { ModelsRepository(settingsRepository) }
    private val transcriptionService by lazy {
        OpenRouterAudioTranscriptionService(
            client = OkHttpClient.Builder().readTimeout(60.seconds).build(),
        )
    }
    private val videoService by lazy {
        OpenRouterVideoGenerationService(
            client = OkHttpClient.Builder().readTimeout(120.seconds).build(),
        )
    }
    private val imageService by lazy {
        OpenRouterImageGenerationService(
            client = OkHttpClient.Builder().readTimeout(180.seconds).build(),
        )
    }
    private val audioService by lazy {
        OpenRouterAudioGenerationService(
            client = OkHttpClient.Builder().readTimeout(180.seconds).build(),
        )
    }
    private val chatAttachments by lazy { ChatAttachments(File(filesDir, AttachmentsDirectoryName)) }
    private val chatHistoryRepository by lazy {
        ChatHistoryRepository(
            directory = File(filesDir, ChatDirectoryName),
            attachments = chatAttachments,
            legacyFile = File(filesDir, LegacyChatHistoryFileName),
        )
    }
    // A reply can pause for a long time between chunks, so the read timeout is longer than the default.
    private val chatService by lazy {
        OpenRouterChatService(
            client = OkHttpClient.Builder().readTimeout(60.seconds).build(),
            attachments = chatAttachments,
            onStreamPayload = { payload -> if (isDebuggable()) logJson(StreamLogTag, payload) },
            // The messages name files and give their sizes and ids, not the chat text, so they are logged in every
            // build.
            onFileUploadEvent = { message -> Log.i(FilesLogTag, message) },
            // The summary holds the chat text, so it is logged only in debuggable builds.
            onRequestSummary = if (isDebuggable()) { summary -> logLines(RequestLogTag, summary) } else null,
        )
    }

    private fun isDebuggable(): Boolean = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AIChatTheme {
                AppNavigation(
                    settingsRepository = settingsRepository,
                    modelsRepository = modelsRepository,
                    chatService = chatService,
                    chatHistoryRepository = chatHistoryRepository,
                    chatAttachments = chatAttachments,
                    videoService = videoService,
                    imageService = imageService,
                    audioService = audioService,
                    transcriptionService = transcriptionService,
                )
            }
        }
    }
}
