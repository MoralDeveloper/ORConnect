package com.example.aichat.ui.video

import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.video.VideoGenerationRequest
import com.example.aichat.data.video.VideoJobStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

enum class VideoGenerationPhase {
    Idle,
    Submitting,
    Polling,
    Downloading,
    Completed,
}

enum class VideoParameterErrorReason {
    Choice,
    Integer,
    Number,
    Range,
    UnsupportedType,
}

sealed interface VideoGenerationError {
    data object ModelRequired : VideoGenerationError
    data object PromptRequired : VideoGenerationError
    data object ApiKeyRequired : VideoGenerationError
    data object CredentialChanged : VideoGenerationError
    data object SizeConflict : VideoGenerationError
    data class InvalidParameter(
        val parameter: String,
        val reason: VideoParameterErrorReason,
        val min: Double? = null,
        val max: Double? = null,
    ) : VideoGenerationError
    data class RequestFailed(val detail: String?) : VideoGenerationError
    data class JobEnded(val status: VideoJobStatus, val detail: String?) : VideoGenerationError
    data class DownloadFailed(val detail: String?) : VideoGenerationError
}

@Serializable
data class VideoGenerationOwner(
    val chatId: String,
    val messageIndex: Int,
)

data class VideoGenerationRunnerState(
    val phase: VideoGenerationPhase = VideoGenerationPhase.Idle,
    val request: VideoGenerationRequest? = null,
    val modelName: String? = null,
    val owner: VideoGenerationOwner? = null,
    val createdAt: Long? = null,
    val jobId: String? = null,
    val jobStatus: VideoJobStatus? = null,
    val statusDetail: String? = null,
    val progress: Float? = null,
    val outputReference: String? = null,
    val error: VideoGenerationError? = null,
    val resumable: Boolean = false,
) {
    val modelId: String?
        get() = request?.model

    val isActive: Boolean
        get() = phase == VideoGenerationPhase.Submitting ||
            phase == VideoGenerationPhase.Polling ||
            phase == VideoGenerationPhase.Downloading

    val hasOwnedOutput: Boolean
        get() = phase == VideoGenerationPhase.Completed && outputReference != null
}

data class VideoGenerationOutput(
    val outputReference: String,
    val request: VideoGenerationRequest,
    val modelName: String,
    val owner: VideoGenerationOwner,
    val createdAt: Long,
    val jobId: String,
) {
    val modelId: String
        get() = request.model
}

data class VideoCatalogError(val detail: String?)

data class VideoGenerationUiState(
    val catalogLoading: Boolean = true,
    val catalogError: VideoCatalogError? = null,
    val models: List<OpenRouterModel> = emptyList(),
    val selectedModel: OpenRouterModel? = null,
    val prompt: String = "",
    val parameterValuesByModel: Map<String, Map<String, String>> = emptyMap(),
    val phase: VideoGenerationPhase = VideoGenerationPhase.Idle,
    val jobStatus: VideoJobStatus? = null,
    val statusDetail: String? = null,
    val progress: Float? = null,
    val outputReference: String? = null,
    val error: VideoGenerationError? = null,
) {
    val parameterValues: Map<String, String>
        get() = selectedModel?.id?.let(parameterValuesByModel::get).orEmpty()

    val parameters: Map<String, ParameterDescriptor>
        get() = selectedModel?.videoParameters.orEmpty()

    val isActive: Boolean
        get() = phase == VideoGenerationPhase.Submitting ||
            phase == VideoGenerationPhase.Polling ||
            phase == VideoGenerationPhase.Downloading
}

internal data class VideoParameterOption(val rawValue: String?)

internal fun videoParameterOptions(
    name: String,
    descriptor: ParameterDescriptor,
): List<VideoParameterOption> {
    val automatic = VideoParameterOption(null)
    return when {
        name == TaskParameter -> listOf(automatic) + descriptor.values
            .mapNotNull(::videoParameterRawValue)
            .filter { it == GenerateTask }
            .distinct()
            .map(::VideoParameterOption)
        descriptor.type.equals(BooleanParameterType, ignoreCase = true) -> listOf(
            automatic,
            VideoParameterOption(TrueParameterValue),
            VideoParameterOption(FalseParameterValue),
        )
        descriptor.values.isNotEmpty() ||
            descriptor.type.equals(EnumParameterType, ignoreCase = true) ->
            listOf(automatic) + descriptor.values
                .mapNotNull(::videoParameterRawValue)
                .distinct()
                .map(::VideoParameterOption)
        else -> emptyList()
    }
}

internal fun videoParameterRawValue(element: JsonElement): String? = when (element) {
    is JsonNull -> null
    is JsonPrimitive -> element.content
    else -> null
}

internal const val TaskParameter = "task"
internal const val GenerateTask = "generate"
internal const val SizeParameter = "size"
internal const val ResolutionParameter = "resolution"
internal const val AspectRatioParameter = "aspect_ratio"
internal const val BooleanParameterType = "boolean"
internal const val EnumParameterType = "enum"
internal const val TrueParameterValue = "true"
internal const val FalseParameterValue = "false"
