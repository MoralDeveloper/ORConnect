package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.collection.intListOf
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.example.aichat.R
import com.example.aichat.data.settings.ModelSamplingSettings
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
    reasoningEffort: String?,
    reasoningEffortOptions: List<String>,
    onReasoningEffortChange: (String) -> Unit,
    sampling: ModelSamplingSettings,
    samplingParameters: List<String>,
    onSamplingChange: (ModelSamplingSettings) -> Unit,
    onDismissRequest: () -> Unit,
) {
    // Whether the reasoning effort menu is open. It is kept across rotation, as the menu belongs to this sheet.
    var effortMenuOpen by rememberSaveable { mutableStateOf(false) }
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
            reasoningEffort = reasoningEffort,
            reasoningEffortOptions = reasoningEffortOptions,
            effortMenuOpen = effortMenuOpen,
            onEffortMenuOpenChange = { effortMenuOpen = it },
            onReasoningEffortChange = onReasoningEffortChange,
            sampling = sampling,
            samplingParameters = samplingParameters,
            onSamplingChange = onSamplingChange,
        )
    }
}

/**
 * The rows of the model settings sheet. It holds no state, so previews and screenshot tests can show each state.
 * Tapping a row turns its switch on or off, the same as the switch itself. When [reasoningMandatory] is true, the
 * model reasons on every request: the reasoning row is greyed out, its switch is on, and it cannot be changed.
 * The reasoning effort row lists the efforts of the model under [reasoningEffortOptions]. It is greyed out while
 * reasoning is off, and when the model lists no efforts. The sampling rows follow, one for each of the
 * [samplingParameters] the model lists.
 */
@Composable
internal fun ColumnScope.ModelSettingsContent(
    zeroDataRetentionEnabled: Boolean,
    onZeroDataRetentionChange: (Boolean) -> Unit,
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
    sampling: ModelSamplingSettings,
    samplingParameters: List<String>,
    onSamplingChange: (ModelSamplingSettings) -> Unit,
) {
    // The rows scroll as a group, because the sampling rows can make them taller than the sheet.
    Column(
        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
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
        ReasoningEffortRow(
            efforts = reasoningEffortOptions,
            selectedEffort = reasoningEffort,
            enabled = (reasoningMandatory || reasoningEnabled) && reasoningEffortOptions.isNotEmpty(),
            menuOpen = effortMenuOpen,
            onMenuOpenChange = onEffortMenuOpenChange,
            onEffortSelect = onReasoningEffortChange,
        )
        ModelSamplingRows(
            supportedParameters = samplingParameters,
            sampling = sampling,
            onSamplingChange = onSamplingChange,
        )
    }
}


/**
 * A row with the reasoning effort in use. Tapping it opens a Material 3 Expressive menu of [efforts], lowest first,
 * with a check on [selectedEffort]. Picking an effort closes the menu and passes it to [onEffortSelect]. When
 * [enabled] is false, the row is greyed out and does not open.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReasoningEffortRow(
    efforts: List<String>,
    selectedEffort: String?,
    enabled: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onEffortSelect: (String) -> Unit,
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
                painter = painterResource(R.drawable.ic_tune),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(ServerToolsRowIconGap))
            Text(
                text = stringResource(R.string.model_settings_reasoning_effort),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (selectedEffort != null) {
                Text(
                    text = effortLabel(selectedEffort),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
            popupPositionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(ReasoningEffortMenuAnchor),
        ) {
            DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                // The menu lists the efforts lowest first, so the highest effort is the last item.
                val menuEfforts = efforts.asReversed()
                menuEfforts.forEachIndexed { index, effort ->
                    CheckableDropdownMenuItem(
                        text = { Text(effortLabel(effort)) },
                        checked = effort == selectedEffort,
                        onCheckedChange = {
                            onMenuOpenChange(false)
                            onEffortSelect(effort)
                        },
                        shapes = MenuDefaults.itemShape(index, menuEfforts.size),
                    )
                }
            }
        }
    }
}

/**
 * Places the effort menu under the row with its end edge on the row's end edge. The menu moves to the row's start edge
 * only when it does not fit on the right, and opens above the row when it does not fit below.
 */
private val ReasoningEffortMenuAnchor = MenuAnchorPosition.Custom(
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
                    reasoningEnabled = true,
                    reasoningMandatory = false,
                    onReasoningChange = {},
                    reasoningEffort = "medium",
                    reasoningEffortOptions = listOf("high", "medium", "low"),
                    effortMenuOpen = false,
                    onEffortMenuOpenChange = {},
                    onReasoningEffortChange = {},
                    sampling = ModelSamplingSettings(),
                    samplingParameters = emptyList(),
                    onSamplingChange = {},
                )
            }
        }
    }
}
