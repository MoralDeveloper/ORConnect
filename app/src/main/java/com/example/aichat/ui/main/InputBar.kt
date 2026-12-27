package com.example.aichat.ui.main

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.chat.PickedFile
import com.example.aichat.data.chat.SupportedFileMimeTypes
import com.example.aichat.data.chat.pickedFile
import com.example.aichat.ui.theme.AIChatTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val InputBarTestTag = "InputBar"

// The controls band is at least this tall. The bar grows past it when the text takes several lines.
private val InputBarMinHeight = 84.dp

// The text field grows to this many lines, then scrolls.
private const val InputBarMaxLines = 6

// Standard icon buttons keep a 48dp touch target. Plus-menu buttons shrink when the expanded bar is too narrow.
private val ActionButtonSize = 48.dp
private val VoiceButtonSize = 44.dp

// The controls are a 48dp row centered in the band, so each sits this far below the top of the band.
private val InputBarControlsInset = (InputBarMinHeight - ActionButtonSize) / 2

// The plus and microphone glyphs are drawn larger than the default 24dp icon.
private val ActionIconSize = 30.dp

// Space between the plus button and the text, and between the text and the trailing buttons.
private val LeadingTextGap = 12.dp
private val TrailingButtonGap = 6.dp

// Space between the icons of the plus menu, which replace the text field while the menu is open.
private val MenuIconGap = 8.dp
private val ToolbarContentStartPadding = 18.dp
private val ToolbarContentEndPadding = 20.dp

// The row of picked media sits above the controls. Each thumbnail is 150dp wide and 50dp tall. The row starts
// MediaRowTop below the top of the bar, and the first thumbnail starts under the plus glyph, which is inset by
// (ActionButtonSize - ActionIconSize) / 2 in its button.
private val MediaThumbnailWidth = 150.dp
private val MediaThumbnailHeight = 50.dp
private val MediaRowTop = 12.dp
private val MediaRowStart = 9.dp
private val MediaThumbnailGap = 8.dp
private val InputBarMediaHeight = MediaRowTop + MediaThumbnailHeight

internal val InputBarSideInset = 25.dp
internal val InputBarScreenEdgeInset = 8.dp
internal val MainContentHorizontalInset = 18.dp
internal val InputBarFocusedExpansion = (InputBarSideInset - InputBarScreenEdgeInset) * 2
internal val MainScreenInputBarExpansion = InputBarFocusedExpansion + MainContentHorizontalInset * 2

// The keyboard can settle a little below its full height after it opens. A drop smaller than this, measured from
// the highest height seen, is not a hide.
private val InputBarImeSettleTolerance = 24.dp

/**
 * The input bar at the bottom of the main screen: a Material 3 Expressive floating toolbar holding a plus
 * button, a text field with a placeholder, a voice input button, and a primary button. The primary button is
 * voice mode while the field is empty, and turns into a send button with an up arrow once text is typed. The
 * plus button turns the bar into a row of icons for attachment and chat options, in the vibrant toolbar colors.
 * The text field takes the width left between the buttons. Plus-menu buttons and icons shrink only when the expanded
 * bar cannot fit them. The text field grows with its lines up to [InputBarMaxLines], and the bar grows with it. Enter
 * inserts a line break.
 *
 * Tapping the bar focuses the text field, which widens the bar by [InputBarFocusedExpansion], leaving
 * [InputBarScreenEdgeInset] at each screen edge. Opening the plus menu uses the same maximum expansion. Hiding the
 * keyboard narrows the bar once it has dropped by more than the settle tolerance, and the focus is cleared once the
 * keyboard is gone. A bar with text stays wide. Tapping the bar while the keyboard hides reopens it.
 *
 * [onSend] runs when the send button is tapped. [sendEnabled] turns the send button off. While [streaming] is
 * true, the primary button turns into a red stop button that calls [onStop]. [onChatSettingsClick] runs when
 * "Server Tools" is picked from the plus menu. [onModelSettingsClick] runs when "Model Settings" is picked, and that
 * icon is listed only while [modelSelected] is true.
 *
 * Picking "Gallery" from the plus menu opens the system photo picker for any images and videos. Picking "Files"
 * opens the system document picker, which offers only the file types OpenRouter reads. The chosen items are passed
 * to [onMediaSelected], and [media] is shown above the text field: pictures and videos as thumbnails, and audio files
 * as cards with their names. Each item's remove button passes it to [onMediaRemove]. Nothing is passed to
 * [onMediaSelected] when the picker is cancelled.
 *
 * Picking "Camera" opens [CameraSheet]. A photo taken there is passed to [onMediaSelected] as well, and the sheet
 * closes.
 */
