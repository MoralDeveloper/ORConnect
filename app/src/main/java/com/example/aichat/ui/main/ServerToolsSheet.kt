package com.example.aichat.ui.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
internal val ServerToolsRowMinHeight = 56.dp

// Space between a row's start edge and its icon. The row's ripple covers this space too.
internal val ServerToolsRowStartPadding = 16.dp

// Space between a row's icon and its label, and between its label and its switch.
internal val ServerToolsRowIconGap = 16.dp
internal val ServerToolsRowTrailingGap = 8.dp

// Space between a row's end and the visible tip of its arrow: the arrow button's 12dp padding plus the empty margin of
// its 24dp icon. A row without an arrow keeps the same space after its switch, so the switch ends where the arrow does.
internal val ServerToolsArrowEndInset = 21.dp

/**
 * The server tools side sheet, opened from the "Server Tools" item in the input bar's plus menu. It slides in
 * from the end edge of the window, like the add model sheet.
 */
@Composable
fun ServerToolsSheet(
    webSearchEnabled: Boolean,
    onWebSearchChange: (Boolean) -> Unit,
    onWebSearchSettingsClick: () -> Unit,
    webFetchEnabled: Boolean,
    onWebFetchChange: (Boolean) -> Unit,
    onWebFetchSettingsClick: () -> Unit,
    datetimeEnabled: Boolean,
    onDateTimeChange: (Boolean) -> Unit,
    onDateTimeSettingsClick: () -> Unit,
    shellEnabled: Boolean,
    onShellChange: (Boolean) -> Unit,
    chatMemory: Int?,
    onChatMemoryChange: (Int?) -> Unit,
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
            webFetchEnabled = webFetchEnabled,
            onWebFetchChange = onWebFetchChange,
            onWebFetchSettingsClick = onWebFetchSettingsClick,
            datetimeEnabled = datetimeEnabled,
            onDateTimeChange = onDateTimeChange,
            onDateTimeSettingsClick = onDateTimeSettingsClick,
            shellEnabled = shellEnabled,
            onShellChange = onShellChange,
            chatMemory = chatMemory,
            onChatMemoryChange = onChatMemoryChange,
        )
    }
}

/**
 * The rows of the server tools sheet. Previews and screenshot tests can show each state.
 * The Web Search, Web Fetch, and Date and time rows open their settings when tapped, and their arrows open them too.
 * Their switches change the value. The Shell row turns its switch on or off when tapped. The Shell row has no arrow, so
 * its switch sits further right, at the end where the arrows are.
 */
@Composable
internal fun ColumnScope.ServerToolsContent(
    webSearchEnabled: Boolean,
    onWebSearchChange: (Boolean) -> Unit,
    onWebSearchSettingsClick: () -> Unit,
    webFetchEnabled: Boolean,
    onWebFetchChange: (Boolean) -> Unit,
    onWebFetchSettingsClick: () -> Unit,
    datetimeEnabled: Boolean,
    onDateTimeChange: (Boolean) -> Unit,
    onDateTimeSettingsClick: () -> Unit,
    shellEnabled: Boolean,
    onShellChange: (Boolean) -> Unit,
    chatMemory: Int?,
    onChatMemoryChange: (Int?) -> Unit,
) {
    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        SwitchRow(
            headline = R.string.web_search,
            icon = R.drawable.ic_language,
            checked = webSearchEnabled,
            onCheckedChange = onWebSearchChange,
            onRowClick = onWebSearchSettingsClick,
            settings = SwitchRowSettings(R.string.web_search_settings, onWebSearchSettingsClick),
        )
        SwitchRow(
            headline = R.string.web_fetch,
            icon = R.drawable.ic_link,
            checked = webFetchEnabled,
            onCheckedChange = onWebFetchChange,
            onRowClick = onWebFetchSettingsClick,
            settings = SwitchRowSettings(R.string.web_fetch_settings, onWebFetchSettingsClick),
        )
        SwitchRow(
            headline = R.string.date_time,
            icon = R.drawable.ic_clock,
            checked = datetimeEnabled,
            onCheckedChange = onDateTimeChange,
            onRowClick = onDateTimeSettingsClick,
            settings = SwitchRowSettings(R.string.date_time_settings, onDateTimeSettingsClick),
        )
        SwitchRow(
            headline = R.string.shell,
            icon = R.drawable.ic_terminal,
            checked = shellEnabled,
            onCheckedChange = onShellChange,
            onRowClick = { onShellChange(!shellEnabled) },
        )
        ChatMemoryRow(value = chatMemory, onValueChange = onChatMemoryChange)
    }
}

/** The arrow at the end of a row. Tapping it runs [onClick], and [description] is its label for screen readers. */
internal class SwitchRowSettings(@StringRes val description: Int, val onClick: () -> Unit)

/**
 * A row with an icon and a label on the left, and a switch on the right. Tapping the row outside the switch runs
 * [onRowClick]. When [settings] is set, the row also has an arrow that runs its click. Only the switch and the row tap
 * change the value through [onCheckedChange]. Without an arrow, the space for it is kept empty. When [enabled] is
 * false, the row is greyed out, and neither the row nor the switch can be tapped.
 */
@Composable
internal fun SwitchRow(
    @StringRes headline: Int,
    @DrawableRes icon: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onRowClick: () -> Unit,
    settings: SwitchRowSettings? = null,
    enabled: Boolean = true,
) {
    val label = stringResource(headline)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ServerToolsRowMinHeight)
            .alpha(if (enabled) 1f else DisabledRowAlpha)
            .clip(MaterialTheme.shapes.large)
            .clickable(enabled = enabled, onClick = onRowClick)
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
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label },
        )
        if (settings != null) {
            IconButton(onClick = settings.onClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(settings.description),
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
                    webFetchEnabled = false,
                    onWebFetchChange = {},
                    onWebFetchSettingsClick = {},
                    datetimeEnabled = false,
                    onDateTimeChange = {},
                    onDateTimeSettingsClick = {},
                    shellEnabled = false,
                    onShellChange = {},
                    chatMemory = null,
                    onChatMemoryChange = {},
                )
            }
        }
    }
}
