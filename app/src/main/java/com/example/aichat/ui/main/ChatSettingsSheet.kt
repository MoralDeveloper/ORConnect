package com.example.aichat.ui.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.components.ModalSideSheet
import com.example.aichat.ui.components.ModalSideSheetContent
import com.example.aichat.ui.theme.AIChatTheme

// Smallest height of a switch row. It is also the minimum touch target.
private val ChatSettingsRowMinHeight = 56.dp

// Space between a row's icon and its label, and between its label and its switch.
private val ChatSettingsRowIconGap = 16.dp
private val ChatSettingsRowTrailingGap = 8.dp

/**
 * The chat settings side sheet, opened from the "Chat settings" item in the input bar's plus menu. It slides in
 * from the end edge of the window, like the add models sheet.
 */
@Composable
fun ChatSettingsSheet(
    webSearchEnabled: Boolean,
    onWebSearchChange: (Boolean) -> Unit,
    onWebSearchSettingsClick: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    ModalSideSheet(
        headline = stringResource(R.string.chat_settings),
        onDismissRequest = onDismissRequest,
    ) {
        ChatSettingsContent(
            webSearchEnabled = webSearchEnabled,
            onWebSearchChange = onWebSearchChange,
            onWebSearchSettingsClick = onWebSearchSettingsClick,
        )
    }
}

/**
 * The rows of the chat settings sheet. It holds no state, so previews and screenshot tests can show each state.
 * The Web Search switch changes its value when tapped anywhere along it. The arrow after it opens the web search
 * settings instead.
 */
@Composable
internal fun ChatSettingsContent(
    webSearchEnabled: Boolean,
    onWebSearchChange: (Boolean) -> Unit,
    onWebSearchSettingsClick: () -> Unit,
) {
    SwitchRow(
        headline = R.string.web_search,
        icon = R.drawable.ic_language,
        checked = webSearchEnabled,
        onCheckedChange = onWebSearchChange,
        onSettingsClick = onWebSearchSettingsClick,
    )
}

/**
 * An icon and a label on the left, and a switch on the right. The switch area is the tap target that changes the
 * value, and the switch only shows it. When [onSettingsClick] is set, an arrow follows the switch and opens the
 * settings for the row, and tapping it does not change the value.
 */
@Composable
private fun SwitchRow(
    @StringRes headline: Int,
    @DrawableRes icon: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onSettingsClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ChatSettingsRowMinHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = ChatSettingsRowMinHeight)
                .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(ChatSettingsRowIconGap))
            Text(
                text = stringResource(headline),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(ChatSettingsRowTrailingGap))
            Switch(checked = checked, onCheckedChange = null)
        }
        if (onSettingsClick != null) {
            IconButton(onClick = onSettingsClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(R.string.web_search_settings),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun ChatSettingsSheetPreview() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.chat_settings), onCloseClick = {}) {
                ChatSettingsContent(
                    webSearchEnabled = false,
                    onWebSearchChange = {},
                    onWebSearchSettingsClick = {},
                )
            }
        }
    }
}
