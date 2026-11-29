package com.example.aichat.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModalSideSheetPortrait() {
    AIChatTheme {
        SheetOnScreen {
            ModalSideSheetContent(headline = "Add models", onCloseClick = {})
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun ModalSideSheetLandscape() {
    AIChatTheme {
        SheetOnScreen {
            ModalSideSheetContent(headline = "Add models", onCloseClick = {})
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun ModalSideSheetStartPortrait() {
    AIChatTheme {
        SheetOnScreen(alignment = Alignment.CenterStart) {
            ModalSideSheetContent(headline = "Chats", onCloseClick = {}, side = ModalSideSheetSide.Start)
        }
    }
}

// Places the panel at the end edge, as the dialog does on screen, unless [alignment] says otherwise.
@Composable
private fun SheetOnScreen(alignment: Alignment = Alignment.CenterEnd, content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = alignment) {
        content()
    }
}