@Composable
fun InputBar(
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSend: () -> Unit = {},
    sendEnabled: Boolean = true,
    streaming: Boolean = false,
    onStop: () -> Unit = {},
    onChatSettingsClick: () -> Unit = {},
    modelSelected: Boolean = false,
    onModelSettingsClick: () -> Unit = {},
    media: List<Uri> = emptyList(),
    onMediaSelected: (List<Uri>) -> Unit = {},
    onMediaRemove: (Uri) -> Unit = {},
    imeInsets: WindowInsets = WindowInsets.ime,
    maxExpansion: Dp = InputBarFocusedExpansion,
) {
    val pickMedia = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) onMediaSelected(uris)
    }
    val pickFiles = rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onMediaSelected(uris)
    }

    val fieldState = rememberTextFieldState(initialText = text)
    val lastFieldText = remember { mutableStateOf(text) }
    val pendingInputEchoes = remember { mutableListOf<String>() }
    // Copies changes made outside the field, such as a reset from the ViewModel, into the field.
    LaunchedEffect(text) {
        val echoIndex = pendingInputEchoes.lastIndexOf(text)
        if (echoIndex >= 0) {
            repeat(echoIndex + 1) { pendingInputEchoes.removeAt(0) }
        } else {
            pendingInputEchoes.clear()
            lastFieldText.value = text
            if (fieldState.text.toString() != text) fieldState.edit { replace(0, length, text) }
        }
    }
    // Reports typing to the caller. The first emission is the initial text, so it is skipped.
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1)
            .collect {
                if (it != lastFieldText.value) {
                    lastFieldText.value = it
                    pendingInputEchoes += it
                    onTextChange(it)
                }
            }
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
    // Saved so that the plus menu stays open across a rotation.
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    val menuProgress by animateFloatAsState(
        targetValue = if (menuExpanded) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "input bar menu fade",
    )
    val menuSlideProgress by animateFloatAsState(
        targetValue = if (menuExpanded) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "input bar menu slide",
    )
    // Saved so that the camera sheet stays open across a rotation.
    var cameraOpen by rememberSaveable { mutableStateOf(false) }
    val expansion by animateDpAsState(
        // Text keeps the bar wide, even after the keyboard hides.
        targetValue = if (menuExpanded || text.isNotEmpty() || (focused && !collapsing)) {
            maxExpansion
        } else {
            0.dp
        },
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
        streaming = streaming,
        onStop = onStop,
        expansion = expansion,
        menuExpanded = menuExpanded,
        menuProgress = menuProgress,
        menuSlideProgress = menuSlideProgress,
        onMenuExpandedChange = { menuExpanded = it },
        onChatSettingsClick = onChatSettingsClick,
        modelSelected = modelSelected,
        onModelSettingsClick = onModelSettingsClick,
        onGalleryClick = { pickMedia.launch(PickVisualMediaRequest(ImageAndVideo)) },
        onFilesClick = { pickFiles.launch(SupportedFileMimeTypes.toTypedArray()) },
        onCameraClick = { cameraOpen = true },
        media = media,
        onMediaRemove = onMediaRemove,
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
    if (cameraOpen) {
        CameraSheet(
            onPhotoTaken = { uri ->
                cameraOpen = false
                onMediaSelected(listOf(uri))
            },
            onDismissRequest = { cameraOpen = false },
        )
    }
}

