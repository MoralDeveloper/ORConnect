package com.example.aichat.ui.video

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.example.aichat.R
import com.example.aichat.data.models.ParameterDescriptor

@Composable
internal fun VideoParameterInput(
    name: String,
    descriptor: ParameterDescriptor,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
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

private val NumericParameterTypes = setOf("integer", "number", "range", "float", "double")
