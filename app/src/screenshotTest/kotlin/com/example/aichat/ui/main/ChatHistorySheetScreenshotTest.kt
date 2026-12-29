package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.data.chat.ChatSummary
import com.example.aichat.ui.components.ModalSideSheetContent
import com.example.aichat.ui.components.ModalSideSheetSide
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ChatHistoryPortrait() {
    AIChatTheme {
        ChatHistoryOnScreen(chats = ChatHistorySamples.chats)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ChatHistoryLandscape() {
    AIChatTheme {
        ChatHistoryOnScreen(chats = ChatHistorySamples.chats)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ChatHistoryPinnedPortrait() {
    AIChatTheme {
        ChatHistoryOnScreen(
            chats = ChatHistorySamples.chats.mapIndexed { index, chat -> if (index == 1) chat.copy(pinned = true) else chat },
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ChatHistoryEmptyPortrait() {
    AIChatTheme {
        ChatHistoryOnScreen(chats = emptyList())
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ChatHistoryReplyInProgressPortrait() {
    AIChatTheme {
        ChatHistoryOnScreen(chats = ChatHistorySamples.chats, actionsEnabled = false)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ChatHistorySearchResultsPortrait() {
    AIChatTheme {
        ChatHistoryOnScreen(chats = ChatHistorySamples.chats, searchQuery = "weekend")
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ChatHistorySearchNoResultsLandscape() {
    AIChatTheme {
        ChatHistoryOnScreen(chats = ChatHistorySamples.chats, searchQuery = "not found")
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891, fontScale = 2f)
@Composable
fun ChatHistorySearchFieldLargeFontPortrait() {
    AIChatTheme {
        ChatHistoryOnScreen(chats = ChatHistorySamples.chats, searchQuery = "weekend")
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ChatActionsUnpinnedPortrait() {
    AIChatTheme {
        ChatActionsOnScreen(pinned = false)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ChatActionsPinnedPortrait() {
    AIChatTheme {
        ChatActionsOnScreen(pinned = true)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun RenameChatPortrait() {
    AIChatTheme {
        RenameChatOnScreen()
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun RenameChatLandscape() {
    AIChatTheme {
        RenameChatOnScreen()
    }
}

@Composable
private fun RenameChatOnScreen() {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            modifier = Modifier.widthIn(min = 280.dp, max = 560.dp),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                RenameChatField(rememberTextFieldState(initialText = ChatHistorySamples.chats.first().title))
            }
        }
    }
}

// Shows the actions on a bottom sheet surface, anchored to the bottom edge as the sheet is on screen.
@Composable
private fun ChatActionsOnScreen(pinned: Boolean) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            ChatActionsContent(pinned = pinned, onPinClick = {}, onRenameClick = {}, onDeleteClick = {})
        }
    }
}

// Places the sheet panel at the start edge, as the dialog does on screen.
@Composable
private fun ChatHistoryOnScreen(
    chats: List<ChatSummary>,
    actionsEnabled: Boolean = true,
    searchQuery: String = "",
) {
    val searchState = rememberTextFieldState(initialText = searchQuery)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        ModalSideSheetContent(headline = "Chats", onCloseClick = {}, side = ModalSideSheetSide.Start) {
            ChatHistoryContent(
                chats = chats,
                searchState = searchState,
                today = ChatHistorySamples.today,
                currentChatId = chats.firstOrNull()?.id,
                actionsEnabled = actionsEnabled,
                onNewChatClick = {},
                onChatClick = {},
                onChatLongClick = {},
            )
        }
    }
}
