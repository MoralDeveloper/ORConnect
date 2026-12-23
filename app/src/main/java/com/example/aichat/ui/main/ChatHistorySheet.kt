package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.chat.ChatSummary
import com.example.aichat.ui.components.ModalSideSheet
import com.example.aichat.ui.components.ModalSideSheetContent
import com.example.aichat.ui.components.ModalSideSheetSide
import com.example.aichat.ui.theme.AIChatTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// Space between the controls and the chat list, and between sections and chat rows.
private val SectionGap = 12.dp
private val RowGap = 4.dp

// Space between the icon and the label of the new chat button.
private val ButtonIconGap = 8.dp

// The search field is at least 48dp, the minimum touch target, and grows with larger font sizes. The 24dp text line
// with 4dp above and below it fits in 48dp at the default font size.
private val SearchFieldMinHeight = 48.dp
private val SearchFieldVerticalPadding = 4.dp

// Padding inside a chat row, and the size of the pin shown on a pinned chat.
private val RowHorizontalPadding = 16.dp
private val RowVerticalPadding = 12.dp
private val PinIconSize = 20.dp
private val PinIconGap = 8.dp

// Space between a section label and the line that runs after it.
private val SectionLabelGap = 12.dp

// Opacity of the chat rows while a reply streams in, and of disabled rows in the side sheets.
// Matches the disabled content opacity in Material.
internal const val DisabledRowAlpha = 0.38f

/**
 * The chat history side sheet, opened from the menu button on the left. It starts a new chat and lists the saved
 * chats in sections: pinned chats first, then the rest by when they were last updated (today, yesterday, and so on).
 * Choosing a chat opens it in the conversation and closes
 * the sheet. Holding a chat opens its actions sheet, where it can be pinned, renamed, or deleted. The actions are
 * turned off while [actionsEnabled] is false, which is while a reply streams in.
 */
@Composable
fun ChatHistorySheet(
    chats: List<ChatSummary>,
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
    val searchState = rememberSaveable(saver = TextFieldState.Saver) { TextFieldState() }

    ModalSideSheet(
        headline = stringResource(R.string.chats),
        onDismissRequest = onDismissRequest,
        side = ModalSideSheetSide.Start,
    ) { closeSheet ->
        ChatHistoryContent(
            chats = chats,
            searchState = searchState,
            today = LocalDate.now(),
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
 * each state. The chats are listed in sections, grouped by the day they were last updated relative to [today]. The chat
 * in [currentChatId] is highlighted, and a pinned chat shows a pin. Holding a chat calls [onChatLongClick] with its id,
 * unless [actionsEnabled] is false.
 */
@Composable
internal fun ColumnScope.ChatHistoryContent(
    chats: List<ChatSummary>,
    searchState: TextFieldState,
    today: LocalDate,
    currentChatId: String?,
    actionsEnabled: Boolean,
    onNewChatClick: () -> Unit,
    onChatClick: (String) -> Unit,
    onChatLongClick: (String) -> Unit,
) {
    val query = searchState.text.toString()
    val matchingChats = remember(chats, query) {
        val search = query.trim()
        chats.filter { it.title.contains(search, ignoreCase = true) }
    }
    val sections = remember(matchingChats, today) { groupChats(matchingChats, today, ZoneId.systemDefault()) }
    FilledTonalButton(
        onClick = onNewChatClick,
        enabled = actionsEnabled,
        modifier = Modifier.fillMaxWidth(),
        shape = ButtonDefaults.shape,
    ) {
        Icon(painter = painterResource(R.drawable.ic_edit_square), contentDescription = null)
        Spacer(Modifier.width(ButtonIconGap))
        Text(stringResource(R.string.new_chat))
    }
    Spacer(Modifier.height(SectionGap))
    val searchLabel = stringResource(R.string.search_chats)
    OutlinedTextField(
        state = searchState,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SearchFieldMinHeight)
            .semantics { contentDescription = searchLabel },
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = ButtonDefaults.shape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = SearchFieldVerticalPadding),
        placeholder = { Text(searchLabel) },
        leadingIcon = { Icon(painter = painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { searchState.edit { replace(0, length, "") } }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.clear_search),
                    )
                }
            }
        } else {
            null
        },
    )
    Spacer(Modifier.height(SectionGap))
    if (matchingChats.isEmpty()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(if (chats.isEmpty()) R.string.no_chats else R.string.no_matching_chats),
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
            sections.forEachIndexed { index, group ->
                item(key = group.section) {
                    ChatSectionLabel(
                        label = stringResource(group.section.labelRes),
                        modifier = Modifier.padding(top = if (index == 0) 0.dp else SectionGap),
                    )
                }
                items(group.chats, key = { it.id }) { chat ->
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
}

/** The label of a section of the chat list, with a line running after it. */
@Composable
private fun ChatSectionLabel(label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = RowHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f).padding(start = SectionLabelGap),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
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
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DisabledRowAlpha)
            .clip(shape)
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
    ) {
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
                    painter = painterResource(R.drawable.ic_push_pin_filled),
                    contentDescription = stringResource(R.string.pinned_chat),
                    modifier = Modifier.size(PinIconSize),
                )
            }
        }
    }
}

