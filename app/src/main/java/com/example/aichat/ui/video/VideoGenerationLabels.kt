package com.example.aichat.ui.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.aichat.R
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.video.VideoJobStatus
import java.math.BigDecimal

@Composable
internal fun videoParameterLabel(name: String): String = when (name) {
    "duration", "duration_seconds" -> stringResource(R.string.video_parameter_duration)
    ResolutionParameter -> stringResource(R.string.video_parameter_resolution)
    AspectRatioParameter -> stringResource(R.string.video_parameter_aspect_ratio)
    SizeParameter -> stringResource(R.string.video_parameter_size)
    TaskParameter -> stringResource(R.string.video_parameter_task)
    "seed" -> stringResource(R.string.video_parameter_seed)
    "generate_audio", "audio" -> stringResource(R.string.video_parameter_generate_audio)
    "quality" -> stringResource(R.string.video_parameter_quality)
    "fps", "frame_rate" -> stringResource(R.string.video_parameter_fps)
    "width" -> stringResource(R.string.video_parameter_width)
    "height" -> stringResource(R.string.video_parameter_height)
    "frames", "num_frames" -> stringResource(R.string.video_parameter_frames)
    "frame_images" -> stringResource(R.string.video_parameter_frame_images)
    "upscale_factor" -> stringResource(R.string.video_parameter_upscale_factor)
    "creativity" -> stringResource(R.string.video_parameter_creativity)
    "n" -> stringResource(R.string.image_parameter_count)
    "output_format" -> stringResource(R.string.image_parameter_output_format)
    "output_compression" -> stringResource(R.string.image_parameter_output_compression)
    "background" -> stringResource(R.string.image_parameter_background)
    "frame_count" -> stringResource(R.string.video_parameter_frames)
    "frame_duration_ms" -> stringResource(R.string.image_parameter_frame_duration)
    else -> name
}

@Composable
internal fun videoParameterValueLabel(option: VideoParameterOption): String = when (option.rawValue) {
    null -> stringResource(R.string.video_parameter_automatic)
    TrueParameterValue -> stringResource(R.string.video_parameter_true)
    FalseParameterValue -> stringResource(R.string.video_parameter_false)
    GenerateTask -> stringResource(R.string.video_parameter_generate)
    else -> option.rawValue.orEmpty()
}

@Composable
internal fun videoParameterDefaultLabel(name: String, descriptor: ParameterDescriptor): String? =
    descriptor.default?.let(::videoParameterRawValue)?.let { raw ->
        if (name == TaskParameter && raw != GenerateTask) {
            null
        } else {
            videoParameterValueLabel(VideoParameterOption(raw))
        }
    }

@Composable
internal fun videoStatusDetailText(detail: String): String = when (detail) {
    "submitting" -> stringResource(R.string.video_status_detail_submitting)
    "queued_at_provider" -> stringResource(R.string.video_status_detail_queued)
    "generating" -> stringResource(R.string.video_status_detail_generating)
    "finalizing" -> stringResource(R.string.video_status_detail_finalizing)
    else -> detail
}

@Composable
internal fun videoCatalogErrorText(error: VideoCatalogError): String {
    val generic = stringResource(R.string.video_catalog_error)
    return error.detail?.let { stringResource(R.string.video_error_with_detail, generic, it) } ?: generic
}

@Composable
internal fun videoGenerationErrorText(error: VideoGenerationError): String = when (error) {
    VideoGenerationError.ModelRequired -> stringResource(R.string.video_error_model)
    VideoGenerationError.PromptRequired -> stringResource(R.string.video_error_prompt)
    VideoGenerationError.ApiKeyRequired -> stringResource(R.string.video_error_api_key)
    VideoGenerationError.CredentialChanged -> stringResource(R.string.video_error_credential_changed)
    VideoGenerationError.SizeConflict -> stringResource(R.string.video_error_size_conflict)
    is VideoGenerationError.InvalidParameter -> videoParameterErrorText(error)
    is VideoGenerationError.RequestFailed -> withDetail(
        stringResource(R.string.video_error_generation),
        error.detail,
    )
    is VideoGenerationError.JobEnded -> withDetail(
        when (error.status) {
            VideoJobStatus.failed -> stringResource(R.string.video_error_job_failed)
            VideoJobStatus.cancelled -> stringResource(R.string.video_error_job_cancelled)
            VideoJobStatus.expired -> stringResource(R.string.video_error_job_expired)
            else -> stringResource(R.string.video_error_generation)
        },
        error.detail,
    )
    is VideoGenerationError.DownloadFailed -> withDetail(
        stringResource(R.string.video_error_download),
        error.detail,
    )
}

@Composable
private fun videoParameterErrorText(error: VideoGenerationError.InvalidParameter): String {
    val label = videoParameterLabel(error.parameter)
    return when (error.reason) {
        VideoParameterErrorReason.Choice -> stringResource(R.string.video_error_parameter_choice, label)
        VideoParameterErrorReason.Integer -> stringResource(R.string.video_error_parameter_integer, label)
        VideoParameterErrorReason.Number -> stringResource(R.string.video_error_parameter_number, label)
        VideoParameterErrorReason.UnsupportedType -> stringResource(R.string.video_error_parameter_type, label)
        VideoParameterErrorReason.Range -> when {
            error.min != null && error.max != null -> stringResource(
                R.string.video_error_parameter_range,
                label,
                formatVideoNumber(error.min),
                formatVideoNumber(error.max),
            )
            error.min != null -> stringResource(
                R.string.video_error_parameter_min,
                label,
                formatVideoNumber(error.min),
            )
            error.max != null -> stringResource(
                R.string.video_error_parameter_max,
                label,
                formatVideoNumber(error.max),
            )
            else -> stringResource(R.string.video_error_parameter_number, label)
        }
    }
}

@Composable
private fun withDetail(generic: String, detail: String?): String =
    detail?.let { stringResource(R.string.video_error_with_detail, generic, it) } ?: generic

internal fun formatVideoNumber(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
