package com.example.aichat.ui.audio

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.aichat.R
import com.example.aichat.ui.generation.GenerationParameterErrorReason
import com.example.aichat.ui.video.formatVideoNumber
import com.example.aichat.ui.video.videoParameterLabel

@Composable
internal fun audioParameterLabel(name: String): String = when (name) {
    "voice" -> stringResource(R.string.audio_parameter_voice)
    "instructions" -> stringResource(R.string.audio_parameter_instructions)
    ResponseFormatParameter -> stringResource(R.string.image_parameter_output_format)
    "speed" -> stringResource(R.string.audio_parameter_speed)
    "language" -> stringResource(R.string.audio_parameter_language)
    "prompt" -> stringResource(R.string.audio_parameter_prompt)
    TimestampGranularitiesParameter -> stringResource(R.string.audio_parameter_timestamp_granularities)
    DiarizeParameter -> stringResource(R.string.audio_parameter_diarize)
    "keyterms" -> stringResource(R.string.audio_parameter_keyterms)
    else -> videoParameterLabel(name)
}

@Composable
internal fun audioGenerationErrorText(error: AudioGenerationError): String = when (error) {
    is AudioGenerationError.InvalidParameter -> {
        val label = audioParameterLabel(error.parameter)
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
    is AudioGenerationError.EmptyArray -> stringResource(
        R.string.audio_error_parameter_array_empty,
        audioParameterLabel(error.parameter),
    )
    is AudioGenerationError.TooManyItems -> stringResource(
        R.string.audio_error_parameter_max_items,
        error.maxItems,
        audioParameterLabel(error.parameter),
    )
}
