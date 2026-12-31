package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.settings.MaxChatMemory
import com.example.aichat.data.settings.MinChatMemory
import com.example.aichat.data.settings.ModelSamplingSettings
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop

/**
 * The sampling rows of the model settings sheet. A row is shown for each parameter that the selected model lists in
 * [supportedParameters], and no row is shown for one it does not list. Each number has its name, a text field with its
 * value, and a slider under them that moves the same value. A value that is not saved shows its default in the field,
 * but it is left out of requests until it is typed or moved, so the provider applies its own default. An empty field
 * leaves the parameter out too. The seed has no slider: it is a whole number typed in its field, and an empty field
 * leaves it out.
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
        SeedRow(seed = sampling.seed) { onSamplingChange(sampling.copy(seed = it)) }
    }
}

@Composable
internal fun ChatMemoryRow(value: Int?, onValueChange: (Int?) -> Unit) {
    val name = stringResource(R.string.chat_memory)
    val infinite = stringResource(R.string.chat_memory_infinite)
    val infiniteSliderValue = MaxChatMemory + 1
    val shown = value ?: infiniteSliderValue
    val state = rememberTextFieldState(initialText = value?.toString() ?: infinite)
    val sliderState = rememberSliderState(
        value = shown.coerceIn(MinChatMemory, infiniteSliderValue).toFloat(),
        trackRange = MinChatMemory.toFloat()..infiniteSliderValue.toFloat(),
    )
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    SideEffect {
        sliderState.value = shown.coerceIn(MinChatMemory, infiniteSliderValue).toFloat()
    }
    LaunchedEffect(value, infinite) {
        val expected = value ?: infiniteSliderValue
        if (parseChatMemory(state.text.toString(), infinite, infiniteSliderValue) != expected) {
            val text = value?.toString() ?: infinite
            state.edit { replace(0, length, text) }
        }
    }
    LaunchedEffect(state, infinite) {
        snapshotFlow { state.text.toString() }
            .drop(1)
            .collect { text ->
                parseChatMemory(text, infinite, infiniteSliderValue)?.let { parsed ->
                    currentOnValueChange(parsed.takeIf { it in MinChatMemory..MaxChatMemory })
                }
            }
    }
    val errorText = if (parseChatMemory(state.text.toString(), infinite, infiniteSliderValue) == null) {
        stringResource(R.string.chat_memory_error, MinChatMemory, MaxChatMemory, infinite)
    } else {
        null
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = ServerToolsRowStartPadding)) {
        SamplingFieldRow(
            label = R.string.chat_memory,
            state = state,
            keyboardType = KeyboardType.Text,
            inputTransformation = InputTransformation { },
            errorText = errorText,
        )
        Slider(
            state = sliderState,
            onValueChange = { newValue ->
                val parsed = newValue.roundToInt()
                onValueChange(parsed.takeIf { it in MinChatMemory..MaxChatMemory })
            },
            modifier = Modifier
                .padding(vertical = SliderPadding)
                .testTag(samplingSliderTestTag(R.string.chat_memory))
                .semantics {
                    contentDescription = name
                    stateDescription = value?.toString() ?: infinite
                },
        )
    }
}

private fun parseChatMemory(text: String, infiniteLabel: String, infiniteValue: Int): Int? {
    val normalized = text.trim()
    if (normalized.equals(infiniteLabel, ignoreCase = true) || normalized == "∞") return infiniteValue
    return normalized.toIntOrNull()?.takeIf { it in MinChatMemory..MaxChatMemory }
}

/** The test tag of the sampling field for [label]. */
internal fun samplingFieldTestTag(@StringRes label: Int): String = "sampling_field_$label"

/** The test tag of the sampling slider for [label]. */
internal fun samplingSliderTestTag(@StringRes label: Int): String = "sampling_slider_$label"

/**
 * A name, a text field with the value, and a slider for one decimal or whole-number sampling value. [value] is the
 * saved value, or null when the parameter is left out. The field always shows a number: the default when [value] is
 * null, unless the user has cleared the field. Text that [SamplingScale.parse] rejects is not sent, and the field
 * shows an error until it is fixed.
 */
