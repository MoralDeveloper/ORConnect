package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.settings.ModelSamplingSettings
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop

/**
 * The sampling rows of the model settings sheet. A row is shown for each parameter that the selected model lists in
 * [supportedParameters], and no row is shown for one it does not list. Each row has the parameter's name on the left
 * and its value in a text field on the right. An empty field leaves the parameter out of requests, so the provider
 * applies its own default.
 */
@Composable
internal fun ModelSamplingRows(
    supportedParameters: List<String>,
    sampling: ModelSamplingSettings,
    onSamplingChange: (ModelSamplingSettings) -> Unit,
) {
    if ("temperature" in supportedParameters) {
        SamplingNumberRow(R.string.model_settings_temperature, sampling.temperature, TemperatureScale) {
            onSamplingChange(sampling.copy(temperature = it))
        }
    }
    if ("top_p" in supportedParameters) {
        SamplingNumberRow(R.string.model_settings_top_p, sampling.topP, TopPScale) {
            onSamplingChange(sampling.copy(topP = it))
        }
    }
    if ("top_k" in supportedParameters) {
        SamplingNumberRow(R.string.model_settings_top_k, sampling.topK?.toFloat(), TopKScale) {
            onSamplingChange(sampling.copy(topK = it?.roundToInt()))
        }
    }
    if ("min_p" in supportedParameters) {
        SamplingNumberRow(R.string.model_settings_min_p, sampling.minP, MinPScale) {
            onSamplingChange(sampling.copy(minP = it))
        }
    }
    if ("top_a" in supportedParameters) {
        SamplingNumberRow(R.string.model_settings_top_a, sampling.topA, TopAScale) {
            onSamplingChange(sampling.copy(topA = it))
        }
    }
    if ("frequency_penalty" in supportedParameters) {
        SamplingNumberRow(R.string.model_settings_frequency_penalty, sampling.frequencyPenalty, FrequencyPenaltyScale) {
            onSamplingChange(sampling.copy(frequencyPenalty = it))
        }
    }
    if ("presence_penalty" in supportedParameters) {
        SamplingNumberRow(R.string.model_settings_presence_penalty, sampling.presencePenalty, PresencePenaltyScale) {
            onSamplingChange(sampling.copy(presencePenalty = it))
        }
    }
    if ("repetition_penalty" in supportedParameters) {
        SamplingNumberRow(
            R.string.model_settings_repetition_penalty,
            sampling.repetitionPenalty,
            RepetitionPenaltyScale,
        ) {
            onSamplingChange(sampling.copy(repetitionPenalty = it))
        }
    }
    if ("seed" in supportedParameters) {
        SamplingRow(
            label = R.string.model_settings_seed,
            value = sampling.seed,
            keyboardType = KeyboardType.Number,
            inputTransformation = SignedWholeInput,
            format = { it.toString() },
            parse = { text -> text.toIntOrNull() },
            errorText = stringResource(R.string.model_settings_seed_error),
        ) { onSamplingChange(sampling.copy(seed = it)) }
    }
}

/** The test tag of the sampling field for [label]. */
internal fun samplingFieldTestTag(@StringRes label: Int): String = "sampling_field_$label"

/** A row for a decimal or whole-number sampling value that is described by [scale]. */
@Composable
private fun SamplingNumberRow(
    @StringRes label: Int,
    value: Float?,
    scale: SamplingScale,
    onValueChange: (Float?) -> Unit,
) {
    val errorText = if (scale.decimals == 0) {
        stringResource(R.string.model_settings_top_k_error)
    } else {
        stringResource(R.string.model_settings_number_error, scale.range.start, scale.range.endInclusive)
    }
    SamplingRow(
        label = label,
        value = value,
        keyboardType = scale.keyboardType,
        inputTransformation = scale.inputTransformation,
        format = scale::format,
        parse = scale::parse,
        errorText = errorText,
        onValueChange = onValueChange,
    )
}

/**
 * The name of a sampling value on the left and a text field with its value on the right. [value] is the saved value,
 * or null when the parameter is left out. [parse] turns the text into a value, and returns null for text the field
 * does not accept. Empty text is saved as null. Text that [parse] rejects is not saved, and the field shows
 * [errorText] until it is fixed.
 */
@Composable
private fun <T : Any> SamplingRow(
    @StringRes label: Int,
    value: T?,
    keyboardType: KeyboardType,
    inputTransformation: InputTransformation,
    format: (T) -> String,
    parse: (String) -> T?,
    errorText: String,
    onValueChange: (T?) -> Unit,
) {
    val name = stringResource(label)
    // The text starts as the saved value. It is not reset when the value changes, because the model cannot change
    // while the sheet is open.
    val state = rememberTextFieldState(initialText = value?.let(format).orEmpty())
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
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = ServerToolsRowStartPadding, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            modifier = Modifier.weight(1f).padding(end = ServerToolsRowTrailingGap),
            style = MaterialTheme.typography.bodyLarge,
        )
        OutlinedTextField(
            state = state,
            modifier = Modifier
                .width(SamplingFieldWidth)
                .testTag(samplingFieldTestTag(label))
                // The field has no visible label, so its name is what a screen reader announces.
                .semantics { contentDescription = name },
            textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = inputTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            isError = !valid,
            supportingText = if (valid) null else { { Text(errorText) } },
        )
    }
}

/** The width of the text field that holds a sampling value. */
private val SamplingFieldWidth = 120.dp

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
 * How a sampling value is entered and shown: the [range] the field accepts and the number of [decimals] shown. Zero
 * decimals means a whole number.
 */
private class SamplingScale(
    val range: ClosedFloatingPointRange<Float>,
    val decimals: Int,
) {
    val keyboardType: KeyboardType get() = if (decimals == 0) KeyboardType.Number else KeyboardType.Decimal

    val inputTransformation: InputTransformation get() = if (decimals == 0) WholeInput else DecimalInput

    /** The number [text] holds, or null when it is not a number in [range]. A comma is read as a decimal point. */
    fun parse(text: String): Float? {
        val number = if (decimals == 0) text.toIntOrNull()?.toFloat() else text.replace(',', '.').toFloatOrNull()
        return number?.takeIf { it in range }
    }

    fun format(value: Float): String = "%.${decimals}f".format(value)
}

// The ranges are the ones the OpenRouter parameters docs list. The docs set no upper limit for Top K, so the field
// accepts any whole number of 0 or more.
private val TemperatureScale = SamplingScale(range = 0f..2f, decimals = 2)
private val TopPScale = SamplingScale(range = 0f..1f, decimals = 2)
private val TopKScale = SamplingScale(range = 0f..Int.MAX_VALUE.toFloat(), decimals = 0)
private val MinPScale = SamplingScale(range = 0f..1f, decimals = 2)
private val TopAScale = SamplingScale(range = 0f..1f, decimals = 2)
private val FrequencyPenaltyScale = SamplingScale(range = -2f..2f, decimals = 1)
private val PresencePenaltyScale = SamplingScale(range = -2f..2f, decimals = 1)
private val RepetitionPenaltyScale = SamplingScale(range = 0f..2f, decimals = 2)
