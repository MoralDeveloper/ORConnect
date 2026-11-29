package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.data.chat.SavedChat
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

// Places the sheet panel at the start edge, as the dialog does on screen.
@Composable
private fun ChatHistoryOnScreen(chats: List<SavedChat>, actionsEnabled: Boolean = true) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        ModalSideSheetContent(headline = "Chats", onCloseClick = {}, side = ModalSideSheetSide.Start) {
            ChatHistoryContent(
                chats = chats,
                currentChatId = chats.firstOrNull()?.id,
                actionsEnabled = actionsEnabled,
                onNewChatClick = {},
                onChatClick = {},
            )
        }
    }
}
