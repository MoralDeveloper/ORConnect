package com.example.aichat.ui.image

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.aichat.R
import com.example.aichat.ui.generation.GenerationParameterErrorReason
import com.example.aichat.ui.video.formatVideoNumber
import com.example.aichat.ui.video.videoParameterLabel

@Composable
internal fun imageGenerationErrorText(error: ImageGenerationError): String = when (error) {
    ImageGenerationError.SizeConflict -> stringResource(R.string.video_error_size_conflict)
    is ImageGenerationError.InvalidParameter -> {
        val label = videoParameterLabel(error.parameter)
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
