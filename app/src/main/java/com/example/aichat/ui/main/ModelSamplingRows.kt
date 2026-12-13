package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.example.aichat.R
import com.example.aichat.data.settings.ModelSamplingSettings
import kotlinx.coroutines.flow.drop

/**
 * The sampling fields of the model settings sheet. A field is shown for each parameter that the selected model lists in
 * [supportedParameters], and none for one it does not list. Each field holds the value the request sends. An empty
 * field leaves the parameter out, so the provider applies its own default. Text outside the parameter's range, or text
 * that is not a number, is not saved, and the field shows an error until it is fixed.
 */
@Composable
internal fun ModelSamplingRows(
    supportedParameters: List<String>,
    sampling: ModelSamplingSettings,
    onSamplingChange: (ModelSamplingSettings) -> Unit,
) {
    if ("temperature" in supportedParameters) {
        DecimalSamplingField(R.string.model_settings_temperature, sampling.temperature, TemperatureRange) {
            onSamplingChange(sampling.copy(temperature = it))
        }
    }
    if ("top_p" in supportedParameters) {
        DecimalSamplingField(R.string.model_settings_top_p, sampling.topP, TopPRange) {
            onSamplingChange(sampling.copy(topP = it))
        }
    }
    if ("top_k" in supportedParameters) {
        SamplingField(
            label = R.string.model_settings_top_k,
            value = sampling.topK,
            keyboardType = KeyboardType.Number,
            inputTransformation = WholeInput,
            parse = { text -> text.toIntOrNull()?.takeIf { it >= 0 } },
            errorText = stringResource(R.string.model_settings_top_k_error),
        ) { onSamplingChange(sampling.copy(topK = it)) }
    }
    if ("min_p" in supportedParameters) {
        DecimalSamplingField(R.string.model_settings_min_p, sampling.minP, MinPRange) {
            onSamplingChange(sampling.copy(minP = it))
        }
    }
    if ("top_a" in supportedParameters) {
        DecimalSamplingField(R.string.model_settings_top_a, sampling.topA, TopARange) {
            onSamplingChange(sampling.copy(topA = it))
        }
    }
    if ("frequency_penalty" in supportedParameters) {
        DecimalSamplingField(
            R.string.model_settings_frequency_penalty,
            sampling.frequencyPenalty,
            FrequencyPenaltyRange,
        ) {
            onSamplingChange(sampling.copy(frequencyPenalty = it))
        }
    }
    if ("presence_penalty" in supportedParameters) {
        DecimalSamplingField(R.string.model_settings_presence_penalty, sampling.presencePenalty, PresencePenaltyRange) {
            onSamplingChange(sampling.copy(presencePenalty = it))
        }
    }
    if ("repetition_penalty" in supportedParameters) {
        DecimalSamplingField(
            R.string.model_settings_repetition_penalty,
            sampling.repetitionPenalty,
            RepetitionPenaltyRange,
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

/** A field for a decimal number that must lie within [range]. A comma is read as a decimal point. */
@Composable
private fun DecimalSamplingField(
    @StringRes label: Int,
    value: Float?,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float?) -> Unit,
) {
    SamplingField(
        label = label,
        value = value,
        keyboardType = KeyboardType.Decimal,
        inputTransformation = DecimalInput,
        parse = { text -> text.replace(',', '.').toFloatOrNull()?.takeIf { it in range } },
        errorText = stringResource(R.string.model_settings_number_error, range.start, range.endInclusive),
        onValueChange = onValueChange,
    )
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

// The ranges are the ones the OpenRouter parameters docs list. The docs set no upper limit for Top K.
private val TemperatureRange = 0f..2f
private val TopPRange = 0f..1f
private val MinPRange = 0f..1f
private val TopARange = 0f..1f
private val FrequencyPenaltyRange = -2f..2f
private val PresencePenaltyRange = -2f..2f
private val RepetitionPenaltyRange = 0f..2f
