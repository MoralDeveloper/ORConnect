package com.example.aichat.ui.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.collection.intListOf
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.models.ModelProvider
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.settings.FileParserEngine
import com.example.aichat.data.settings.ModelSamplingSettings
import com.example.aichat.ui.audio.AudioParameterSection
import com.example.aichat.ui.components.ModalSideSheet
import com.example.aichat.ui.components.ModalSideSheetContent
import com.example.aichat.ui.image.imageParameterLabel
import com.example.aichat.ui.image.isImageParameterApplicable
import com.example.aichat.ui.image.isValidImageParameterValue
import com.example.aichat.ui.theme.AIChatTheme
import com.example.aichat.ui.video.VideoParameterInput
import com.example.aichat.ui.video.VideoParameterOption
import com.example.aichat.ui.video.formatVideoNumber
import com.example.aichat.ui.video.videoParameterLabel
import com.example.aichat.ui.video.videoParameterOptions
import com.example.aichat.ui.video.videoParameterValueLabel
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.drop

/**
 * The model settings side sheet, opened from the "Model Settings" item in the input bar's plus menu. It slides in
 * from the end edge of the window, like the server tools sheet.
 */
@Composable
fun ModelSettingsSheet(
    zeroDataRetentionEnabled: Boolean,
    onZeroDataRetentionChange: (Boolean) -> Unit,
    modelProviders: List<ModelProvider>,
    activeProvider: ModelProvider?,
    onProviderChange: (ModelProvider?) -> Unit,
    streamingEnabled: Boolean,
    onStreamingChange: (Boolean) -> Unit,
    reasoningEnabled: Boolean,
    reasoningMandatory: Boolean,
    onReasoningChange: (Boolean) -> Unit,
    reasoningEffort: String?,
    reasoningEffortOptions: List<String>,
    onReasoningEffortChange: (String) -> Unit,
    fileParserEngine: FileParserEngine,
    fileParserEngineOptions: List<FileParserEngine>,
    onFileParserEngineChange: (FileParserEngine) -> Unit,
    sampling: ModelSamplingSettings,
    samplingParameters: List<String>,
    onSamplingChange: (ModelSamplingSettings) -> Unit,
    onDismissRequest: () -> Unit,
    videoParameters: Map<String, ParameterDescriptor> = emptyMap(),
    videoParameterValues: Map<String, String> = emptyMap(),
    onVideoParameterChange: (String, String) -> Unit = { _, _ -> },
    videoParametersEnabled: Boolean = true,
    imageParameters: Map<String, ParameterDescriptor> = emptyMap(),
    imageParameterValues: Map<String, String> = emptyMap(),
    onImageParameterChange: (String, String) -> Unit = { _, _ -> },
    imageParametersEnabled: Boolean = true,
    audioModel: OpenRouterModel? = null,
    audioParameterValues: Map<String, String> = emptyMap(),
    onAudioParameterChange: (String, String) -> Unit = { _, _ -> },
    audioParametersEnabled: Boolean = true,
) {
    // Whether the provider, reasoning effort, and file parser menus are open. They are kept across rotation, as the
    // menus belong to this sheet.
    var providerMenuOpen by rememberSaveable { mutableStateOf(false) }
    var effortMenuOpen by rememberSaveable { mutableStateOf(false) }
    var fileParserMenuOpen by rememberSaveable { mutableStateOf(false) }
    var openVideoParameter by rememberSaveable { mutableStateOf<String?>(null) }
    var openImageParameter by rememberSaveable { mutableStateOf<String?>(null) }
    var openAudioParameter by rememberSaveable { mutableStateOf<String?>(null) }
    ModalSideSheet(
        headline = stringResource(R.string.model_settings),
        onDismissRequest = onDismissRequest,
    ) {
        ModelSettingsContent(
            zeroDataRetentionEnabled = zeroDataRetentionEnabled,
            onZeroDataRetentionChange = onZeroDataRetentionChange,
            modelProviders = modelProviders,
            activeProvider = activeProvider,
            providerMenuOpen = providerMenuOpen,
            onProviderMenuOpenChange = { providerMenuOpen = it },
            onProviderChange = onProviderChange,
            streamingEnabled = streamingEnabled,
            onStreamingChange = onStreamingChange,
            reasoningEnabled = reasoningEnabled,
            reasoningMandatory = reasoningMandatory,
            onReasoningChange = onReasoningChange,
            reasoningEffort = reasoningEffort,
            reasoningEffortOptions = reasoningEffortOptions,
            effortMenuOpen = effortMenuOpen,
            onEffortMenuOpenChange = { effortMenuOpen = it },
            onReasoningEffortChange = onReasoningEffortChange,
            fileParserEngine = fileParserEngine,
            fileParserEngineOptions = fileParserEngineOptions,
            fileParserMenuOpen = fileParserMenuOpen,
            onFileParserMenuOpenChange = { fileParserMenuOpen = it },
            onFileParserEngineChange = onFileParserEngineChange,
            sampling = sampling,
            samplingParameters = samplingParameters,
            onSamplingChange = onSamplingChange,
            videoParameters = videoParameters,
            videoParameterValues = videoParameterValues,
            onVideoParameterChange = onVideoParameterChange,
            videoParametersEnabled = videoParametersEnabled,
            openVideoParameter = openVideoParameter,
            onOpenVideoParameterChange = { openVideoParameter = it },
            imageParameters = imageParameters,
            imageParameterValues = imageParameterValues,
            onImageParameterChange = onImageParameterChange,
            imageParametersEnabled = imageParametersEnabled,
            openImageParameter = openImageParameter,
            onOpenImageParameterChange = { openImageParameter = it },
            audioModel = audioModel,
            audioParameterValues = audioParameterValues,
            onAudioParameterChange = onAudioParameterChange,
            audioParametersEnabled = audioParametersEnabled,
            openAudioParameter = openAudioParameter,
            onOpenAudioParameterChange = { openAudioParameter = it },
        )
    }
}