@Composable
private fun SamplingNumberRow(
    @StringRes label: Int,
    value: Float?,
    scale: SamplingScale,
    onValueChange: (Float?) -> Unit,
) {
    val name = stringResource(label)
    val shown = value ?: scale.default
    val state = rememberTextFieldState(initialText = scale.format(shown))
    val sliderState = rememberSliderState(value = shown.coerceIn(scale.sliderRange), trackRange = scale.sliderRange)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    // The slider shows the value, or the default while no value is saved. A typed value above the top of the slider
    // shows the slider at that top.
    SideEffect { sliderState.value = shown.coerceIn(scale.sliderRange) }
    LaunchedEffect(value) {
        // The field follows a change from the slider or from outside. Text that already means this value is left alone,
        // so text the user is typing is not overwritten. An empty field is one the user cleared, and it stays empty.
        if (value == null) {
            val default = scale.format(scale.default)
            if (state.text.isNotEmpty() && state.text.toString() != default) {
                state.edit { replace(0, length, default) }
            }
        } else {
            val typed = scale.parse(state.text.toString())
            if (typed == null || scale.format(typed) != scale.format(value)) {
                val text = scale.format(value)
                state.edit { replace(0, length, text) }
            }
        }
    }
    LaunchedEffect(state) {
        // The first text is the saved value, so it is not sent again.
        snapshotFlow { state.text.toString() }
            .drop(1)
            .collect { text ->
                if (text.isEmpty()) {
                    currentOnValueChange(null)
                } else {
                    scale.parse(text)?.let { currentOnValueChange(it) }
                }
            }
    }
    val text = state.text.toString()
    val errorText = when {
        text.isEmpty() || scale.parse(text) != null -> null
        scale.decimals == 0 -> stringResource(R.string.model_settings_top_k_error)
        else -> stringResource(R.string.model_settings_number_error, scale.range.start, scale.range.endInclusive)
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = ServerToolsRowStartPadding)) {
        SamplingFieldRow(
            label = label,
            state = state,
            keyboardType = scale.keyboardType,
            inputTransformation = scale.inputTransformation,
            errorText = errorText,
        )
        Slider(
            state = sliderState,
            onValueChange = { onValueChange(scale.snap(it)) },
            // The handle is as tall as the slider, so the space around the slider keeps it clear of the fields.
            modifier = Modifier
                .padding(vertical = SliderPadding)
                .testTag(samplingSliderTestTag(label))
                .semantics { contentDescription = name },
        )
    }
}

/**
 * The seed: a name and a text field with the whole number typed. [seed] is the saved seed, or null when it is left out.
 * An empty field is sent as null, and text that is not a whole number is not sent and shows an error.
 */
@Composable
private fun SeedRow(seed: Int?, onSeedChange: (Int?) -> Unit) {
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
    val text = state.text.toString()
    val valid = text.isEmpty() || text.toIntOrNull() != null
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = ServerToolsRowStartPadding)) {
        SamplingFieldRow(
            label = R.string.model_settings_seed,
            state = state,
            keyboardType = KeyboardType.Number,
            inputTransformation = SignedWholeInput,
            errorText = if (valid) null else stringResource(R.string.model_settings_seed_error),
        )
    }
}

/** The name of a sampling value on the left and its numeric text field on the right. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SamplingFieldRow(
    @StringRes label: Int,
    state: TextFieldState,
    keyboardType: KeyboardType,
    inputTransformation: InputTransformation,
    errorText: String?,
) {
    val name = stringResource(label)
    Row(verticalAlignment = Alignment.CenterVertically) {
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
                // The field has no inside label, so its name is what a screen reader announces.
                .semantics { contentDescription = name },
            textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = inputTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            isError = errorText != null,
            supportingText = if (errorText == null) null else { { Text(errorText) } },
            shape = OutlinedTextFieldDefaults.roundedShape,
        )
    }
}

/** The width of the text field that holds a sampling value. */
private val SamplingFieldWidth = 120.dp

/**
 * The space between a slider and the text fields above and below it. The slider's 48dp touch area has its 44dp handle
 * centred in it, so the handle starts 2dp inside that area. 6dp of padding puts each handle 8dp from the fields.
 */
internal val SliderPadding = 6.dp

/** Accepts digits, one decimal separator (a dot or a comma), and a minus sign at the start. */
private val DecimalInput = numberInput(decimal = true, signed = true)

/** Accepts digits only. */
internal val WholeInput = numberInput(decimal = false, signed = false)

/** Accepts digits and a minus sign at the start. */
internal val SignedWholeInput = numberInput(decimal = false, signed = true)

/** Rejects a change that leaves text the pattern does not match, so the text stays as it was. */
private fun numberInput(decimal: Boolean, signed: Boolean): InputTransformation {
    val sign = if (signed) "-?" else ""
    val fraction = if (decimal) "([.,]\\d*)?" else ""
    val pattern = Regex("$sign\\d*$fraction")
    return InputTransformation { if (!pattern.matches(asCharSequence())) revertAllChanges() }
}

/**
 * How a sampling value is entered and shown: the [range] the field accepts, the [sliderRange] the slider spans, the
 * [step] a move snaps to, the [default] value shown while the field is empty, and the number of [decimals] shown. Zero
 * decimals means a whole number.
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

// The ranges are the ones the OpenRouter parameters docs list. The docs set no upper limit for Top K, so its slider
// stops at 100 while the field accepts any whole number of 0 or more.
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
