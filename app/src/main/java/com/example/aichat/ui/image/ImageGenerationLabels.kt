package com.example.aichat.ui.image

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.aichat.R
import com.example.aichat.ui.generation.GenerationParameterErrorReason
import com.example.aichat.ui.video.formatVideoNumber
import com.example.aichat.ui.video.videoParameterLabel

@Composable
internal fun imageParameterLabel(name: String): String = when (name) {
    "n" -> stringResource(R.string.image_parameter_count)
    "output_format" -> stringResource(R.string.image_parameter_output_format)
    "output_compression" -> stringResource(R.string.image_parameter_output_compression)
    "background" -> stringResource(R.string.image_parameter_background)
    "frame_count" -> stringResource(R.string.video_parameter_frames)
    "frame_duration_ms" -> stringResource(R.string.image_parameter_frame_duration)
    else -> videoParameterLabel(name)
}

@Composable
internal fun imageGenerationErrorText(error: ImageGenerationError): String = when (error) {
    ImageGenerationError.SizeConflict -> stringResource(R.string.video_error_size_conflict)
    is ImageGenerationError.InvalidParameter -> {
        val label = imageParameterLabel(error.parameter)
        when (error.reason) {
            GenerationParameterErrorReason.Choice -> stringResource(R.string.video_error_parameter_choice, label)
            GenerationParameterErrorReason.Integer -> stringResource(R.string.video_error_parameter_integer, label)
            GenerationParameterErrorReason.Number -> stringResource(R.string.video_error_parameter_number, label)
            GenerationParameterErrorReason.UnsupportedType -> stringResource(R.string.video_error_parameter_type, label)
            GenerationParameterErrorReason.Range -> when {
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
}
