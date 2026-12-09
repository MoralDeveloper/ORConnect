package com.example.aichat.ui.main

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.chat.ChatMessage
import com.example.aichat.data.chat.ChatRole
import com.example.aichat.data.chat.SavedChat
import com.example.aichat.ui.components.ModalSideSheet
import com.example.aichat.ui.components.ModalSideSheetContent
import com.example.aichat.ui.components.ModalSideSheetSide
import com.example.aichat.ui.theme.AIChatTheme

// Space between the new chat button and the chat list, and between chat rows.
private val SectionGap = 12.dp
private val RowGap = 4.dp

// Space between the icon and the label of the new chat button.
private val ButtonIconGap = 8.dp

// Padding inside a chat row, and the size of the pin shown on a pinned chat.
private val RowHorizontalPadding = 16.dp
private val RowVerticalPadding = 12.dp
private val PinIconSize = 16.dp
private val PinIconGap = 8.dp

// Opacity of the chat rows while a reply streams in. Matches the disabled content opacity in Material.
private const val DisabledRowAlpha = 0.38f

/**
 * The chat history side sheet, opened from the menu button on the left. It starts a new chat and lists the saved
 * chats, pinned chats first, then most recently updated first. Choosing a chat opens it in the conversation and closes
 * the sheet. Holding a chat opens its actions sheet, where it can be pinned, renamed, or deleted. The actions are
 * turned off while [actionsEnabled] is false, which is while a reply streams in.
 */
@Composable
fun ChatHistorySheet(
    chats: List<SavedChat>,
    currentChatId: String?,
    actionsEnabled: Boolean,
    onNewChat: () -> Unit,
    onChatSelect: (String) -> Unit,
    onChatPinChange: (String, Boolean) -> Unit,
    onChatRename: (String, String) -> Unit,
    onChatDelete: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    // The chat whose actions sheet is open, and the chat being renamed. Each is looked up in [chats], so the sheet
    // closes by itself when its chat is deleted.
    var actionsChatId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameChatId by rememberSaveable { mutableStateOf<String?>(null) }

    ModalSideSheet(
        headline = stringResource(R.string.chats),
        onDismissRequest = onDismissRequest,
        side = ModalSideSheetSide.Start,
    ) { closeSheet ->
        ChatHistoryContent(
            chats = chats,
            currentChatId = currentChatId,
            actionsEnabled = actionsEnabled,
            onNewChatClick = {
                onNewChat()
                closeSheet()
            },
            onChatClick = { chatId ->
                onChatSelect(chatId)
                closeSheet()
            },
            onChatLongClick = { chatId -> actionsChatId = chatId },
        )
    }

    chats.firstOrNull { it.id == actionsChatId }?.let { chat ->
        ChatActionsSheet(
            pinned = chat.pinned,
            onPinClick = {
                onChatPinChange(chat.id, !chat.pinned)
                actionsChatId = null
            },
            onRenameClick = {
                renameChatId = chat.id
                actionsChatId = null
            },
            onDeleteClick = {
                onChatDelete(chat.id)
                actionsChatId = null
            },
            onDismissRequest = { actionsChatId = null },
        )
    }
    chats.firstOrNull { it.id == renameChatId }?.let { chat ->
        RenameChatDialog(
            initialTitle = chat.title,
            onRenameClick = { title ->
                onChatRename(chat.id, title)
                renameChatId = null
            },
            onDismissRequest = { renameChatId = null },
        )
    }
}

/**
 * The new chat button and the chat list for the sheet. It holds no state, so previews and screenshot tests can show
 * each state. The chat in [currentChatId] is highlighted, and a pinned chat shows a pin. Holding a chat calls
 * [onChatLongClick] with its id, unless [actionsEnabled] is false.
 */
@Composable
internal fun ColumnScope.ChatHistoryContent(
    chats: List<SavedChat>,
    currentChatId: String?,
    actionsEnabled: Boolean,
    onNewChatClick: () -> Unit,
    onChatClick: (String) -> Unit,
    onChatLongClick: (String) -> Unit,
) {
    FilledTonalButton(
        onClick = onNewChatClick,
        enabled = actionsEnabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(painter = painterResource(R.drawable.ic_edit_square), contentDescription = null)
        Spacer(Modifier.width(ButtonIconGap))
        Text(stringResource(R.string.new_chat))
    }
    Spacer(Modifier.height(SectionGap))
    if (chats.isEmpty()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.no_chats),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(RowGap),
        ) {
            items(chats, key = { it.id }) { chat ->
                ChatRow(
                    title = chat.title,
                    pinned = chat.pinned,
                    selected = chat.id == currentChatId,
                    enabled = actionsEnabled,
                    onClick = { onChatClick(chat.id) },
                    onLongClick = { onChatLongClick(chat.id) },
                )
            }
        }
    }
}

/**
 * One saved chat. A tap runs [onClick] and a hold runs [onLongClick]. Both are off while [enabled] is false. The row is
 * clipped to its shape before the click handling, so the ripple stays inside the rounded corners.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(
    title: String,
    pinned: Boolean,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    // Only the selected chat has a fill. Other rows sit directly on the sheet, with no background of their own.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DisabledRowAlpha)
            .clip(shape)
            .then(
                if (selected) {
                    Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(
                modifier = Modifier.padding(horizontal = RowHorizontalPadding, vertical = RowVerticalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (pinned) {
                    Spacer(Modifier.width(PinIconGap))
                    Icon(
                        painter = painterResource(R.drawable.ic_push_pin),
                        contentDescription = stringResource(R.string.pinned_chat),
                        modifier = Modifier.size(PinIconSize),
                    )
                }
            }
        }
    }
}

/** Sample chats for previews and screenshot tests. */
internal object ChatHistorySamples {
    val chats = listOf(
        SavedChat(
            id = "chat-3",
            title = "Explain sealed interfaces in Kotlin",
            messages = listOf(
                ChatMessage(ChatRole.USER, "Explain sealed interfaces in Kotlin"),
                ChatMessage(ChatRole.ASSISTANT, "A sealed interface limits its implementations."),
            ),
        ),
        SavedChat(
            id = "chat-2",
            title = "Plan a weekend trip to the coast",
            messages = listOf(ChatMessage(ChatRole.USER, "Plan a weekend trip to the coast")),
        ),
        SavedChat(
            id = "chat-1",
            title = "Write a regex for dates",
            messages = listOf(ChatMessage(ChatRole.USER, "Write a regex for dates")),
        ),
    )
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun ChatHistoryContentPreview() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            ModalSideSheetContent(
                headline = stringResource(R.string.chats),
                onCloseClick = {},
                side = ModalSideSheetSide.Start,
            ) {
                ChatHistoryContent(
                    chats = ChatHistorySamples.chats,
                    currentChatId = ChatHistorySamples.chats.first().id,
                    actionsEnabled = true,
                    onNewChatClick = {},
                    onChatClick = {},
                    onChatLongClick = {},
                )
            }
        }
    }
}