/**
 * The input bar's layout at a given [expansion] and menu state. It holds no state, so previews and screenshot
 * tests can pin the width, the media and the menu. [media] is shown as thumbnails above the text field.
 * [fieldModifier] is applied to the text field, [onMenuExpandedChange] is called by the plus button, and
 * [onBarClick] runs when the bar is tapped. While [menuExpanded] is true the bar uses the vibrant toolbar colors,
 * and its row shows the menu icons in place of the text field. [onChatSettingsClick] runs when the chat settings
 * icon is picked, [onGalleryClick] runs when the gallery icon is picked, [onFilesClick] runs when the files icon is
 * picked, and [onCameraClick] runs when the camera icon is picked. [modelSelected] lists the model settings icon,
 * which calls [onModelSettingsClick]. [showSend]
 * swaps the primary button from voice mode to send, which calls [onSend] when [sendEnabled] is true. [streaming]
 * swaps it to a red stop button instead, which calls [onStop].
 */
@Composable
internal fun InputBarContent(
    fieldState: TextFieldState,
    showPlaceholder: Boolean,
    expansion: Dp,
    menuExpanded: Boolean,
    menuProgress: Float = if (menuExpanded) 1f else 0f,
    menuSlideProgress: Float = menuProgress,
    onMenuExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    media: List<Uri> = emptyList(),
    onMediaRemove: (Uri) -> Unit = {},
    onBarClick: () -> Unit = {},
    onChatSettingsClick: () -> Unit = {},
    modelSelected: Boolean = false,
    onModelSettingsClick: () -> Unit = {},
    onGalleryClick: () -> Unit = {},
    onFilesClick: () -> Unit = {},
    onCameraClick: () -> Unit = {},
    showSend: Boolean = false,
    sendEnabled: Boolean = true,
    onSend: () -> Unit = {},
    streaming: Boolean = false,
    onStop: () -> Unit = {},
) {
    val barInteractionSource = remember { MutableInteractionSource() }
    // The thumbnail row grows in above the controls when media is picked, and shrinks away when it is empty.
    val mediaHeight by animateDpAsState(
        targetValue = if (media.isEmpty()) 0.dp else InputBarMediaHeight,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "input bar media height",
    )
    val density = LocalDensity.current
    // The text scrolls inside this state once it reaches InputBarMaxLines, and the caret is kept in view.
    val fieldScrollState = rememberScrollState()
    val caretRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val fieldMaxHeight = with(density) { MaterialTheme.typography.titleLarge.lineHeight.toDp() } * InputBarMaxLines
    // The vibrant colors mark the bar while the plus menu is open. The menu's icons take the toolbar's content color.
    val toolbarColors = if (menuExpanded) {
        FloatingToolbarDefaults.vibrantFloatingToolbarColors()
    } else {
        FloatingToolbarDefaults.standardFloatingToolbarColors()
    }
    val toolbarContentColor = if (menuExpanded) {
        toolbarColors.toolbarContentColor
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val outerWidthModifier = Modifier.fillMaxWidth().expandedWidth(expansion)
    Box(
        modifier = modifier.then(outerWidthModifier),
    ) {
        HorizontalFloatingToolbar(
            expanded = true,
            colors = toolbarColors,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .heightIn(min = InputBarMinHeight + mediaHeight)
                .testTag(InputBarTestTag)
                .clickable(
                    interactionSource = barInteractionSource,
                    indication = null,
                    // While the menu is open the field is not composed, so a tap on the bar closes the menu instead.
                    onClick = { if (menuExpanded) onMenuExpandedChange(false) else onBarClick() },
                ),
            contentPadding = PaddingValues(
                start = ToolbarContentStartPadding,
                end = ToolbarContentEndPadding,
            ),
            shape = MaterialTheme.shapes.extraExtraLarge,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Box(modifier = Modifier.fillMaxWidth().height(mediaHeight).clipToBounds()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().height(InputBarMediaHeight),
                        contentPadding = PaddingValues(start = MediaRowStart, top = MediaRowTop),
                        horizontalArrangement = Arrangement.spacedBy(MediaThumbnailGap),
                    ) {
                        items(media, key = { it }) { uri ->
                            PickedMediaItem(uri = uri, onRemove = { onMediaRemove(uri) })
                        }
                    }
                }
                // Bottom-aligned, so the controls stay beside the last line as the text grows. The 44dp send button
                // is padded up by the difference, so it sits 2dp above the center line of the other controls.
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = InputBarControlsInset),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    // A plain toggle with no container or shadow, so the plus is only an icon. It turns into a close
                    // sign while the menu is open.
                    IconToggleButton(
                        checked = menuExpanded,
                        onCheckedChange = onMenuExpandedChange,
                        modifier = Modifier.size(ActionButtonSize),
                        colors = IconButtonDefaults.iconToggleButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = toolbarContentColor,
                            checkedContainerColor = Color.Transparent,
                            checkedContentColor = toolbarContentColor,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(if (menuExpanded) R.drawable.ic_close else R.drawable.ic_add),
                            contentDescription = stringResource(R.string.add),
                            modifier = Modifier.size(ActionIconSize),
                        )
                    }
                    BoxWithConstraints(
                        modifier = Modifier.weight(1f).clipToBounds(),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        val menuScale = inputBarMenuScale(maxWidth, modelSelected)
                        if (menuExpanded || menuSlideProgress > 0f) {
                            InputBarMenuIcons(
                                modelSelected = modelSelected,
                                contentColor = toolbarContentColor,
                                scale = menuScale,
                                // Only the menu's own target state takes input, so a fading layer cannot be tapped.
                                enabled = menuExpanded,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuSlide(menuSlideProgress)
                                    .alpha(menuProgress),
                                onMenuExpandedChange = onMenuExpandedChange,
                                onCameraClick = onCameraClick,
                                onGalleryClick = onGalleryClick,
                                onFilesClick = onFilesClick,
                                onChatSettingsClick = onChatSettingsClick,
                                onModelSettingsClick = onModelSettingsClick,
                            )
                        }
                        if (!menuExpanded || menuSlideProgress < 1f) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuSlide(menuSlideProgress + 1f)
                                    .alpha(1f - menuProgress),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Spacer(Modifier.width(LeadingTextGap))
                                // The field is not limited to lines itself. This box holds up to InputBarMaxLines and
                                // scrolls the field, so the caret is brought into view from each new layout. The
                                // field's own scroll follows the caret one edit late, which hid the newest line.
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(max = fieldMaxHeight)
                                        .verticalScroll(fieldScrollState),
                                ) {
                                    BasicTextField(
                                        state = fieldState,
                                        // Enter inserts a line break, and the keyboard shows a return key for it.
                                        lineLimits = TextFieldLineLimits.MultiLine(),
                                        enabled = !menuExpanded,
                                        textStyle = MaterialTheme.typography.titleLarge.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        onTextLayout = { getLayout ->
                                            scope.launch {
                                                val layout = getLayout() ?: return@launch
                                                val caret = fieldState.selection.end.coerceIn(
                                                    0,
                                                    layout.layoutInput.text.length,
                                                )
                                                caretRequester.bringIntoView(layout.getCursorRect(caret))
                                            }
                                        },
                                        // At least the height of the icon buttons, so one line is centered on the same
                                        // line as the icons.
                                        modifier = fieldModifier
                                            .fillMaxWidth()
                                            .heightIn(min = ActionButtonSize)
                                            .bringIntoViewRequester(caretRequester),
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
                                }
                                IconButton(
                                    onClick = {},
                                    enabled = !menuExpanded,
                                    modifier = Modifier.size(ActionButtonSize),
                                    colors = IconButtonDefaults.iconButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                    ),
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
                                    // Stop is reachable while a reply streams in, whatever the field holds.
                                    onClick = {
                                        if (streaming) onStop() else if (showSend) onSend()
                                    },
                                    enabled = !menuExpanded && (streaming || !showSend || sendEnabled),
                                    modifier = Modifier
                                        .padding(bottom = ActionButtonSize - VoiceButtonSize)
                                        .size(VoiceButtonSize),
                                    colors = if (streaming) {
                                        IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError,
                                        )
                                    } else {
                                        IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        )
                                    },
                                ) {
                                    when {
                                        streaming -> Icon(
                                            painter = painterResource(R.drawable.ic_stop),
                                            contentDescription = stringResource(R.string.stop),
                                        )
                                        showSend -> Icon(
                                            painter = painterResource(R.drawable.ic_arrow_upward),
                                            contentDescription = stringResource(R.string.send),
                                        )
                                        else -> Icon(
                                            painter = painterResource(R.drawable.ic_voice_selection),
                                            contentDescription = stringResource(R.string.voice_mode),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The plus menu's actions as icons in a row, in place of the text field. Each icon is named only for screen
 * readers, so no text sits beside it. The buttons and icons shrink when the row is too narrow.
 */
@Composable
private fun InputBarMenuIcons(
    modelSelected: Boolean,
    contentColor: Color,
    scale: Float,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onMenuExpandedChange: (Boolean) -> Unit,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onFilesClick: () -> Unit,
    onChatSettingsClick: () -> Unit,
    onModelSettingsClick: () -> Unit,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(MenuIconGap * scale),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InputBarMenuIcon(
            R.string.camera,
            R.drawable.ic_photo_camera,
            contentColor,
            enabled,
            scale,
        ) {
            onMenuExpandedChange(false)
            onCameraClick()
        }
        InputBarMenuIcon(
            R.string.gallery,
            R.drawable.ic_image,
            contentColor,
            enabled,
            scale,
        ) {
            onMenuExpandedChange(false)
            onGalleryClick()
        }
        InputBarMenuIcon(
            R.string.files,
            R.drawable.ic_folder,
            contentColor,
            enabled,
            scale,
        ) {
            onMenuExpandedChange(false)
            onFilesClick()
        }
        InputBarMenuIcon(
            R.string.chat_settings,
            R.drawable.ic_settings,
            contentColor,
            enabled,
            scale,
        ) {
            onMenuExpandedChange(false)
            onChatSettingsClick()
        }
        if (modelSelected) {
            InputBarMenuIcon(
                R.string.model_settings,
                R.drawable.ic_tune,
                contentColor,
                enabled,
                scale,
            ) {
                onMenuExpandedChange(false)
                onModelSettingsClick()
            }
        }
    }
}

/** One icon-only action of the plus menu. [label] names the icon for screen readers and is not drawn. */
@Composable
private fun InputBarMenuIcon(
    @StringRes label: Int,
    @DrawableRes icon: Int,
    contentColor: Color,
    enabled: Boolean,
    scale: Float,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(ActionButtonSize * scale),
        colors = IconButtonDefaults.iconButtonColors(contentColor = contentColor),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(label),
            modifier = Modifier.size(ActionIconSize * scale),
        )
    }
}

