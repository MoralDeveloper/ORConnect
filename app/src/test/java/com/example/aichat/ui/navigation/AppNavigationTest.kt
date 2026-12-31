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
import com.example.aichat.R
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatHistoryRepository
import com.example.aichat.data.chat.OpenRouterChatService
import com.example.aichat.data.models.ImageGenerationCapabilities
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.ModalityDescriptor
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.ModelsTransport
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.models.VideoGenerationCapabilities
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.data.settings.testSecretCipher
import com.example.aichat.ui.theme.AIChatTheme
import java.io.File
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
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
    fun videoParametersAreEditedInTheMainScreenModelSettingsSheet() {
        val model = navigationVideoModel()
        val repository = setNavigation(selectedModel = model)
        openModelSettingsSheet()
        val resolution = context.getString(R.string.video_parameter_resolution)

        composeTestRule.onNodeWithText(resolution).assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("1080p").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            mapOf("resolution" to "1080p"),
            repository.loadModelVideoSettings(model.id).values,
        )
        closeModelSettingsSheet()
        openModelSettingsSheet()

        composeTestRule.onNodeWithText("1080p").assertIsDisplayed()
    }

    @Test
    fun imageParametersAreEditedInTheMainScreenModelSettingsSheet() {
        val model = navigationImageModel()
        val repository = setNavigation(selectedModel = model)
        openModelSettingsSheet()
        val resolution = context.getString(R.string.video_parameter_resolution)

        composeTestRule.onNodeWithText(resolution).assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("2K").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            mapOf("resolution" to "2K"),
            repository.loadModelImageSettings(model.id).values,
        )
        closeModelSettingsSheet()
        openModelSettingsSheet()

        composeTestRule.onNodeWithText("2K").assertIsDisplayed()
    }

    @Test
    fun dualCapabilityModelShowsOnlyVideoParameters() {
        setNavigation(selectedModel = navigationDualModel())
        openModelSettingsSheet()

        composeTestRule.onNodeWithText(context.getString(R.string.video_parameter_resolution))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.image_parameter_count))
            .assertDoesNotExist()
    }

    private fun openModelSettingsSheet() {
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.add)).performClick()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.model_settings)).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(context.getString(R.string.model_settings_streaming)).assertIsDisplayed()
    }

    private fun closeModelSettingsSheet() {
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        composeTestRule.waitForIdle()
        val streaming = context.getString(R.string.model_settings_streaming)
        assertTrue(composeTestRule.onAllNodesWithText(streaming).fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.settings)).assertIsDisplayed()
    }

    private fun setNavigation(
        keyboard: SoftwareKeyboardController = FakeKeyboardController(),
        selectedModel: OpenRouterModel? = null,
    ): SettingsRepository {
        val preferences = context.getSharedPreferences(SettingsRepository.PreferencesName, Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        val repository = SettingsRepository(preferences, testSecretCipher())
        repository.saveSelectedModel(selectedModel)
        val attachments = ChatAttachments(File(context.filesDir, "attachments"))
        composeTestRule.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                AIChatTheme {
                    AppNavigation(
                        settingsRepository = repository,
                        modelsRepository = ModelsRepository(repository, EmptyModelsTransport),
                        chatService = OpenRouterChatService(client = OkHttpClient(), attachments = attachments),
                        chatHistoryRepository = ChatHistoryRepository(File(context.filesDir, "chats"), attachments),
                        chatAttachments = attachments,
                    )
                }
            }
        }
        return repository
    }

    private object EmptyModelsTransport : ModelsTransport {
        override suspend fun get(url: String, bearerToken: String?): String = EmptyCatalog
    }

    private class FakeKeyboardController : SoftwareKeyboardController {
        var hides = 0
            private set

        override fun show() = Unit

        override fun hide() {
            hides++
        }
    }

    private companion object {
        const val EmptyCatalog = """{"data":[]}"""

        fun navigationImageModel() = OpenRouterModel(
            id = "vendor/image",
            name = "vendor/image",
            architecture = ModelArchitecture(
                inputModalities = listOf("text"),
                outputModalities = listOf("image"),
            ),
            endpoints = listOf("/api/v1/images"),
            imageGeneration = ImageGenerationCapabilities(
                inputModalities = listOf(ModalityDescriptor(type = "text")),
                outputModalities = listOf(
                    ModalityDescriptor(
                        type = "image",
                        supportedParameters = mapOf(
                            "resolution" to ParameterDescriptor(
                                type = "enum",
                                values = listOf(JsonPrimitive("1K"), JsonPrimitive("2K")),
                                default = JsonPrimitive("1K"),
                            ),
                        ),
                    ),
                ),
            ),
        )

        fun navigationDualModel(): OpenRouterModel {
            val video = navigationVideoModel()
            val image = navigationImageModel()
            val imageCapabilities = requireNotNull(image.imageGeneration)
            return video.copy(
                id = "vendor/dual",
                architecture = ModelArchitecture(
                    inputModalities = listOf("text"),
                    outputModalities = listOf("image", "video"),
                ),
                endpoints = listOf("/api/v1/images", "/api/v1/videos"),
                imageGeneration = imageCapabilities.copy(
                    outputModalities = listOf(
                        ModalityDescriptor(
                            type = "image",
                            supportedParameters = mapOf(
                                "n" to ParameterDescriptor(type = "integer", min = 1.0, max = 4.0),
                            ),
                        ),
                    ),
                ),
            )
        }

        fun navigationVideoModel() = OpenRouterModel(
            id = "vendor/video",
            name = "vendor/video",
            architecture = ModelArchitecture(
                inputModalities = listOf("text"),
                outputModalities = listOf("video"),
            ),
            endpoints = listOf("/api/v1/videos"),
            videoGeneration = VideoGenerationCapabilities(
                requiredInputModalities = listOf("text"),
                outputModalities = listOf(
                    ModalityDescriptor(
                        type = "video",
                        supportedParameters = mapOf(
                            "resolution" to ParameterDescriptor(
                                type = "enum",
                                values = listOf(JsonPrimitive("720p"), JsonPrimitive("1080p")),
                                default = JsonPrimitive("720p"),
                            ),
                        ),
                    ),
                ),
            ),
        )
    }
}
