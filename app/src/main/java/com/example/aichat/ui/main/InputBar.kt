package com.example.aichat.ui.main

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.FloatingActionButtonMenuScope
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.coroutines.flow.drop

internal const val InputBarTestTag = "InputBar"

// The toolbar is always this tall. Its content is 48dp, so the toolbar never stretches to fill the space above it.
private val InputBarMinHeight = 84.dp

// Icon buttons keep a 48dp touch target. The voice button is a little smaller, like the reference.
private val ActionButtonSize = 48.dp
private val VoiceButtonSize = 44.dp

// The plus and microphone glyphs are drawn larger than the default 24dp icon.
private val ActionIconSize = 30.dp

// Space between the plus button and the text, and between the text and the trailing buttons.
private val LeadingTextGap = 12.dp
private val TrailingButtonGap = 6.dp

// Space between the attachment menu and the bar while the menu is open.
private val InputBarMenuGap = 12.dp

// The bar grows by this much in total while the text field has focus: half on each side, kept centered.
internal val InputBarFocusedExpansion = 64.dp

// The keyboard can settle a little below its full height after it opens. A drop smaller than this, measured from
// the highest height seen, is not a hide.
private val InputBarImeSettleTolerance = 24.dp

/**
 * The input bar at the bottom of the main screen: a Material 3 Expressive floating toolbar holding a plus
 * button, a text field with a placeholder, a voice input button, and a primary button. The primary button is
 * voice mode while the field is empty, and turns into a send button with an up arrow once text is typed. The
 * plus button opens a menu of attachment and chat options above the bar. The text field takes the width left
 * between the buttons, so the buttons keep their size on every window size.
 *
 * Tapping the bar focuses the text field, which widens the bar by [InputBarFocusedExpansion]. Hiding the
 * keyboard narrows the bar once it has dropped by more than the settle tolerance, and the focus is cleared
 * once the keyboard is gone. A bar with text stays wide. Tapping the bar while the keyboard hides reopens it.
 *
 * [onSend] runs when the send button is tapped. [sendEnabled] turns the send button off, for example while a
 * reply is still streaming in. [onChatSettingsClick] runs when "Chat settings" is picked from the plus menu.
 *
 * Picking "Gallery" from the plus menu opens the system photo picker for any images and videos. The chosen items
 * are passed to [onMediaSelected]. Nothing is passed when the picker is cancelled.
 */
@Composable
fun InputBar(
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSend: () -> Unit = {},
    sendEnabled: Boolean = true,
    onChatSettingsClick: () -> Unit = {},
    onMediaSelected: (List<Uri>) -> Unit = {},
    imeInsets: WindowInsets = WindowInsets.ime,
) {
    val pickMedia = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) onMediaSelected(uris)
    }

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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    // Set when the keyboard starts to hide while the field has focus, and cleared once it stops hiding. The bar
    // narrows while it is set, but keeps focus until the keyboard is gone, so the keyboard is never told to hide in
    // the middle of a reopen.
    var collapsing by remember { mutableStateOf(false) }
    // Set when a tap reopens the keyboard while it is hiding. Hide frames that are still running are ignored until
    // the keyboard starts to rise again.
    var reopening by remember { mutableStateOf(false) }
    // The highest keyboard inset since it was last fully hidden. A smaller inset means the keyboard is hiding.
    var imePeakBottom by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }
    val expansion by animateDpAsState(
        // Text keeps the bar wide, even after the keyboard hides.
        targetValue = if (text.isNotEmpty() || (focused && !collapsing)) InputBarFocusedExpansion else 0.dp,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "input bar expansion",
    )

    // The keyboard's bottom inset shrinks on every frame while it hides. The bar narrows once the inset falls more
    // than the settle tolerance below the peak, and the focus is cleared once the keyboard is gone.
    val density = LocalDensity.current
    val currentFocused by rememberUpdatedState(focused)
    val settleTolerancePx = with(density) { InputBarImeSettleTolerance.roundToPx() }
    LaunchedEffect(imeInsets, density) {
        snapshotFlow { imeInsets.getBottom(density) }.collect { bottom ->
            val hiding = bottom < imePeakBottom - settleTolerancePx
            imePeakBottom = if (bottom == 0) 0 else maxOf(imePeakBottom, bottom)
            when {
                // Hide frames that are still running are ignored. The guard ends once the keyboard rises back to
                // its peak, so a small settle dip after that does not collapse the bar.
                reopening -> if (bottom > 0 && !hiding) reopening = false
                hiding && currentFocused -> {
                    collapsing = true
                    if (bottom == 0) focusManager.clearFocus()
                }
                // The keyboard is open or has come back up after a partial hide, so the bar widens again.
                !hiding -> collapsing = false
            }
        }
    }
    // Focusing the field closes the menu, so the two never stay open together.
    LaunchedEffect(focused) {
        if (focused) menuExpanded = false
    }
    BackHandler(enabled = menuExpanded) { menuExpanded = false }

    // True while the keyboard is hiding, including the frames after a collapse. A tap then reopens the keyboard.
    val keyboardHiding = { collapsing || imeInsets.getBottom(density) < imePeakBottom }
    // Asks for the keyboard again. A hide in progress ends here, and the hide frames that follow are ignored.
    val reopenKeyboard = {
        if (keyboardHiding()) {
            reopening = true
            collapsing = false
        }
        focusRequester.requestFocus()
        keyboardController?.show()
    }
    val currentReopenKeyboard by rememberUpdatedState(reopenKeyboard)

    InputBarContent(
        fieldState = fieldState,
        showPlaceholder = text.isEmpty(),
        showSend = text.isNotBlank(),
        sendEnabled = sendEnabled,
        onSend = onSend,
        expansion = expansion,
        menuExpanded = menuExpanded,
        onMenuExpandedChange = { menuExpanded = it },
        onChatSettingsClick = onChatSettingsClick,
        onGalleryClick = { pickMedia.launch(PickVisualMediaRequest(ImageAndVideo)) },
        modifier = modifier,
        fieldModifier = Modifier
            .focusRequester(focusRequester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) collapsing = false
            }
            // The field takes most of the bar and handles its own taps, so a press on it is watched here too.
            // The listener does not consume the press, so the field still places the cursor.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press && keyboardHiding()) currentReopenKeyboard()
                    }
                }
            },
        onBarClick = { currentReopenKeyboard() },
    )
}