/** The sections of the chat list, in the order they are listed. */
internal enum class ChatSection(@StringRes val labelRes: Int) {
    Pinned(R.string.chats_pinned),
    Today(R.string.chats_today),
    Yesterday(R.string.chats_yesterday),
    LastWeek(R.string.chats_last_week),
    LastMonth(R.string.chats_last_month),
    LastYear(R.string.chats_last_year),
    Older(R.string.chats_older),
}

/** The chats of one [section], in the order they were given. */
internal data class ChatSectionChats(val section: ChatSection, val chats: List<ChatSummary>)

/**
 * Sorts [chats] into sections, and returns only the sections that have chats. Pinned chats form the [ChatSection.Pinned]
 * section. Every other chat is placed by the day its [ChatSummary.updatedAt] falls on in [zone], counted back from
 * [today]: the same day is Today, the day before is Yesterday, up to 7 days back is Last week, up to 30 days back is Last
 * month, up to 365 days back is Last year, and anything older, or with no time saved, is Older. A time after [today]
 * counts as Today.
 */
internal fun groupChats(chats: List<ChatSummary>, today: LocalDate, zone: ZoneId): List<ChatSectionChats> {
    val sections = chats.groupBy { chat ->
        if (chat.pinned) ChatSection.Pinned else sectionOf(chat.updatedAt, today, zone)
    }
    return ChatSection.entries.mapNotNull { section -> sections[section]?.let { ChatSectionChats(section, it) } }
}

private fun sectionOf(updatedAt: Long, today: LocalDate, zone: ZoneId): ChatSection {
    if (updatedAt == 0L) return ChatSection.Older
    val date = Instant.ofEpochMilli(updatedAt).atZone(zone).toLocalDate()
    val daysAgo = ChronoUnit.DAYS.between(date, today)
    return when {
        daysAgo <= 0 -> ChatSection.Today
        daysAgo == 1L -> ChatSection.Yesterday
        daysAgo <= 7 -> ChatSection.LastWeek
        daysAgo <= 30 -> ChatSection.LastMonth
        daysAgo <= 365 -> ChatSection.LastYear
        else -> ChatSection.Older
    }
}

/** Sample chats for previews and screenshot tests, which are placed relative to [today]. */
internal object ChatHistorySamples {
    val today: LocalDate = LocalDate.of(2026, 12, 22)

    val chats = listOf(
        ChatSummary(
            id = "chat-3",
            title = "Explain sealed interfaces in Kotlin",
            createdAt = daysAgo(0),
            updatedAt = daysAgo(0),
        ),
        ChatSummary(
            id = "chat-2",
            title = "Plan a weekend trip to the coast",
            createdAt = daysAgo(1),
            updatedAt = daysAgo(1),
        ),
        ChatSummary(
            id = "chat-1",
            title = "Write a regex for dates",
            createdAt = daysAgo(5),
            updatedAt = daysAgo(5),
        ),
    )

    private fun daysAgo(days: Long): Long =
        today.minusDays(days).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun ChatHistoryContentPreview() {
    val searchState = rememberTextFieldState()
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            ModalSideSheetContent(
                headline = stringResource(R.string.chats),
                onCloseClick = {},
                side = ModalSideSheetSide.Start,
            ) {
                ChatHistoryContent(
                    chats = ChatHistorySamples.chats,
                    searchState = searchState,
                    today = ChatHistorySamples.today,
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
