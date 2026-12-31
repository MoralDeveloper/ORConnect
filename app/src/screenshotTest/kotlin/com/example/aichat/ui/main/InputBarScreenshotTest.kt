package com.example.aichat.ui.main

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarIdleScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                InputBar(text = "", onTextChange = {})
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarVoiceModeScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = 0.dp,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                    useSendIconForEmptyInput = false,
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarTypedScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            // Text keeps the bar widened, so it gets the same 43dp side margin as the main screen.
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 43.dp, vertical = 16.dp)) {
                InputBar(text = "Hello", onTextChange = {})
            }
        }
    }
}

// Text on several lines grows the field and the bar. The controls stay beside the last line.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 200)
@Composable
fun InputBarMultilineScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 43.dp, vertical = 16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(initialText = "First line\nSecond line\nThird line"),
                    showPlaceholder = false,
                    expansion = InputBarFocusedExpansion,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                    showSend = true,
                )
            }
        }
    }
}

// The bar widens while the text field has focus. These pin the mid and fully expanded widths. The 43dp margin
// matches the main screen's insets, so the expanded bar stays inside the screen.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarFocusHalfScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 43.dp, vertical = 16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = InputBarFocusedExpansion / 2,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarFocusedScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 43.dp, vertical = 16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = InputBarFocusedExpansion,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                )
            }
        }
    }
}

// Narrow phones: the text field gives up width first, so the buttons and the placeholder keep a readable size.
@PreviewTest
@Preview(showBackground = true, widthDp = 320, heightDp = 120)
@Composable
fun InputBarNarrowScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                InputBar(text = "", onTextChange = {})
            }
        }
    }
}

// While a reply streams in, the send button is shown but off.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarSendDisabledScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 43.dp, vertical = 16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(initialText = "Hello"),
                    showPlaceholder = false,
                    expansion = InputBarFocusedExpansion,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                    showSend = true,
                    sendEnabled = false,
                )
            }
        }
    }
}

// While a reply streams in, the primary button is a red stop button in place of the send button.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarStreamingScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 43.dp, vertical = 16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = InputBarFocusedExpansion,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                    streaming = true,
                )
            }
        }
    }
}

// Picked media sits in a row above the text field. The sample URIs cannot be read, so the tiles stay empty here.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 200)
@Composable
fun InputBarWithMediaScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = 0.dp,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                    media = listOf(
                        Uri.parse("content://media/picker/0/item/1"),
                        Uri.parse("content://media/picker/0/item/2"),
                        Uri.parse("content://media/picker/0/item/3"),
                    ),
                )
            }
        }
    }
}

// The plus menu is open: the bar takes the vibrant toolbar colors, and its icons replace the text field.
@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarMenuOpenScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = 0.dp,
                    menuExpanded = true,
                    onMenuExpandedChange = {},
                    modelSelected = true,
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarMenuOpenWithoutModelScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = 0.dp,
                    menuExpanded = true,
                    onMenuExpandedChange = {},
                    modelSelected = false,
                )
            }
        }
    }
}

// On a narrow phone the menu icons scroll sideways so the remaining icons can be reached.
@PreviewTest
@Preview(showBackground = true, widthDp = 320, heightDp = 120)
@Composable
fun InputBarMenuOpenNarrowScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = 0.dp,
                    menuExpanded = true,
                    onMenuExpandedChange = {},
                    modelSelected = true,
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarRecordingScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 43.dp, vertical = 16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = InputBarFocusedExpansion,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                    voiceInputState = VoiceInputUiState(
                        status = VoiceInputStatus.Recording,
                        samples = List(32) { index -> (index % 8) / 7f },
                        sampleCount = 32,
                    ),
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 320, heightDp = 120)
@Composable
fun InputBarRecordingNarrowScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = InputBarFocusedExpansion,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                    voiceInputState = VoiceInputUiState(
                        status = VoiceInputStatus.Recording,
                        samples = List(32) { index -> (index % 8) / 7f },
                        sampleCount = 32,
                    ),
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarTranscribingScreenshot() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 43.dp, vertical = 16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = InputBarFocusedExpansion,
                    menuExpanded = false,
                    onMenuExpandedChange = {},
                    voiceInputState = VoiceInputUiState(status = VoiceInputStatus.Transcribing),
                )
            }
        }
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarMenuTransitionStartScreenshot() {
    InputBarMenuTransitionScreenshot(menuExpanded = false, menuProgress = 0f)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarMenuTransitionHalfScreenshot() {
    InputBarMenuTransitionScreenshot(menuExpanded = true, menuProgress = 0.5f)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 120)
@Composable
fun InputBarMenuTransitionEndScreenshot() {
    InputBarMenuTransitionScreenshot(menuExpanded = true, menuProgress = 1f)
}

@Composable
private fun InputBarMenuTransitionScreenshot(menuExpanded: Boolean, menuProgress: Float) {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                InputBarContent(
                    fieldState = rememberTextFieldState(),
                    showPlaceholder = true,
                    expansion = 0.dp,
                    menuExpanded = menuExpanded,
                    menuProgress = menuProgress,
                    onMenuExpandedChange = {},
                    modelSelected = true,
                )
            }
        }
    }
}