/**
 * The input bar's layout at a given [expansion] and menu state. It holds no state, so previews and screenshot
 * tests can pin the width and the menu. [fieldModifier] is applied to the text field, [onMenuExpandedChange]
 * is called by the plus button, and [onBarClick] runs when the bar is tapped. [onChatSettingsClick] runs when
 * "Chat settings" is picked from the plus menu, and [onGalleryClick] runs when "Gallery" is picked. [showSend]
 * swaps the primary button from voice mode to send, which calls [onSend] when [sendEnabled] is true.
 */
@Composable
internal fun InputBarContent(
    fieldState: TextFieldState,
    showPlaceholder: Boolean,
    expansion: Dp,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    onBarClick: () -> Unit = {},
    onChatSettingsClick: () -> Unit = {},
    onGalleryClick: () -> Unit = {},
    showSend: Boolean = false,
    sendEnabled: Boolean = true,
    onSend: () -> Unit = {},
) {
    val barInteractionSource = remember { MutableInteractionSource() }
    val menuGap by animateDpAsState(
        targetValue = if (menuExpanded) InputBarMenuGap else 0.dp,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "input bar menu gap",
    )
    // The menu opens above the bar as an overlay, so it takes no space and the content above the bar stays put.
    Box(modifier = modifier.fillMaxWidth().expandedWidth(expansion)) {
        FloatingActionButtonMenu(
            expanded = menuExpanded,
            button = {},
            horizontalAlignment = Alignment.Start,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .liftedBy(InputBarMinHeight + menuGap),
        ) {
            InputBarMenuItem(
                label = R.string.camera,
                icon = R.drawable.ic_photo_camera,
                onClick = { onMenuExpandedChange(false) },
            )
            InputBarMenuItem(
                label = R.string.gallery,
                icon = R.drawable.ic_image,
                onClick = {
                    onMenuExpandedChange(false)
                    onGalleryClick()
                },
            )
            InputBarMenuItem(
                label = R.string.files,
                icon = R.drawable.ic_folder,
                onClick = { onMenuExpandedChange(false) },
            )
            InputBarMenuItem(
                label = R.string.chat_settings,
                icon = R.drawable.ic_settings,
                onClick = {
                    onMenuExpandedChange(false)
                    onChatSettingsClick()
                },
            )
        }
        HorizontalFloatingToolbar(
            expanded = true,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(InputBarMinHeight)
                .testTag(InputBarTestTag)
                .clickable(
                    interactionSource = barInteractionSource,
                    indication = null,
                    onClick = onBarClick,
                ),
            contentPadding = PaddingValues(start = 18.dp, end = 20.dp),
        ) {
            // A plain toggle with no container or shadow, so the plus is only an icon. It turns into a close sign
            // while the menu is open.
            IconToggleButton(
                checked = menuExpanded,
                onCheckedChange = onMenuExpandedChange,
                modifier = Modifier.size(ActionButtonSize),
                colors = IconButtonDefaults.iconToggleButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    checkedContainerColor = Color.Transparent,
                    checkedContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(
                    painter = painterResource(if (menuExpanded) R.drawable.ic_close else R.drawable.ic_add),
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
                // Voice mode does nothing yet. Send is only reachable once there is text to send.
                onClick = { if (showSend) onSend() },
                enabled = !showSend || sendEnabled,
                modifier = Modifier.size(VoiceButtonSize),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                if (showSend) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_upward),
                        contentDescription = stringResource(R.string.send),
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_graphic_eq),
                        contentDescription = stringResource(R.string.voice_mode),
                    )
                }
            }
        }
    }
}

/** One labeled row of the plus menu. Choosing it closes the menu through [onClick]. */
@Composable
private fun FloatingActionButtonMenuScope.InputBarMenuItem(
    @StringRes label: Int,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
) {
    FloatingActionButtonMenuItem(
        onClick = onClick,
        text = { Text(stringResource(label)) },
        icon = { Icon(painter = painterResource(icon), contentDescription = null) },
    )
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

/**
 * Moves the content up by [lift] from the bottom of its parent without giving it any space there. The content
 * is drawn and hit-tested outside the parent's bounds, so it can overlap the layout above the parent.
 */
private fun Modifier.liftedBy(lift: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints(maxWidth = constraints.maxWidth))
    val liftPx = lift.roundToPx()
    layout(0, 0) {
        placeable.placeRelative(x = 0, y = -(placeable.height + liftPx))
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