/**
 * A picked item in the input bar. An audio file or a document is shown as a [FileCard] with its name, and a picture or
 * video as a [MediaThumbnail]. The kind is read from the item, so a thumbnail is shown until a file is recognized.
 */
@Composable
private fun PickedMediaItem(uri: Uri, onRemove: () -> Unit) {
    val context = LocalContext.current
    val file by produceState<PickedFile?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { context.contentResolver.pickedFile(uri) }
    }
    val picked = file
    if (picked == null) {
        MediaThumbnail(
            uri = uri,
            onRemove = onRemove,
            modifier = Modifier.size(MediaThumbnailWidth, MediaThumbnailHeight),
        )
    } else {
        FileCard(name = picked.name, isAudio = picked.isAudio, onRemove = onRemove)
    }
}

internal fun inputBarMenuScale(availableWidth: Dp, modelSelected: Boolean): Float {
    val iconCount = if (modelSelected) 5 else 4
    val fullWidth = ActionButtonSize * iconCount + MenuIconGap * (iconCount - 1)
    return (availableWidth / fullWidth).coerceIn(0f, 1f)
}

private fun Modifier.menuSlide(progress: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) {
        placeable.placeWithLayer(
            x = ((progress - 1f) * placeable.width).roundToInt(),
            y = 0,
        )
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
