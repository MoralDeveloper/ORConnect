package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.example.aichat.R
import com.example.aichat.ui.components.ModalSideSheet
import com.example.aichat.ui.components.ModalSideSheetContent
import com.example.aichat.ui.theme.AIChatTheme

/**
 * The model settings side sheet, opened from the "Model Settings" item in the input bar's plus menu. It slides in
 * from the end edge of the window, like the server tools sheet.
 */
@Composable
fun ModelSettingsSheet(
    zeroDataRetentionEnabled: Boolean,
    onZeroDataRetentionChange: (Boolean) -> Unit,
    streamingEnabled: Boolean,
    onStreamingChange: (Boolean) -> Unit,
    reasoningEnabled: Boolean,
    reasoningMandatory: Boolean,
    onReasoningChange: (Boolean) -> Unit,
    onDismissRequest: () -> Unit,
) {
    ModalSideSheet(
        headline = stringResource(R.string.model_settings),
        onDismissRequest = onDismissRequest,
    ) {
        ModelSettingsContent(
            zeroDataRetentionEnabled = zeroDataRetentionEnabled,
            onZeroDataRetentionChange = onZeroDataRetentionChange,
            streamingEnabled = streamingEnabled,
            onStreamingChange = onStreamingChange,
            reasoningEnabled = reasoningEnabled,
            reasoningMandatory = reasoningMandatory,
            onReasoningChange = onReasoningChange,
        )
    }
}

/**
 * The rows of the model settings sheet. It holds no state, so previews and screenshot tests can show each state.
 * Tapping a row turns its switch on or off, the same as the switch itself. When [reasoningMandatory] is true, the
 * model reasons on every request: the reasoning row is greyed out, its switch is on, and it cannot be changed.
 */
@Composable
internal fun ModelSettingsContent(
    zeroDataRetentionEnabled: Boolean,
    onZeroDataRetentionChange: (Boolean) -> Unit,
    streamingEnabled: Boolean,
    onStreamingChange: (Boolean) -> Unit,
    reasoningEnabled: Boolean,
    reasoningMandatory: Boolean,
    onReasoningChange: (Boolean) -> Unit,
) {
    SwitchRow(
        headline = R.string.model_settings_zero_data_retention,
        icon = R.drawable.ic_shield_lock,
        checked = zeroDataRetentionEnabled,
        onCheckedChange = onZeroDataRetentionChange,
        onRowClick = { onZeroDataRetentionChange(!zeroDataRetentionEnabled) },
    )
    SwitchRow(
        headline = R.string.model_settings_streaming,
        icon = R.drawable.ic_stream,
        checked = streamingEnabled,
        onCheckedChange = onStreamingChange,
        onRowClick = { onStreamingChange(!streamingEnabled) },
    )
    SwitchRow(
        headline = R.string.model_settings_reasoning,
        icon = R.drawable.ic_psychology,
        checked = reasoningMandatory || reasoningEnabled,
        onCheckedChange = onReasoningChange,
        onRowClick = { onReasoningChange(!reasoningEnabled) },
        enabled = !reasoningMandatory,
    )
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
                    streamingEnabled = true,
                    onStreamingChange = {},
                    reasoningEnabled = false,
                    reasoningMandatory = false,
                    onReasoningChange = {},
                )
            }
        }
    }
}
