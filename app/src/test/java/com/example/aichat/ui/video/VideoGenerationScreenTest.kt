package com.example.aichat.ui.video

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.aichat.R
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.ModalityDescriptor
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.models.VideoGenerationCapabilities
import com.example.aichat.data.video.VideoJobStatus
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class VideoGenerationScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun modelMenuReturnsThePickedModelAndCloses() {
        val first = videoModel("vendor/first")
        val second = videoModel("vendor/second")
        val picks = mutableListOf<String>()
        setContent(
            state = sampleState(models = listOf(first, second), selectedModel = first),
            onModelSelect = { picks += it },
        )

        composeTestRule.onNodeWithText("vendor/first").performClick()
        composeTestRule.onNodeWithText("vendor/second").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("vendor/second"), picks)
        composeTestRule.onAllNodesWithText("vendor/second").assertCountEquals(0)
    }

    @Test
    fun booleanParameterMenuReturnsTrueAndCloses() {
        val picks = mutableListOf<Pair<String, String>>()
        setContent(
            onParameterChange = { name, value -> picks += name to value },
        )
        val trigger = context.getString(
            R.string.video_parameter_value,
            context.getString(R.string.video_parameter_generate_audio),
            context.getString(R.string.video_parameter_automatic),
        )

        composeTestRule.onNodeWithText(trigger).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.video_parameter_true))
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("generate_audio" to "true"), picks)
        composeTestRule.onAllNodesWithText(context.getString(R.string.video_parameter_true))
            .assertCountEquals(0)
    }

    @Test
    fun taskMenuOffersOnlyGenerateAndAutomatic() {
        setContent()
        val trigger = context.getString(
            R.string.video_parameter_value,
            context.getString(R.string.video_parameter_task),
            context.getString(R.string.video_parameter_automatic),
        )

        composeTestRule.onNodeWithText(trigger).performClick()

        composeTestRule.onNodeWithText(context.getString(R.string.video_parameter_automatic))
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithText(context.getString(R.string.video_parameter_generate))
            .assertCountEquals(2)
        composeTestRule.onAllNodesWithText("upscale").assertCountEquals(0)
    }

    @Test
    fun generateButtonInvokesTheCallback() {
        var calls = 0
        setContent(onGenerate = { calls++ })

        composeTestRule.onNodeWithText(context.getString(R.string.video_generate)).performClick()

        assertEquals(1, calls)
    }

    @Test
    fun stopButtonInvokesTheCallbackWhilePolling() {
        var calls = 0
        setContent(
            state = sampleState().copy(
                phase = VideoGenerationPhase.Polling,
                jobStatus = VideoJobStatus.in_progress,
                progress = 0.5f,
            ),
            onStop = { calls++ },
        )

        composeTestRule.onNodeWithText(context.getString(R.string.stop)).performClick()

        assertEquals(1, calls)
    }

    @Test
    fun credentialChangedErrorExplainsHowToStartANewJob() {
        val message = context.getString(R.string.video_error_credential_changed)
        setContent(
            state = sampleState().copy(error = VideoGenerationError.CredentialChanged),
        )

        composeTestRule.onNodeWithText(message).assertIsDisplayed()
        assertEquals("API key changed. Tap Generate again to start a new job.", message)
    }

    private fun setContent(
        state: VideoGenerationUiState = sampleState(),
        onModelSelect: (String) -> Unit = {},
        onParameterChange: (String, String) -> Unit = { _, _ -> },
        onGenerate: () -> Unit = {},
        onStop: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                VideoGenerationContent(
                    uiState = state,
                    onModelSelect = onModelSelect,
                    onParameterChange = onParameterChange,
                    onGenerate = onGenerate,
                    onStop = onStop,
                )
            }
        }
    }

    private companion object {
        fun videoModel(id: String = "vendor/video"): OpenRouterModel {
            val parameters = linkedMapOf(
                "generate_audio" to ParameterDescriptor(type = "boolean", default = JsonPrimitive(false)),
                "task" to ParameterDescriptor(
                    type = "enum",
                    values = listOf(JsonPrimitive("generate"), JsonPrimitive("upscale")),
                ),
            )
            return OpenRouterModel(
                id = id,
                name = id,
                architecture = ModelArchitecture(outputModalities = listOf("video")),
                endpoints = listOf("/api/v1/videos"),
                videoGeneration = VideoGenerationCapabilities(
                    requiredInputModalities = listOf("text"),
                    outputModalities = listOf(
                        ModalityDescriptor(type = "video", supportedParameters = parameters),
                    ),
                ),
            )
        }

        fun sampleState(
            models: List<OpenRouterModel> = listOf(videoModel()),
            selectedModel: OpenRouterModel? = models.firstOrNull(),
        ) = VideoGenerationUiState(
            catalogLoading = false,
            models = models,
            selectedModel = selectedModel,
            prompt = "A paper boat on a pond",
        )
    }
}
