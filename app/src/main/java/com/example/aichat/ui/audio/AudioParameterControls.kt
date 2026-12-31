package com.example.aichat.ui.audio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.ui.main.DropdownValueRow
import com.example.aichat.ui.main.ServerToolsRowStartPadding
import com.example.aichat.ui.video.VideoParameterOption
import com.example.aichat.ui.video.videoParameterDefaultLabel
import com.example.aichat.ui.video.videoParameterOptions
import com.example.aichat.ui.video.videoParameterValueLabel

@Composable
internal fun AudioParameterSection(
    model: OpenRouterModel,
    values: Map<String, String>,
    enabled: Boolean,
    onValueChange: (String, String) -> Unit,
    openParameter: String? = null,
    onOpenParameterChange: (String?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        model.audioParameters.forEach { (name, descriptor) ->
            if (!isAudioParameterApplicable(name, model, values)) return@forEach
            key(name) {
                val label = audioParameterLabel(name)
                val options = videoParameterOptions(name, descriptor)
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
                } else {
                    AudioParameterInput(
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
                }
            }
        }
    }
}

@Composable
private fun AudioParameterInput(
    name: String,
    label: String,
    descriptor: ParameterDescriptor,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val validationError = if (value.isBlank()) {
        null
    } else {
        try {
            parseAudioParameter(name, descriptor, value)
            null
        } catch (failure: AudioRequestValidationException) {
            failure.error
        }
    }
    val type = descriptor.type.lowercase()
    val numeric = type in NumericAudioParameterTypes
    val integer = type == "integer"
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        modifier = modifier.testTag(audioParameterFieldTestTag(name)),
        label = { Text(label) },
        supportingText = {
            when {
                validationError != null -> Text(audioGenerationErrorText(validationError))
                type == "array" -> Text(stringResource(R.string.audio_parameter_array_hint))
                else -> videoParameterDefaultLabel(name, descriptor)?.let { default ->
                    Text(stringResource(R.string.video_parameter_default, default))
                }
            }
        },
        singleLine = true,
        isError = validationError != null,
        textStyle = MaterialTheme.typography.bodyLarge,
        keyboardOptions = KeyboardOptions(
            keyboardType = when {
                integer -> KeyboardType.Number
                numeric -> KeyboardType.Decimal
                else -> KeyboardType.Text
            },
        ),
        shape = OutlinedTextFieldDefaults.roundedShape,
    )
}

internal fun audioParameterFieldTestTag(name: String): String = "audio_parameter_field_$name"

private val NumericAudioParameterTypes = setOf("integer", "number", "range", "float", "double")
