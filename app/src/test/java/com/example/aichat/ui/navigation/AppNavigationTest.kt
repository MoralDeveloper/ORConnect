package com.example.aichat.ui.navigation

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.aichat.R
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatHistoryRepository
import com.example.aichat.data.chat.OpenRouterChatService
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.ModelsTransport
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.testSecretCipher
import com.example.aichat.data.video.VideoGenerationRequest
import com.example.aichat.data.video.VideoGenerationService
import com.example.aichat.data.video.VideoJob
import com.example.aichat.data.video.VideoJobStatus
import com.example.aichat.ui.theme.AIChatTheme
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.OutputStream
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
class AppNavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theSettingsButtonOpensSettingsAndBackReturnsToTheMainScreen() {
        setNavigation()
        val keyLabel = context.getString(R.string.settings_openrouter_key)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.settings)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(keyLabel).assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithText(keyLabel).fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.settings)).assertIsDisplayed()
    }

    @Test
    fun changingScreensHidesTheKeyboard() {
        val keyboard = FakeKeyboardController()
        setNavigation(keyboard)

        composeTestRule.onNode(hasSetTextAction()).performClick()
        assertEquals(0, keyboard.hides)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.settings)).performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, keyboard.hides)

        composeTestRule.onNode(hasSetTextAction()).performClick()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, keyboard.hides)
    }

    @Test
    fun videoRouteRetainsTheActivityViewModelAcrossBackNavigation() {
        val transport = FakeModelsTransport { url, _ -> navigationCatalog(url) }
        val videoService = FakeVideoGenerationService()
        val repository = setNavigation(transport = transport, videoService = videoService)
        val videoCatalogUrl = VideoCatalogUrl
        assertEquals(0, transport.requests.count { it == videoCatalogUrl })

        openVideoRoute()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("vendor/video").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNode(hasSetTextAction()).performTextInput("Persistent prompt")
        repository.saveOpenRouterKey("sk-navigation-test")
        composeTestRule.onNodeWithText(context.getString(R.string.video_generate)).performClick()
        composeTestRule.waitUntil(5_000) { videoService.statusCalls == 1 }
        composeTestRule.onNodeWithText(context.getString(R.string.stop)).assertIsDisplayed()
        val catalogLoads = transport.requests.count { it == videoCatalogUrl }
        assertEquals(1, catalogLoads)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(context.getString(R.string.select_model)).assertIsDisplayed()
        openVideoRoute()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Persistent prompt").assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.stop)).assertIsDisplayed()
        assertEquals(1, videoService.submitCalls)
        assertEquals(1, videoService.statusCalls)
        assertEquals(catalogLoads, transport.requests.count { it == videoCatalogUrl })
        composeTestRule.onNodeWithText(context.getString(R.string.stop)).performClick()
    }

    private fun openVideoRoute() {
        composeTestRule.onNodeWithText(context.getString(R.string.select_model)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.video_generation)).performClick()
        composeTestRule.waitForIdle()
    }

    private fun setNavigation(
        keyboard: SoftwareKeyboardController = FakeKeyboardController(),
        transport: ModelsTransport = FakeModelsTransport { _, _ -> EmptyCatalog },
        videoService: VideoGenerationService = FakeVideoGenerationService(),
    ): SettingsRepository {
        val preferences = context.getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE)
        val repository = SettingsRepository(preferences, testSecretCipher())
        val attachments = ChatAttachments(File(context.filesDir, "attachments"))
        composeTestRule.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                AIChatTheme {
                    AppNavigation(
                        settingsRepository = repository,
                        modelsRepository = ModelsRepository(repository, transport),
                        chatService = OpenRouterChatService(client = OkHttpClient(), attachments = attachments),
                        chatHistoryRepository = ChatHistoryRepository(File(context.filesDir, "chats"), attachments),
                        chatAttachments = attachments,
                        videoService = videoService,
                    )
                }
            }
        }
        return repository
    }

    private class FakeModelsTransport(
        private val respond: suspend (String, String?) -> String,
    ) : ModelsTransport {
        val requests = CopyOnWriteArrayList<String>()

        override suspend fun get(url: String, bearerToken: String?): String {
            requests += url
            return respond(url, bearerToken)
        }
    }

    private class FakeVideoGenerationService : VideoGenerationService {
        @Volatile
        var submitCalls = 0
            private set

        @Volatile
        var statusCalls = 0
            private set

        override suspend fun submit(
            apiKey: String,
            request: VideoGenerationRequest,
            idempotencyKey: String,
        ): VideoJob {
            submitCalls++
            return videoJob()
        }

        override suspend fun status(apiKey: String, pollingUrl: String): VideoJob {
            statusCalls++
            return videoJob()
        }

        override suspend fun download(apiKey: String, contentUrl: String, output: OutputStream) {
            output.write(1)
        }

        private fun videoJob() = VideoJob(
            id = "navigation-job",
            pollingUrl = "https://openrouter.ai/api/v1/videos/navigation-job",
            status = VideoJobStatus.in_progress,
            unsignedUrls = listOf("https://openrouter.ai/unsigned/navigation"),
        )
    }

    private companion object {
        const val EmptyCatalog = """{"data":[]}"""
        const val VideoCatalogUrl = "https://openrouter.ai/api/v1/videos/models"

        fun navigationCatalog(url: String): String = when {
            url == VideoCatalogUrl -> """
                {"data":[
                    {"id":"vendor/video","required_input_modalities":["text"],
                    "output_modalities":[{"type":"video","supported_parameters":{}}]}
                ]}
            """.trimIndent()
            url.contains("output_modalities=video") && url.contains("offset=0") -> """
                {"data":[
                    {"id":"vendor/video","name":"vendor/video",
                    "architecture":{"input_modalities":["text"],"output_modalities":["video"]},
                    "endpoints":["/api/v1/videos"]}
                ]}
            """.trimIndent()
            else -> EmptyCatalog
        }
    }

    private class FakeKeyboardController : SoftwareKeyboardController {
        var hides = 0
            private set

        override fun show() = Unit

        override fun hide() {
            hides++
        }
    }
}
