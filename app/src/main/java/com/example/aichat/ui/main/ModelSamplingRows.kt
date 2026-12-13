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
import androidx.compose.ui.platform.testTag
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
 * [supportedParameters], and no row is shown for one it does not list. Each number has a switch, a slider, and a text
 * field that holds the same number. While the switch is off, the parameter is left out of requests, so the provider
 * applies its own default. Turning the switch on sends the default value. The seed has no switch: it is a whole number
 * typed in a text field, and an empty field leaves it out.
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
        SamplingField(
            label = R.string.model_settings_seed,
            value = sampling.seed,
            keyboardType = KeyboardType.Number,
            inputTransformation = SignedWholeInput,
            parse = { text -> text.toIntOrNull() },
            errorText = stringResource(R.string.model_settings_seed_error),
        ) { onSamplingChange(sampling.copy(seed = it)) }
    }
}

/** The test tag of the sampling field for [label]. */
internal fun samplingFieldTestTag(@StringRes label: Int): String = "sampling_field_$label"

/**
 * A switch, a slider, and a text field for one sampling value. [value] is null while the parameter is off. Then the
 * slider and the field show [SamplingScale.default] and cannot be changed until the switch is turned on. Text that
 * [SamplingScale.parse] rejects is not sent, and the field shows an error until it is fixed.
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
    val state = rememberTextFieldState(initialText = scale.format(shown))
    val sliderState = rememberSliderState(value = shown.coerceIn(scale.sliderRange), trackRange = scale.sliderRange)
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    // The slider follows the value after each change. Its range stops at the top of the slider, so a larger typed
    // value shows the slider at that top.
    SideEffect { sliderState.value = shown.coerceIn(scale.sliderRange) }
    LaunchedEffect(shown) {
        // The field follows a change from the slider or the switch. Text that already means this value is left alone,
        // so text the user is typing is not overwritten.
        val typed = scale.parse(state.text.toString())
        if (typed == null || scale.format(typed) != scale.format(shown)) {
            val text = scale.format(shown)
            state.edit { replace(0, length, text) }
        }
    }
    LaunchedEffect(state) {
        // The first text is the saved value, so it is not sent again.
        snapshotFlow { state.text.toString() }
            .drop(1)
            .collect { text ->
                // While the switch is off, the field shows the default, which is not sent.
                if (currentValue != null) scale.parse(text)?.let { currentOnValueChange(it) }
            }
    }
    val valid = scale.parse(state.text.toString()) != null
    val errorText = if (scale.decimals == 0) {
        stringResource(R.string.model_settings_top_k_error)
    } else {
        stringResource(R.string.model_settings_number_error, scale.range.start, scale.range.endInclusive)
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = ServerToolsRowStartPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                state = state,
                modifier = Modifier.weight(1f).testTag(samplingFieldTestTag(label)),
                label = { Text(name) },
                textStyle = MaterialTheme.typography.bodyLarge,
                lineLimits = TextFieldLineLimits.SingleLine,
                inputTransformation = scale.inputTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = scale.keyboardType),
                enabled = value != null,
                isError = !valid,
                supportingText = if (valid) null else { { Text(errorText) } },
            )
            Spacer(Modifier.width(ServerToolsRowTrailingGap))
            // The label is the switch's name for screen readers, as in the switch rows.
            Switch(
                checked = value != null,
                onCheckedChange = { onValueChange(if (it) scale.default else null) },
                modifier = Modifier.semantics { contentDescription = name },
            )
        }
        Slider(
            state = sliderState,
            onValueChange = { onValueChange(scale.snap(it)) },
            enabled = value != null,
            modifier = Modifier.semantics { contentDescription = name },
        )
    }
}

/**
 * A text field for one sampling value. [value] is the saved value, or null when the parameter is left out. [parse]
 * turns the text into a value, and returns null for text the field does not accept. Empty text is reported as null.
 * Text that [parse] rejects is not reported, and the field shows [errorText].
 */
