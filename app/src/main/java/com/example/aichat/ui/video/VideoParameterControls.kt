package com.example.aichat.ui.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.models.ParameterDescriptor

@Composable
internal fun VideoParameterControl(
    name: String,
    descriptor: ParameterDescriptor,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    val options = videoParameterOptions(name, descriptor)
    if (options.isNotEmpty()) {
        VideoParameterMenu(
            name = name,
            options = options,
            value = value,
            defaultLabel = videoParameterDefaultLabel(name, descriptor),
            enabled = enabled,
            onValueChange = onValueChange,
        )
    } else {
        val numeric = descriptor.type.lowercase() in NumericParameterTypes
        val integer = descriptor.type.equals("integer", ignoreCase = true)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(videoParameterLabel(name)) },
            supportingText = {
                videoParameterDefaultLabel(name, descriptor)?.let { default ->
                    Text(stringResource(R.string.video_parameter_default, default))
                }
            },
            singleLine = true,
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
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VideoParameterMenu(
    name: String,
    options: List<VideoParameterOption>,
    value: String,
    defaultLabel: String?,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    var expanded by rememberSaveable(name) { mutableStateOf(false) }
    val selectedValue = value.takeIf { it.isNotEmpty() }
    val selectedLabel = videoParameterValueLabel(VideoParameterOption(selectedValue))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(
                        R.string.video_parameter_value,
                        videoParameterLabel(name),
                        selectedLabel,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(painterResource(R.drawable.ic_expand_more), contentDescription = null)
            }
            DropdownMenuPopup(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                    options.forEachIndexed { index, option ->
                        CheckableDropdownMenuItem(
                            text = { Text(videoParameterValueLabel(option)) },
                            checked = option.rawValue == selectedValue,
                            onCheckedChange = {
                                expanded = false
                                onValueChange(option.rawValue.orEmpty())
                            },
                            shapes = MenuDefaults.itemShape(index, options.size),
                        )
                    }
                }
            }
        }
        if (defaultLabel != null) {
            Text(
                text = stringResource(R.string.video_parameter_default, defaultLabel),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val NumericParameterTypes = setOf("integer", "number", "range", "float", "double")