/**
 * The rows of the model settings sheet. It holds no state, so previews and screenshot tests can show each state.
 * Tapping a row turns its switch on or off, the same as the switch itself. The provider row lists the
 * [modelProviders] of the selected model, with OpenRouter's choice first. It is greyed out while none are loaded.
 * When [reasoningMandatory] is true, the model reasons on every request: the reasoning row is greyed out, its switch
 * is on, and it cannot be changed. The reasoning effort row lists the efforts of the model under
 * [reasoningEffortOptions]. It is greyed out while reasoning is off, and when the model lists no efforts. The file
 * parser row lists the [fileParserEngineOptions]. The sampling rows follow, one for each of the [samplingParameters]
 * the model lists.
 */
@Composable
internal fun ColumnScope.ModelSettingsContent(
    zeroDataRetentionEnabled: Boolean,
    onZeroDataRetentionChange: (Boolean) -> Unit,
    modelProviders: List<ModelProvider>,
    activeProvider: ModelProvider?,
    providerMenuOpen: Boolean,
    onProviderMenuOpenChange: (Boolean) -> Unit,
    onProviderChange: (ModelProvider?) -> Unit,
    streamingEnabled: Boolean,
    onStreamingChange: (Boolean) -> Unit,
    reasoningEnabled: Boolean,
    reasoningMandatory: Boolean,
    onReasoningChange: (Boolean) -> Unit,
    reasoningEffort: String?,
    reasoningEffortOptions: List<String>,
    effortMenuOpen: Boolean,
    onEffortMenuOpenChange: (Boolean) -> Unit,
    onReasoningEffortChange: (String) -> Unit,
    fileParserEngine: FileParserEngine,
    fileParserEngineOptions: List<FileParserEngine>,
    fileParserMenuOpen: Boolean,
    onFileParserMenuOpenChange: (Boolean) -> Unit,
    onFileParserEngineChange: (FileParserEngine) -> Unit,
    sampling: ModelSamplingSettings,
    samplingParameters: List<String>,
    onSamplingChange: (ModelSamplingSettings) -> Unit,
    videoParameters: Map<String, ParameterDescriptor> = emptyMap(),
    videoParameterValues: Map<String, String> = emptyMap(),
    onVideoParameterChange: (String, String) -> Unit = { _, _ -> },
    videoParametersEnabled: Boolean = true,
    openVideoParameter: String? = null,
    onOpenVideoParameterChange: (String?) -> Unit = {},
    imageParameters: Map<String, ParameterDescriptor> = emptyMap(),
    imageParameterValues: Map<String, String> = emptyMap(),
    onImageParameterChange: (String, String) -> Unit = { _, _ -> },
    imageParametersEnabled: Boolean = true,
    openImageParameter: String? = null,
    onOpenImageParameterChange: (String?) -> Unit = {},
    audioModel: OpenRouterModel? = null,
    audioParameterValues: Map<String, String> = emptyMap(),
    onAudioParameterChange: (String, String) -> Unit = { _, _ -> },
    audioParametersEnabled: Boolean = true,
    openAudioParameter: String? = null,
    onOpenAudioParameterChange: (String?) -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
) {
    // The rows scroll as a group, because the sampling rows can make them taller than the sheet.
    Column(
        modifier = Modifier.weight(1f).verticalScroll(scrollState),
    ) {
        DropdownValueRow(
            headline = stringResource(R.string.model_settings_provider),
            icon = R.drawable.ic_cloud,
            // The first item lets OpenRouter choose the provider, so it is the null provider.
            options = listOf<ModelProvider?>(null) + modelProviders,
            selected = activeProvider,
            valueLabel = activeProvider?.name ?: stringResource(R.string.model_settings_provider_automatic),
            optionLabel = { it?.name ?: stringResource(R.string.model_settings_provider_automatic) },
            enabled = modelProviders.isNotEmpty(),
            menuOpen = providerMenuOpen,
            onMenuOpenChange = onProviderMenuOpenChange,
            onSelect = onProviderChange,
        )
        SwitchRow(
            headline = R.string.model_settings_zero_data_retention,
            icon = R.drawable.ic_shield_lock,
            checked = zeroDataRetentionEnabled,
            onCheckedChange = onZeroDataRetentionChange,
            onRowClick = { onZeroDataRetentionChange(!zeroDataRetentionEnabled) },
        )
        if (audioModel == null) {
            SwitchRow(
                headline = R.string.model_settings_streaming,
                icon = R.drawable.ic_stream,
                checked = streamingEnabled,
                onCheckedChange = onStreamingChange,
                onRowClick = { onStreamingChange(!streamingEnabled) },
            )
        }
        if (audioModel == null) {
            DropdownValueRow(
                headline = stringResource(R.string.model_settings_file_parser_engine),
                icon = R.drawable.ic_description,
                options = fileParserEngineOptions,
                selected = fileParserEngine,
                valueLabel = stringResource(fileParserEngine.labelRes()),
                optionLabel = { stringResource(it.labelRes()) },
                enabled = true,
                menuOpen = fileParserMenuOpen,
                onMenuOpenChange = onFileParserMenuOpenChange,
                onSelect = onFileParserEngineChange,
            )
        }
        if (audioModel == null) {
            SwitchRow(
                headline = R.string.model_settings_reasoning,
                icon = R.drawable.ic_psychology,
                checked = reasoningMandatory || reasoningEnabled,
                onCheckedChange = onReasoningChange,
                onRowClick = { onReasoningChange(!reasoningEnabled) },
                enabled = !reasoningMandatory,
            )
            DropdownValueRow(
                headline = stringResource(R.string.model_settings_reasoning_effort),
                icon = R.drawable.ic_tune,
                // The menu lists the efforts lowest first, so the highest effort is the last item.
                options = reasoningEffortOptions.asReversed(),
                selected = reasoningEffort,
                valueLabel = reasoningEffort?.let { effortLabel(it) },
                optionLabel = { effortLabel(it) },
                enabled = (reasoningMandatory || reasoningEnabled) && reasoningEffortOptions.isNotEmpty(),
                menuOpen = effortMenuOpen,
                onMenuOpenChange = onEffortMenuOpenChange,
                onSelect = onReasoningEffortChange,
            )
            ModelSamplingRows(
                supportedParameters = samplingParameters,
                sampling = sampling,
                onSamplingChange = onSamplingChange,
            )
        }
        GenerationParameterSection(
            parameters = videoParameters,
            values = videoParameterValues,
            enabled = videoParametersEnabled,
            onValueChange = onVideoParameterChange,
            openParameter = openVideoParameter,
            onOpenParameterChange = onOpenVideoParameterChange,
        )
        GenerationParameterSection(
            parameters = imageParameters,
            values = imageParameterValues,
            enabled = imageParametersEnabled,
            onValueChange = onImageParameterChange,
            openParameter = openImageParameter,
            onOpenParameterChange = onOpenImageParameterChange,
            trailingTextFields = true,
        )
        if (audioModel != null) {
            AudioParameterSection(
                model = audioModel,
                values = audioParameterValues,
                enabled = audioParametersEnabled,
                onValueChange = onAudioParameterChange,
                openParameter = openAudioParameter,
                onOpenParameterChange = onOpenAudioParameterChange,
            )
        }
    }
}

