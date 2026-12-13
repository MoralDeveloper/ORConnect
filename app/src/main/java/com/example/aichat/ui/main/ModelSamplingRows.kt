package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.example.aichat.R
import com.example.aichat.data.settings.ModelSamplingSettings
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop

/**
 * The sampling rows of the model settings sheet. A row is shown for each parameter that the selected model lists in
 * [supportedParameters], and no row is shown for one it does not list. Each number has a slider and a switch. While the
 * switch is off, the parameter is left out of requests, so the provider applies its own default, and the slider is
 * greyed out. Turning the switch on sends the slider's default value. The seed is a whole number typed in a text field,
 * and an empty field leaves it out.
 */
@Composable
internal fun ModelSamplingRows(
    supportedParameters: List<String>,
    sampling: ModelSamplingSettings,
    onSamplingChange: (ModelSamplingSettings) -> Unit,
) {
    if ("temperature" in supportedParameters) {
        SamplingSliderRow(R.string.model_settings_temperature, sampling.temperature, TemperatureScale) {
            onSamplingChange(sampling.copy(temperature = it))
        }
    }
    if ("top_p" in supportedParameters) {
        SamplingSliderRow(R.string.model_settings_top_p, sampling.topP, TopPScale) {
            onSamplingChange(sampling.copy(topP = it))
        }
    }
    if ("top_k" in supportedParameters) {
        SamplingSliderRow(R.string.model_settings_top_k, sampling.topK?.toFloat(), TopKScale) {
            onSamplingChange(sampling.copy(topK = it?.roundToInt()))
        }
    }
    if ("min_p" in supportedParameters) {
        SamplingSliderRow(R.string.model_settings_min_p, sampling.minP, MinPScale) {
            onSamplingChange(sampling.copy(minP = it))
        }
    }
    if ("top_a" in supportedParameters) {
        SamplingSliderRow(R.string.model_settings_top_a, sampling.topA, TopAScale) {
            onSamplingChange(sampling.copy(topA = it))
        }
    }
    if ("frequency_penalty" in supportedParameters) {
        SamplingSliderRow(R.string.model_settings_frequency_penalty, sampling.frequencyPenalty, FrequencyPenaltyScale) {
            onSamplingChange(sampling.copy(frequencyPenalty = it))
        }
    }
    if ("presence_penalty" in supportedParameters) {
        SamplingSliderRow(R.string.model_settings_presence_penalty, sampling.presencePenalty, PresencePenaltyScale) {
            onSamplingChange(sampling.copy(presencePenalty = it))
        }
    }
    if ("repetition_penalty" in supportedParameters) {
        SamplingSliderRow(
            R.string.model_settings_repetition_penalty,
            sampling.repetitionPenalty,
            RepetitionPenaltyScale,
        ) {
            onSamplingChange(sampling.copy(repetitionPenalty = it))
        }
    }
    if ("seed" in supportedParameters) {
        SeedField(sampling.seed) { onSamplingChange(sampling.copy(seed = it)) }
    }
}

/**
 * A slider with its name, the value it sends, and a switch. [value] is null while the parameter is off. Its slider
 * shows [SamplingScale.default] then, and cannot be moved until the switch is turned on.
 */
@Composable
private fun SamplingSliderRow(
    @StringRes label: Int,
    value: Float?,
    scale: SamplingScale,
    onValueChange: (Float?) -> Unit,
) {
    val name = stringResource(label)
    val shown = value ?: scale.default
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = ServerToolsRowStartPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = scale.format(shown),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(ServerToolsRowTrailingGap))
            // The label is the switch's name for screen readers, as in the switch rows.
            Switch(
                checked = value != null,
                onCheckedChange = { onValueChange(if (it) scale.default else null) },
                modifier = Modifier.semantics { contentDescription = name },
            )
        }
        val sliderState = rememberSliderState(value = shown, trackRange = scale.range)
        // The slider shows the value the parameter has, so its state follows the value after each change.
        SideEffect { sliderState.value = shown }
        Slider(
            state = sliderState,
            onValueChange = { onValueChange(scale.snap(it)) },
            enabled = value != null,
            modifier = Modifier.semantics { contentDescription = name },
        )
    }
}

/**
 * The seed field. [onSeedChange] gets each whole number typed, and null when the field is emptied. Text that is not a
 * whole number is not passed on, and the field shows it as an error.
 */
@Composable
private fun SeedField(seed: Int?, onSeedChange: (Int?) -> Unit) {
    // The text starts as the saved seed. It is not reset when the seed changes, because the model cannot change while
    // the sheet is open.
    val state = rememberTextFieldState(initialText = seed?.toString().orEmpty())
    val currentOnSeedChange by rememberUpdatedState(onSeedChange)
    LaunchedEffect(state) {
        // The first text is the saved seed, so it is not saved again.
        snapshotFlow { state.text.toString() }
            .drop(1)
            .collect { text ->
                if (text.isEmpty()) {
                    currentOnSeedChange(null)
                } else {
                    text.toIntOrNull()?.let { currentOnSeedChange(it) }
                }
            }
    }
    val valid = state.text.isEmpty() || state.text.toString().toIntOrNull() != null
    OutlinedTextField(
        state = state,
        modifier = Modifier.fillMaxWidth().padding(horizontal = ServerToolsRowStartPadding),
        label = { Text(stringResource(R.string.model_settings_seed)) },
        textStyle = MaterialTheme.typography.bodyLarge,
        lineLimits = TextFieldLineLimits.SingleLine,
        inputTransformation = SeedInput,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = !valid,
        supportingText = if (valid) null else { { Text(stringResource(R.string.model_settings_seed_error)) } },
    )
}

/** Rejects a change that leaves a character other than a digit, or a minus sign anywhere but the first place. */
private val SeedInput = InputTransformation {
    val valid = asCharSequence().withIndex().all { (index, char) ->
        char in '0'..'9' || (index == 0 && char == '-')
    }
    if (!valid) revertAllChanges()
}

/**
 * How a sampling slider covers its values: the [range] it spans, the [step] a move snaps to, the [default] value used
 * when the parameter is switched on, and the number of [decimals] shown.
 */
private class SamplingScale(
    val range: ClosedFloatingPointRange<Float>,
    val step: Float,
    val default: Float,
    val decimals: Int,
) {
    /** [value] moved to the nearest step, so the value sent is 0.7 and not 0.70000001. */
    fun snap(value: Float): Float = ((value / step).roundToInt() * step.toDouble()).toFloat()

    fun format(value: Float): String = "%.${decimals}f".format(value)
}

// The ranges and defaults are the ones the OpenRouter parameters docs list. The docs set no upper limit for Top K,
// so its slider stops at 100.
private val TemperatureScale = SamplingScale(range = 0f..2f, step = 0.05f, default = 1f, decimals = 2)
private val TopPScale = SamplingScale(range = 0f..1f, step = 0.01f, default = 1f, decimals = 2)
private val TopKScale = SamplingScale(range = 0f..100f, step = 1f, default = 0f, decimals = 0)
private val MinPScale = SamplingScale(range = 0f..1f, step = 0.01f, default = 0f, decimals = 2)
private val TopAScale = SamplingScale(range = 0f..1f, step = 0.01f, default = 0f, decimals = 2)
private val FrequencyPenaltyScale = SamplingScale(range = -2f..2f, step = 0.1f, default = 0f, decimals = 1)
private val PresencePenaltyScale = SamplingScale(range = -2f..2f, step = 0.1f, default = 0f, decimals = 1)
private val RepetitionPenaltyScale = SamplingScale(range = 0f..2f, step = 0.05f, default = 1f, decimals = 2)
