package com.example.aichat

import android.content.Context.MODE_PRIVATE
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.aichat.data.chat.ChatHistoryRepository
import com.example.aichat.data.chat.OpenRouterChatService
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.ui.navigation.AppNavigation
import com.example.aichat.ui.theme.AIChatTheme
import okhttp3.OkHttpClient
import java.io.File
import kotlin.time.Duration.Companion.seconds

private const val ChatHistoryFileName = "chats.json"

class MainActivity : ComponentActivity() {
    private val settingsRepository by lazy {
        SettingsRepository(getSharedPreferences(SettingsRepository.PreferencesName, MODE_PRIVATE))
    }
    private val modelsRepository by lazy { ModelsRepository(settingsRepository) }
    private val chatHistoryRepository by lazy { ChatHistoryRepository(File(filesDir, ChatHistoryFileName)) }
    // A reply can pause for a long time between chunks, so the read timeout is longer than the default.
    private val chatService by lazy {
        OpenRouterChatService(OkHttpClient.Builder().readTimeout(60.seconds).build())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AIChatTheme {
                AppNavigation(
                    settingsRepository = settingsRepository,
                    modelsRepository = modelsRepository,
                    chatService = chatService,
                    chatHistoryRepository = chatHistoryRepository,
                )
            }
        }
    }
}