@Composable
internal fun GenerationParameterSection(
    parameters: Map<String, ParameterDescriptor>,
    values: Map<String, String>,
    enabled: Boolean,
    onValueChange: (String, String) -> Unit,
    openParameter: String? = null,
    onOpenParameterChange: (String?) -> Unit = {},
    trailingTextFields: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        parameters.forEach { (name, descriptor) ->
            if (trailingTextFields && !isImageParameterApplicable(name, parameters, values)) return@forEach
            key(name) {
                val label = if (trailingTextFields) imageParameterLabel(name) else videoParameterLabel(name)
                val options = videoParameterOptions(name, descriptor).filter { option ->
                    val raw = option.rawValue
                    !trailingTextFields || raw == null || isValidImageParameterValue(name, descriptor, raw)
                }
                if (options.isNotEmpty()) {
                    val selectedValue = values[name]?.takeIf { it.isNotEmpty() }
                    DropdownValueRow(
                        headline = label,
                        icon = R.drawable.ic_tune,
                        options = options,
                        selected = VideoParameterOption(selectedValue),
                        valueLabel = videoParameterValueLabel(VideoParameterOption(selectedValue)),
                        optionLabel = { videoParameterValueLabel(it) },
                        enabled = enabled,
                        menuOpen = openParameter == name,
                        onMenuOpenChange = { open -> onOpenParameterChange(if (open) name else null) },
                        onSelect = { option -> onValueChange(name, option.rawValue.orEmpty()) },
                    )
                } else if (trailingTextFields) {
                    ImageParameterInput(
                        name = name,
                        label = label,
                        descriptor = descriptor,
                        value = values[name].orEmpty(),
                        enabled = enabled,
                        onValueChange = { value -> onValueChange(name, value) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ServerToolsRowStartPadding, vertical = 8.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ServerToolsRowStartPadding, vertical = 8.dp),
                    ) {
                        VideoParameterInput(
                            name = name,
                            descriptor = descriptor,
                            value = values[name].orEmpty(),
                            enabled = enabled,
                            onValueChange = { value -> onValueChange(name, value) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageParameterInput(
    name: String,
    label: String,
    descriptor: ParameterDescriptor,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = descriptor.type.lowercase()
    val wholeNumber = type == "integer" || type == "range"
    val state = rememberTextFieldState(initialText = value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    fun parsedInteger(text: String): Long? {
        val parsed = text.toLongOrNull() ?: return null
        val number = parsed.toDouble()
        return parsed.takeIf {
            descriptor.min?.let { min -> number < min } != true &&
                descriptor.max?.let { max -> number > max } != true
        }
    }

    LaunchedEffect(value, descriptor) {
        val current = state.text.toString()
        val currentInteger = if (wholeNumber) parsedInteger(current) else null
        val valueInteger = if (wholeNumber) parsedInteger(value) else null
        val sameInteger = currentInteger != null && currentInteger == valueInteger
        if (current != value && !sameInteger) {
            state.edit { replace(0, length, value) }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .drop(1)
            .collect { text -> currentOnValueChange(text) }
    }

    val text = state.text.toString()
    val integer = text.toLongOrNull()
    val belowMin = integer != null && descriptor.min?.let { integer.toDouble() < it } == true
    val aboveMax = integer != null && descriptor.max?.let { integer.toDouble() > it } == true
    val errorText = if (!wholeNumber || text.isEmpty() || parsedInteger(text) != null) {
        null
    } else {
        when {
            integer == null -> stringResource(R.string.image_parameter_error_integer)
            descriptor.min != null && descriptor.max != null -> stringResource(
                R.string.image_parameter_error_range,
                formatVideoNumber(descriptor.min),
                formatVideoNumber(descriptor.max),
            )
            belowMin -> stringResource(
                R.string.image_parameter_error_min,
                formatVideoNumber(descriptor.min),
            )
            aboveMax -> stringResource(
                R.string.image_parameter_error_max,
                formatVideoNumber(descriptor.max),
            )
            else -> stringResource(R.string.image_parameter_error_integer)
        }
    }
    val sliderRange = descriptor.integerSliderRange(
        showSlider = name == "output_compression" && wholeNumber,
    )

    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                modifier = Modifier.weight(1f).padding(end = ServerToolsRowTrailingGap),
                style = MaterialTheme.typography.bodyLarge,
            )
            OutlinedTextField(
                state = state,
                enabled = enabled,
                modifier = Modifier
                    .width(ImageParameterFieldWidth)
                    .testTag(imageParameterFieldTestTag(name))
                    .semantics { contentDescription = label },
                textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
                lineLimits = TextFieldLineLimits.SingleLine,
                inputTransformation = when {
                    !wholeNumber -> InputTransformation { }
                    descriptor.min?.let { it < 0.0 } == true -> SignedWholeInput
                    else -> WholeInput
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = when {
                        wholeNumber -> KeyboardType.Number
                        type == "number" || type == "float" || type == "double" -> KeyboardType.Decimal
                        else -> KeyboardType.Text
                    },
                ),
                isError = errorText != null,
                supportingText = if (errorText == null) null else { { Text(errorText) } },
                shape = OutlinedTextFieldDefaults.roundedShape,
            )
        }
        if (sliderRange != null) {
            key(descriptor.min, descriptor.max) {
                val layoutDirection = LocalLayoutDirection.current
                val initialValue = value.toLongOrNull()
                    ?.coerceIn(sliderRange.minimum, sliderRange.maximum)
                    ?: sliderRange.minimum
                var exactValue by remember { mutableLongStateOf(initialValue) }
                val sliderState = rememberSliderState(
                    value = exactValue.toFloat().coerceIn(sliderRange.trackRange),
                    trackRange = sliderRange.trackRange,
                )
                SideEffect {
                    val parentValue = value.toLongOrNull()
                        ?.coerceIn(sliderRange.minimum, sliderRange.maximum)
                        ?: sliderRange.minimum
                    exactValue = parentValue
                    sliderState.value = parentValue.toFloat().coerceIn(sliderRange.trackRange)
                }
                Slider(
                    state = sliderState,
                    onValueChange = { newValue ->
                        val newExactValue = newValue.roundToLong()
                            .coerceIn(sliderRange.minimum, sliderRange.maximum)
                        exactValue = newExactValue
                        sliderState.value = newExactValue.toFloat().coerceIn(sliderRange.trackRange)
                        currentOnValueChange(newExactValue.toString())
                    },
                    enabled = enabled,
                    modifier = Modifier
                        .padding(vertical = SliderPadding)
                        .testTag(imageParameterSliderTestTag(name))
                        .semantics {
                            contentDescription = label
                            stateDescription = exactValue.toString()
                        }
                        .onPreviewKeyEvent { event ->
                            val isPage = event.key == Key.PageUp ||
                                event.key == Key.NumPadPageUp ||
                                event.key == Key.PageDown ||
                                event.key == Key.NumPadPageDown
                            val direction = when (event.key) {
                                Key.DirectionRight, Key.NumPadDirectionRight,
                                Key.PageUp, Key.NumPadPageUp -> 1
                                Key.DirectionLeft, Key.NumPadDirectionLeft,
                                Key.PageDown, Key.NumPadPageDown -> -1
                                else -> 0
                            }
                            if (!enabled || event.type != KeyEventType.KeyDown || direction == 0) {
                                false
                            } else {
                                val minimum = sliderRange.minimum
                                val maximum = sliderRange.maximum
                                val delta = if (isPage) {
                                    ((maximum.toDouble() - minimum.toDouble()) / 10.0)
                                        .roundToLong()
                                        .coerceAtLeast(1L)
                                } else {
                                    1L
                                }
                                val sign = if (!isPage && layoutDirection == LayoutDirection.Rtl) {
                                    -direction
                                } else {
                                    direction
                                }
                                val current = exactValue.coerceIn(minimum, maximum)
                                val newValue = if (sign > 0) {
                                    if (current >= maximum - delta) maximum else current + delta
                                } else {
                                    if (current <= minimum + delta) minimum else current - delta
                                }
                                exactValue = newValue
                                sliderState.value = newValue.toFloat().coerceIn(sliderRange.trackRange)
                                currentOnValueChange(newValue.toString())
                                true
                            }
                        },
                )
            }
        }
    }
}

private const val MaxExactFloatInteger = 16_777_216L

private data class IntegerSliderRange(
    val minimum: Long,
    val maximum: Long,
    val trackRange: ClosedFloatingPointRange<Float>,
)

private fun ParameterDescriptor.integerSliderRange(showSlider: Boolean): IntegerSliderRange? {
    val minimum = min
    val maximum = max
    if (
        !showSlider ||
        minimum == null ||
        maximum == null ||
        !minimum.isFinite() ||
        !maximum.isFinite() ||
        minimum >= maximum ||
        minimum % 1.0 != 0.0 ||
        maximum % 1.0 != 0.0 ||
        minimum < Long.MIN_VALUE.toDouble() ||
        maximum > Long.MAX_VALUE.toDouble()
    ) {
        return null
    }
    val exactMinimum = minimum.toLong()
    val exactMaximum = maximum.toLong()
    if (exactMinimum < -MaxExactFloatInteger || exactMaximum > MaxExactFloatInteger) return null
    val trackRange = exactMinimum.toFloat()..exactMaximum.toFloat()
    if (
        !trackRange.start.isFinite() ||
        !trackRange.endInclusive.isFinite() ||
        trackRange.start >= trackRange.endInclusive ||
        trackRange.start.toLong() != exactMinimum ||
        trackRange.endInclusive.toLong() != exactMaximum
    ) {
        return null
    }
    return IntegerSliderRange(exactMinimum, exactMaximum, trackRange)
}

internal fun imageParameterFieldTestTag(name: String): String = "image_parameter_field_$name"

internal fun imageParameterSliderTestTag(name: String): String = "image_parameter_slider_$name"

private val ImageParameterFieldWidth = 120.dp

// The most of a dropdown row's text width that its value can take. The headline keeps the rest.
private const val ValueMaxWidthFraction = 0.6f

// The most height a dropdown menu can take before its items scroll. Set to show six and a half items, so the
// half-visible item at the bottom hints that the list scrolls.
private val MaxMenuHeight = 316.dp

/**
 * A row with the value in use, such as the reasoning effort. [valueLabel] is the value shown on the row, or null for
 * none. The value is as wide as its text, but takes at most 60% of the row's text width, which is the row less its icon
 * and arrow. The headline takes the rest, so it is always at least 40%, and a long value wraps instead of squeezing it.
 * Tapping the row opens a Material 3 Expressive menu of [options], in the order given, with a check on [selected].
 * Picking an option closes the menu and passes it to [onSelect]. When [enabled] is false, the row is greyed out and
 * does not open.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> DropdownValueRow(
    headline: String,
    @DrawableRes icon: Int,
    options: List<T>,
    selected: T?,
    valueLabel: String?,
    optionLabel: @Composable (T) -> String,
    enabled: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onSelect: (T) -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ServerToolsRowMinHeight)
                .alpha(if (enabled) 1f else DisabledRowAlpha)
                .clip(MaterialTheme.shapes.large)
                .clickable(enabled = enabled) { onMenuOpenChange(true) }
                .padding(start = ServerToolsRowStartPadding, end = ServerToolsArrowEndInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(ServerToolsRowIconGap))
            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val valueMaxWidth = maxWidth * ValueMaxWidthFraction
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (valueLabel != null) {
                        Text(
                            text = valueLabel,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(max = valueMaxWidth),
                        )
                    }
                }
            }
            if (valueLabel != null) {
                Spacer(Modifier.width(ServerToolsRowTrailingGap))
            }
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // The menu's end edge sits on the row's end edge, so the menu opens from the right side of the row.
        DropdownMenuPopup(
            expanded = menuOpen && enabled,
            onDismissRequest = { onMenuOpenChange(false) },
            popupPositionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(ValueMenuAnchor),
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = MaxMenuHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(0, 1),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 4.dp),
                ) {
                    options.forEachIndexed { index, option ->
                        CheckableDropdownMenuItem(
                            text = { Text(optionLabel(option)) },
                            checked = option == selected,
                            onCheckedChange = {
                                onMenuOpenChange(false)
                                onSelect(option)
                            },
                            shapes = MenuDefaults.itemShape(index, options.size),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Places a value menu under the row with its end edge on the row's end edge. The menu moves to the row's start edge
 * only when it does not fit on the right, and opens above the row when it does not fit below.
 */
private val ValueMenuAnchor = MenuAnchorPosition.Custom(
    xCandidates = {
        intListOf(anchorBounds.right - menuSize.width, anchorBounds.left)
    },
    yCandidates = {
        intListOf(anchorBounds.bottom, anchorBounds.top - menuSize.height)
    },
)

/** The name shown for an effort value from OpenRouter. A value without a name is shown as it is sent. */
@Composable
private fun effortLabel(effort: String): String = effort.reasoningEffortLabelRes()?.let { stringResource(it) } ?: effort

@StringRes
private fun String.reasoningEffortLabelRes(): Int? = when (this) {
    "max" -> R.string.reasoning_effort_max
    "xhigh" -> R.string.reasoning_effort_xhigh
    "high" -> R.string.reasoning_effort_high
    "medium" -> R.string.reasoning_effort_medium
    "low" -> R.string.reasoning_effort_low
    "minimal" -> R.string.reasoning_effort_minimal
    else -> null
}

@StringRes
private fun FileParserEngine.labelRes(): Int = when (this) {
    FileParserEngine.Automatic -> R.string.file_parser_engine_automatic
    FileParserEngine.MistralOcr -> R.string.file_parser_engine_mistral_ocr
    FileParserEngine.CloudflareAi -> R.string.file_parser_engine_cloudflare_ai
    FileParserEngine.Native -> R.string.file_parser_engine_native
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun ModelSettingsSheetPreview() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.model_settings), onCloseClick = {}) {
                ModelSettingsContent(
                    zeroDataRetentionEnabled = false,
                    onZeroDataRetentionChange = {},
                    modelProviders = listOf(
                        ModelProvider("Google", "google-vertex/global"),
                        ModelProvider("Anthropic", "anthropic"),
                    ),
                    activeProvider = null,
                    providerMenuOpen = false,
                    onProviderMenuOpenChange = {},
                    onProviderChange = {},
                    streamingEnabled = true,
                    onStreamingChange = {},
                    reasoningEnabled = true,
                    reasoningMandatory = false,
                    onReasoningChange = {},
                    reasoningEffort = "medium",
                    reasoningEffortOptions = listOf("high", "medium", "low"),
                    effortMenuOpen = false,
                    onEffortMenuOpenChange = {},
                    onReasoningEffortChange = {},
                    fileParserEngine = FileParserEngine.Automatic,
                    fileParserEngineOptions = FileParserEngine.entries,
                    fileParserMenuOpen = false,
                    onFileParserMenuOpenChange = {},
                    onFileParserEngineChange = {},
                    sampling = ModelSamplingSettings(),
                    samplingParameters = emptyList(),
                    onSamplingChange = {},
                )
            }
        }
    }
}