@Composable
private fun <T : Any> SamplingField(
    @StringRes label: Int,
    value: T?,
    keyboardType: KeyboardType,
    inputTransformation: InputTransformation,
    parse: (String) -> T?,
    errorText: String,
    onValueChange: (T?) -> Unit,
) {
    // The text starts as the saved value. It is not reset when the value changes, because the model cannot change
    // while the sheet is open.
    val state = rememberTextFieldState(initialText = value?.toString().orEmpty())
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(state) {
        // The first text is the saved value, so it is not saved again.
        snapshotFlow { state.text.toString() }
            .drop(1)
            .collect { text ->
                if (text.isEmpty()) {
                    currentOnValueChange(null)
                } else {
                    parse(text)?.let { currentOnValueChange(it) }
                }
            }
    }
    val valid = state.text.isEmpty() || parse(state.text.toString()) != null
    OutlinedTextField(
        state = state,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ServerToolsRowStartPadding)
            .testTag(samplingFieldTestTag(label)),
        label = { Text(stringResource(label)) },
        textStyle = MaterialTheme.typography.bodyLarge,
        lineLimits = TextFieldLineLimits.SingleLine,
        inputTransformation = inputTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        isError = !valid,
        supportingText = if (valid) null else { { Text(errorText) } },
    )
}

/** Accepts digits, one decimal separator (a dot or a comma), and a minus sign at the start. */
private val DecimalInput = numberInput(decimal = true, signed = true)

/** Accepts digits only. */
private val WholeInput = numberInput(decimal = false, signed = false)

/** Accepts digits and a minus sign at the start. */
private val SignedWholeInput = numberInput(decimal = false, signed = true)

/** Rejects a change that leaves text the pattern does not match, so the text stays as it was. */
private fun numberInput(decimal: Boolean, signed: Boolean): InputTransformation {
    val sign = if (signed) "-?" else ""
    val fraction = if (decimal) "([.,]\\d*)?" else ""
    val pattern = Regex("$sign\\d*$fraction")
    return InputTransformation { if (!pattern.matches(asCharSequence())) revertAllChanges() }
}

/**
 * How a sampling value is shown and entered: the [range] the field accepts, the [sliderRange] the slider spans, the
 * [step] a move snaps to, the [default] value used when the parameter is switched on, and the number of [decimals]
 * shown. Zero decimals means a whole number.
 */
private class SamplingScale(
    val range: ClosedFloatingPointRange<Float>,
    val sliderRange: ClosedFloatingPointRange<Float>,
    val step: Float,
    val default: Float,
    val decimals: Int,
) {
    val keyboardType: KeyboardType get() = if (decimals == 0) KeyboardType.Number else KeyboardType.Decimal

    val inputTransformation: InputTransformation get() = if (decimals == 0) WholeInput else DecimalInput

    /** The number [text] holds, or null when it is not a number in [range]. A comma is read as a decimal point. */
    fun parse(text: String): Float? {
        val number = if (decimals == 0) text.toIntOrNull()?.toFloat() else text.replace(',', '.').toFloatOrNull()
        return number?.takeIf { it in range }
    }

    /** [value] moved to the nearest step, so the value sent is 0.7 and not 0.70000001. */
    fun snap(value: Float): Float = ((value / step).roundToInt() * step.toDouble()).toFloat()

    fun format(value: Float): String = "%.${decimals}f".format(value)
}

// The ranges and defaults are the ones the OpenRouter parameters docs list. The docs set no upper limit for Top K, so
// its slider stops at 100 while the field accepts any whole number of 0 or more.
private val TemperatureScale = SamplingScale(
    range = 0f..2f, sliderRange = 0f..2f, step = 0.05f, default = 1f, decimals = 2,
)
private val TopPScale = SamplingScale(range = 0f..1f, sliderRange = 0f..1f, step = 0.01f, default = 1f, decimals = 2)
private val TopKScale = SamplingScale(
    range = 0f..Int.MAX_VALUE.toFloat(), sliderRange = 0f..100f, step = 1f, default = 0f, decimals = 0,
)
private val MinPScale = SamplingScale(range = 0f..1f, sliderRange = 0f..1f, step = 0.01f, default = 0f, decimals = 2)
private val TopAScale = SamplingScale(range = 0f..1f, sliderRange = 0f..1f, step = 0.01f, default = 0f, decimals = 2)
private val FrequencyPenaltyScale = SamplingScale(
    range = -2f..2f, sliderRange = -2f..2f, step = 0.1f, default = 0f, decimals = 1,
)
private val PresencePenaltyScale = SamplingScale(
    range = -2f..2f, sliderRange = -2f..2f, step = 0.1f, default = 0f, decimals = 1,
)
private val RepetitionPenaltyScale = SamplingScale(
    range = 0f..2f, sliderRange = 0f..2f, step = 0.05f, default = 1f, decimals = 2,
)
