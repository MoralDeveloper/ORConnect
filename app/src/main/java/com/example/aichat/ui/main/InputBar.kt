package com.example.aichat.ui.main

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.coroutines.flow.drop

internal const val InputBarTestTag = "InputBar"

// The toolbar never gets shorter than this, so the placeholder and the buttons stay readable.
private val InputBarMinHeight = 84.dp

// Icon buttons keep a 48dp touch target. The voice button is a little smaller, like the reference.
private val ActionButtonSize = 48.dp
private val VoiceButtonSize = 44.dp

// The add and microphone glyphs are drawn larger than the default 24dp icon.
private val ActionIconSize = 30.dp

// Space between the add button and the text, and between the text and the trailing buttons.
private val LeadingTextGap = 12.dp
private val TrailingButtonGap = 6.dp

// The bar grows by this much in total while the text field has focus: half on each side, kept centered.
internal val InputBarFocusedExpansion = 64.dp

/**
 * The input bar at the bottom of the main screen: a Material 3 Expressive floating toolbar holding an add
 * button, a text field with a placeholder, a voice input button, and a voice mode button. The text field
 * takes the width left between the buttons, so the buttons keep their size on every window size.
 *
 * Tapping the bar focuses the text field, which widens the bar by [InputBarFocusedExpansion].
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

    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val expansion by animateDpAsState(
        targetValue = if (focused) InputBarFocusedExpansion else 0.dp,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "input bar expansion",
    )

    InputBarContent(
        fieldState = fieldState,
        showPlaceholder = text.isEmpty(),
        expansion = expansion,
        modifier = modifier,
        fieldModifier = Modifier
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused },
        onBarClick = { focusRequester.requestFocus() },
    )
}

/**
 * The input bar's layout at a given [expansion]. It holds no state, so previews and screenshot tests can pin
 * the width. [fieldModifier] is applied to the text field and [onBarClick] runs when the bar is tapped.
 */
@Composable
internal fun InputBarContent(
    fieldState: TextFieldState,
    showPlaceholder: Boolean,
    expansion: Dp,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    onBarClick: () -> Unit = {},
) {
    val barInteractionSource = remember { MutableInteractionSource() }
    HorizontalFloatingToolbar(
        expanded = true,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = InputBarMinHeight)
            .expandedWidth(expansion)
            .testTag(InputBarTestTag)
            .clickable(
                interactionSource = barInteractionSource,
                indication = null,
                onClick = onBarClick,
            ),
        contentPadding = PaddingValues(start = 18.dp, end = 20.dp),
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
            // Same height as the icon buttons, so the text is centered on the same line as the icons.
            modifier = fieldModifier
                .weight(1f)
                .height(ActionButtonSize),
            decorator = TextFieldDecorator { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (showPlaceholder) {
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

/**
 * Widens the content by [extra] in total, half on each side, and keeps the width the parent reserves for it.
 * The content is centered on the parent and may extend past its bounds.
 */
private fun Modifier.expandedWidth(extra: Dp): Modifier = layout { measurable, constraints ->
    val extraPx = extra.roundToPx()
    val width = constraints.maxWidth + extraPx
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) {
        placeable.placeRelative(x = -extraPx / 2, y = 0)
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
