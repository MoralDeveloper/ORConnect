package com.example.aichat.ui.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.models.ModelArchitecture
import com.example.aichat.data.models.ModalityDescriptor
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.models.VideoGenerationCapabilities
import com.example.aichat.data.video.VideoJobStatus
import com.example.aichat.ui.main.LocalChatAttachments
import com.example.aichat.ui.theme.AIChatTheme
import kotlin.io.path.createTempDirectory
import kotlinx.serialization.json.JsonPrimitive

private val VideoSampleAttachments = ChatAttachments(createTempDirectory("video-generation-sample").toFile())
private val VideoSampleReference = VideoSampleAttachments.save("video/mp4", ByteArray(4))

private val VideoSampleModel = OpenRouterModel(
    id = "vendor/video",
    name = "Vendor: Video",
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
                supportedParameters = linkedMapOf(
                    "duration" to ParameterDescriptor(
                        type = "integer",
                        default = JsonPrimitive(5),
                        min = 1.0,
                        max = 10.0,
                    ),
                    "resolution" to ParameterDescriptor(
                        type = "enum",
                        values = listOf(JsonPrimitive("720p"), JsonPrimitive("1080p")),
                        default = JsonPrimitive("720p"),
                    ),
                    "generate_audio" to ParameterDescriptor(
                        type = "boolean",
                        default = JsonPrimitive(false),
                    ),
                    "task" to ParameterDescriptor(
                        type = "enum",
                        values = listOf(JsonPrimitive("generate"), JsonPrimitive("upscale")),
                        default = JsonPrimitive("generate"),
                    ),
                ),
            ),
        ),
    ),
)

private val VideoIdleState = videoSampleState()
private val VideoEditingState = videoSampleState(
    prompt = "A paper boat floating on a pond",
    values = mapOf("duration" to "8", "generate_audio" to "true"),
)
private val VideoCatalogErrorState = VideoGenerationUiState(
    catalogLoading = false,
    catalogError = VideoCatalogError("HTTP 503"),
)
private val VideoCatalogEmptyState = VideoGenerationUiState(catalogLoading = false)
private val VideoValidationErrorState = videoSampleState(
    prompt = "A paper boat floating on a pond",
    values = mapOf("duration" to "12"),
).copy(
    error = VideoGenerationError.InvalidParameter(
        "duration",
        VideoParameterErrorReason.Range,
        1.0,
        10.0,
    ),
)
private val VideoServerErrorState = videoSampleState(prompt = "A paper boat floating on a pond").copy(
    error = VideoGenerationError.RequestFailed("HTTP 503: worker unavailable"),
)
private val VideoSubmittingState = videoSampleState(prompt = "A paper boat floating on a pond").copy(
    phase = VideoGenerationPhase.Submitting,
)
private val VideoQueuedState = videoSampleState(prompt = "A paper boat floating on a pond").copy(
    phase = VideoGenerationPhase.Polling,
    jobStatus = VideoJobStatus.pending,
    statusDetail = "queued_at_provider",
)
private val VideoGeneratingState = videoSampleState(prompt = "A paper boat floating on a pond").copy(
    phase = VideoGenerationPhase.Polling,
    jobStatus = VideoJobStatus.in_progress,
    statusDetail = "generating",
    progress = 0.45f,
)
private val VideoDownloadingState = videoSampleState(prompt = "A paper boat floating on a pond").copy(
    phase = VideoGenerationPhase.Downloading,
    jobStatus = VideoJobStatus.completed,
    progress = 1f,
)
private val VideoCompletedState = videoSampleState(prompt = "A paper boat floating on a pond").copy(
    phase = VideoGenerationPhase.Completed,
    jobStatus = VideoJobStatus.completed,
    progress = 1f,
    outputReference = VideoSampleReference,
)

@Composable
private fun VideoSample(state: VideoGenerationUiState) {
    CompositionLocalProvider(LocalChatAttachments provides VideoSampleAttachments) {
        AIChatTheme {
            VideoGenerationContent(uiState = state)
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoGenerationIdlePortrait() {
    VideoSample(VideoIdleState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoGenerationIdleLandscape() {
    VideoSample(VideoIdleState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoGenerationEditingPortrait() {
    VideoSample(VideoEditingState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoGenerationEditingLandscape() {
    VideoSample(VideoEditingState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoGenerationCatalogErrorPortrait() {
    VideoSample(VideoCatalogErrorState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoGenerationCatalogErrorLandscape() {
    VideoSample(VideoCatalogErrorState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoGenerationCatalogEmptyPortrait() {
    VideoSample(VideoCatalogEmptyState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoGenerationCatalogEmptyLandscape() {
    VideoSample(VideoCatalogEmptyState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoGenerationValidationErrorPortrait() {
    VideoSample(VideoValidationErrorState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoGenerationValidationErrorLandscape() {
    VideoSample(VideoValidationErrorState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoGenerationServerErrorPortrait() {
    VideoSample(VideoServerErrorState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoGenerationServerErrorLandscape() {
    VideoSample(VideoServerErrorState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoGenerationSubmittingPortrait() {
    VideoSample(VideoSubmittingState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoGenerationSubmittingLandscape() {
    VideoSample(VideoSubmittingState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoGenerationQueuedPortrait() {
    VideoSample(VideoQueuedState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoGenerationQueuedLandscape() {
    VideoSample(VideoQueuedState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoGenerationDeterminatePortrait() {
    VideoSample(VideoGeneratingState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoGenerationDeterminateLandscape() {
    VideoSample(VideoGeneratingState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoGenerationDownloadingPortrait() {
    VideoSample(VideoDownloadingState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoGenerationDownloadingLandscape() {
    VideoSample(VideoDownloadingState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun VideoGenerationCompletedPortrait() {
    VideoSample(VideoCompletedState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun VideoGenerationCompletedLandscape() {
    VideoSample(VideoCompletedState)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 320, heightDp = 640)
@Composable
fun VideoGenerationCompletedNarrow() {
    VideoSample(VideoCompletedState)
}

private fun videoSampleState(
    prompt: String = "",
    values: Map<String, String> = emptyMap(),
) = VideoGenerationUiState(
    catalogLoading = false,
    models = listOf(VideoSampleModel),
    selectedModel = VideoSampleModel,
    prompt = prompt,
    parameterValuesByModel = if (values.isEmpty()) {
        emptyMap()
    } else {
        mapOf(VideoSampleModel.id to values)
    },
)
