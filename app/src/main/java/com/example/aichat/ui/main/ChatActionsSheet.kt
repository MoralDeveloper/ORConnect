package com.example.aichat.ui.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme

// Space below the last action, so it clears the bottom of the sheet.
private val ActionsBottomPadding = 16.dp

/**
 * The sheet opened by holding a chat in the chat history. It pins the chat, or unpins it when [pinned] is true,
 * renames it, or deletes it. Each action runs its callback, and the sheet is then closed by the caller.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatActionsSheet(
    pinned: Boolean,
    onPinClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismissRequest) {
        ChatActionsContent(
            pinned = pinned,
            onPinClick = onPinClick,
            onRenameClick = onRenameClick,
            onDeleteClick = onDeleteClick,
        )
    }
}

/**
 * The actions of the chat sheet. It holds no state, so previews and screenshot tests can show each state. The pin
 * action reads "Unpin" for a chat that is already pinned.
 */
@Composable
internal fun ChatActionsContent(
    pinned: Boolean,
    onPinClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = ActionsBottomPadding)) {
        ChatActionRow(
            icon = R.drawable.ic_push_pin,
            label = if (pinned) R.string.unpin_chat else R.string.pin_chat,
            onClick = onPinClick,
        )
        ChatActionRow(icon = R.drawable.ic_edit, label = R.string.rename_chat, onClick = onRenameClick)
        ChatActionRow(icon = R.drawable.ic_delete, label = R.string.delete_chat, onClick = onDeleteClick)
    }
}

// The rows are transparent so they sit on the sheet. A ListItem is filled with the surface color by default, which is
// a different shade from the sheet.
@Composable
private fun ChatActionRow(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/**
 * The dialog that renames a chat. The title starts as [initialTitle]. Saving is off while the title is blank, and
 * [onRenameClick] receives the title trimmed.
 */
@Composable
fun RenameChatDialog(
    initialTitle: String,
    onRenameClick: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val titleState = rememberTextFieldState(initialText = initialTitle)
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.rename_chat)) },
        text = { RenameChatField(titleState) },
        confirmButton = {
            TextButton(
                onClick = { onRenameClick(titleState.text.toString().trim()) },
                enabled = titleState.text.isNotBlank(),
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

/** The single-line field that holds the chat title in [RenameChatDialog]. */
@Composable
internal fun RenameChatField(titleState: TextFieldState) {
    OutlinedTextField(
        state = titleState,
        modifier = Modifier.fillMaxWidth(),
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = OutlinedTextFieldDefaults.roundedShape,
    )
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun ChatActionsContentPreview() {
    AIChatTheme {
        ChatActionsContent(pinned = false, onPinClick = {}, onRenameClick = {}, onDeleteClick = {})
    }
}
