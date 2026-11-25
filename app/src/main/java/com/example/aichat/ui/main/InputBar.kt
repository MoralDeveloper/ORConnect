package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.coroutines.flow.drop

// The bar is a pill. It never gets shorter than this, so the placeholder and the buttons stay readable.
private val InputBarMinHeight = 84.dp

// Icon buttons keep a 48dp touch target. The voice button is a little smaller, like the reference.
private val ActionButtonSize = 48.dp
private val VoiceButtonSize = 44.dp

// The add and microphone glyphs are drawn larger than the default 24dp icon.
private val ActionIconSize = 30.dp

// Space between the add button and the text, and between the text and the trailing buttons.
private val LeadingTextGap = 12.dp
private val TrailingButtonGap = 6.dp

/**
 * The input bar at the bottom of the main screen: an add button, a text field with a placeholder, a voice
 * input button, and a voice mode button. The text field takes the width left between the buttons, so the
 * buttons keep their size on every window size.
 */
@Composable
fun InputBar(
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fieldState = rememberTextFieldState(initialText = text)
    val currentText by rememberUpdatedState(text)
    // Copies changes made outside the field, such as a reset from the ViewModel, into the field.
    LaunchedEffect(text) {
        if (fieldState.text.toString() != text) fieldState.edit { replace(0, length, text) }
    }
    // Reports typing to the caller. The first emission is the initial text, so it is skipped.
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .collect { if (it != currentText) onTextChange(it) }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = InputBarMinHeight),
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = InputBarMinHeight)
                .padding(start = 18.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {},
                modifier = Modifier.size(ActionButtonSize),
                colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.add),
                    modifier = Modifier.size(ActionIconSize),
                )
            }
            Spacer(Modifier.width(LeadingTextGap))
            BasicTextField(
                state = fieldState,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 24.dp),
                decorator = TextFieldDecorator { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.input_placeholder),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            IconButton(
                onClick = {},
                modifier = Modifier.size(ActionButtonSize),
                colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mic),
                    contentDescription = stringResource(R.string.voice_input),
                    modifier = Modifier.size(ActionIconSize),
                )
            }
            Spacer(Modifier.width(TrailingButtonGap))
            FilledIconButton(
                onClick = {},
                modifier = Modifier.size(VoiceButtonSize),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_graphic_eq),
                    contentDescription = stringResource(R.string.voice_mode),
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 411)
@Composable
private fun InputBarPreview() {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            InputBar(text = "", onTextChange = {})
        }
    }
}
