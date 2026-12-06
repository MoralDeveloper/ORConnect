package com.example.aichat.ui.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.components.ModalSideSheet
import com.example.aichat.ui.components.ModalSideSheetContent
import com.example.aichat.ui.theme.AIChatTheme

// Smallest height of a switch row. It is also the minimum touch target.
private val ServerToolsRowMinHeight = 56.dp

// Space between a row's start edge and its icon. The row's ripple covers this space too.
private val ServerToolsRowStartPadding = 16.dp

// Space between a row's icon and its label, and between its label and its switch.
private val ServerToolsRowIconGap = 16.dp
private val ServerToolsRowTrailingGap = 8.dp

// Space between a row's end and the visible tip of its arrow: the arrow button's 12dp padding plus the empty margin of
// its 24dp icon. A row without an arrow keeps the same space after its switch, so the switch ends where the arrow does.
private val ServerToolsArrowEndInset = 21.dp

/**
 * The server tools side sheet, opened from the "Server Tools" item in the input bar's plus menu. It slides in
 * from the end edge of the window, like the add models sheet.
 */
@Composable
fun ServerToolsSheet(
    webSearchEnabled: Boolean,
    onWebSearchChange: (Boolean) -> Unit,
    onWebSearchSettingsClick: () -> Unit,
    shellEnabled: Boolean,
    onShellChange: (Boolean) -> Unit,
    datetimeEnabled: Boolean,
    onDateTimeChange: (Boolean) -> Unit,
    onDismissRequest: () -> Unit,
) {
    ModalSideSheet(
        headline = stringResource(R.string.chat_settings),
        onDismissRequest = onDismissRequest,
    ) {
        ServerToolsContent(
            webSearchEnabled = webSearchEnabled,
            onWebSearchChange = onWebSearchChange,
            onWebSearchSettingsClick = onWebSearchSettingsClick,
            shellEnabled = shellEnabled,
            onShellChange = onShellChange,
            datetimeEnabled = datetimeEnabled,
            onDateTimeChange = onDateTimeChange,
        )
    }
}

/**
 * The rows of the server tools sheet. It holds no state, so previews and screenshot tests can show each state.
 * Tapping the Web Search row opens its settings. The switch changes the value, and the arrow also opens the settings.
 * Tapping the Shell or Date and time row turns its switch on or off. Those rows have no arrow, so their switches sit
 * further right, at the end where the Web Search arrow is.
 */
@Composable
internal fun ServerToolsContent(
    webSearchEnabled: Boolean,
    onWebSearchChange: (Boolean) -> Unit,
    onWebSearchSettingsClick: () -> Unit,
    shellEnabled: Boolean,
    onShellChange: (Boolean) -> Unit,
    datetimeEnabled: Boolean,
    onDateTimeChange: (Boolean) -> Unit,
) {
    SwitchRow(
        headline = R.string.web_search,
        icon = R.drawable.ic_language,
        checked = webSearchEnabled,
        onCheckedChange = onWebSearchChange,
        onRowClick = onWebSearchSettingsClick,
        onSettingsClick = onWebSearchSettingsClick,
    )
    SwitchRow(
        headline = R.string.shell,
        icon = R.drawable.ic_terminal,
        checked = shellEnabled,
        onCheckedChange = onShellChange,
        onRowClick = { onShellChange(!shellEnabled) },
    )
    SwitchRow(
        headline = R.string.date_time,
        icon = R.drawable.ic_clock,
        checked = datetimeEnabled,
        onCheckedChange = onDateTimeChange,
        onRowClick = { onDateTimeChange(!datetimeEnabled) },
    )
}


/**
 * A row with an icon and a label on the left, and a switch on the right. Tapping the row outside the switch runs
 * [onRowClick]. When [onSettingsClick] is set, the row also has an arrow that runs it. Only the switch and the row tap
 * change the value through [onCheckedChange]. Without an arrow, the space for it is kept empty.
 */
@Composable
private fun SwitchRow(
    @StringRes headline: Int,
    @DrawableRes icon: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onRowClick: () -> Unit,
    onSettingsClick: (() -> Unit)? = null,
) {
    val label = stringResource(headline)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ServerToolsRowMinHeight)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onRowClick)
            .padding(start = ServerToolsRowStartPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(ServerToolsRowIconGap))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(ServerToolsRowTrailingGap))
        // The label is the switch's name for screen readers, because the row's label is not part of the switch.
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = label },
        )
        if (onSettingsClick != null) {
            IconButton(onClick = onSettingsClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(R.string.web_search_settings),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Spacer(Modifier.width(ServerToolsArrowEndInset))
        }
    }
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun ServerToolsSheetPreview() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.chat_settings), onCloseClick = {}) {
                ServerToolsContent(
                    webSearchEnabled = false,
                    onWebSearchChange = {},
                    onWebSearchSettingsClick = {},
                    shellEnabled = false,
                    onShellChange = {},
                    datetimeEnabled = false,
                    onDateTimeChange = {},
                )
            }
        }
    }
}

