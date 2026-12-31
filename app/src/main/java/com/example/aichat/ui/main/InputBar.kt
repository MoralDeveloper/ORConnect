package com.example.aichat.ui.main

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
internal const val UseSendIconForEmptyInput = true
private const val EmptyInputButtonAlpha = 0.5f

// The controls band is at least this tall. The bar grows past it when the text takes several lines.
private val InputBarMinHeight = 84.dp

// The text field grows to this many lines, then scrolls.
private const val InputBarMaxLines = 6

// Icon buttons keep a 48dp touch target. The voice button is a little smaller, like the reference.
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

// The plus menu may widen the bar up to this far from each screen edge. Its buttons shrink to fit inside that.
private val InputBarMenuScreenMargin = 8.dp

// The row of picked media sits above the controls. Each thumbnail is 150dp wide and 50dp tall. The row starts
// MediaRowTop below the top of the bar, and the first thumbnail starts under the plus glyph, which is inset by
// (ActionButtonSize - ActionIconSize) / 2 in its button.
private val MediaThumbnailWidth = 150.dp
private val MediaThumbnailHeight = 50.dp
private val MediaRowTop = 12.dp
private val MediaRowStart = 9.dp
private val MediaThumbnailGap = 8.dp
private val InputBarMediaHeight = MediaRowTop + MediaThumbnailHeight

// The bar grows by this much in total while the text field has focus: half on each side, kept centered.
internal val InputBarFocusedExpansion = 64.dp

// The keyboard can settle a little below its full height after it opens. A drop smaller than this, measured from
// the highest height seen, is not a hide.
private val InputBarImeSettleTolerance = 24.dp

/**
 * The input bar at the bottom of the main screen: a Material 3 Expressive floating toolbar holding a plus
 * button, a text field with a placeholder, a voice input button, and a primary button. [UseSendIconForEmptyInput]
 * chooses a translucent send button or voice mode while the field is empty; typed text shows the send button. The
 * plus button turns the bar into a row of icons for attachment and chat options, in the vibrant toolbar colors.
 * The text field takes the width left between the buttons, so the buttons keep their size on every window size.
 * The text field grows with its lines up to [InputBarMaxLines], and the bar grows with it. Enter inserts a line
 * break.
 *
 * Tapping the bar focuses the text field, which widens the bar by [InputBarFocusedExpansion]. Hiding the
 * keyboard narrows the bar once it has dropped by more than the settle tolerance, and the focus is cleared
 * once the keyboard is gone. A bar with text stays wide. Tapping the bar while the keyboard hides reopens it.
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
    sendAvailable: Boolean = false,
    streaming: Boolean = false,
    onStop: () -> Unit = {},
    onChatSettingsClick: () -> Unit = {},
    modelSelected: Boolean = false,
    onModelSettingsClick: () -> Unit = {},
    media: List<Uri> = emptyList(),
    onMediaSelected: (List<Uri>) -> Unit = {},
    onMediaRemove: (Uri) -> Unit = {},
    voiceInputState: VoiceInputUiState = VoiceInputUiState(),
    onStartRecording: () -> Unit = {},
    onStopRecording: () -> Unit = {},
    onMicrophonePermissionDenied: () -> Unit = {},
    imeInsets: WindowInsets = WindowInsets.ime,
) {
    val context = LocalContext.current
    var microphoneRationaleOpen by rememberSaveable { mutableStateOf(false) }
    var microphoneSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var microphoneDeniedOnce by rememberSaveable { mutableStateOf(false) }
    val requestMicrophone = rememberLauncherForActivityResult(RequestMultiplePermissions()) { grants ->
        when {
            grants[Manifest.permission.RECORD_AUDIO] == true -> {
                microphoneDeniedOnce = false
                onStartRecording()
            }
            grants.isEmpty() -> Unit
            else -> {
                val showRationale = context is Activity &&
                    ActivityCompat.shouldShowRequestPermissionRationale(
                        context,
                        Manifest.permission.RECORD_AUDIO,
                    )
                if (microphoneDeniedOnce && !showRationale) {
                    microphoneSettingsOpen = true
                } else {
                    microphoneDeniedOnce = true
                    onMicrophonePermissionDenied()
                }
            }
        }
    }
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
        targetValue = if (
            text.isNotEmpty() || sendAvailable || voiceInputState.status != VoiceInputStatus.Idle ||
                (focused && !collapsing)
        ) {
            InputBarFocusedExpansion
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
    LaunchedEffect(voiceInputState.status) {
        if (voiceInputState.status != VoiceInputStatus.Idle) {
            menuExpanded = false
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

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
        Unit
    }
    val currentReopenKeyboard by rememberUpdatedState(reopenKeyboard)

    InputBarContent(
        fieldState = fieldState,
        showPlaceholder = text.isEmpty(),
        showSend = text.isNotBlank() || sendAvailable,
        sendEnabled = sendEnabled,
        onSend = onSend,
        streaming = streaming,
        onStop = onStop,
        voiceInputState = voiceInputState,
        onVoiceInputClick = {
            when (voiceInputState.status) {
                VoiceInputStatus.Idle -> {
                    val activity = context as? Activity
                    when {
                        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED -> {
                            microphoneDeniedOnce = false
                            onStartRecording()
                        }
                        activity != null && ActivityCompat.shouldShowRequestPermissionRationale(
                            activity,
                            Manifest.permission.RECORD_AUDIO,
                        ) -> microphoneRationaleOpen = true
                        else -> requestMicrophone.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                    }
                }
                VoiceInputStatus.Starting, VoiceInputStatus.Recording -> onStopRecording()
                VoiceInputStatus.Transcribing -> Unit
            }
        },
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
                        if (event.type == PointerEventType.Press && keyboardHiding()) {
                            currentReopenKeyboard()
                        }
                    }
                }
            },
        onBarClick = {
            if (voiceInputState.status == VoiceInputStatus.Idle) {
                currentReopenKeyboard()
            }
        },
    )
    if (microphoneRationaleOpen) {
        AlertDialog(
            onDismissRequest = { microphoneRationaleOpen = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        microphoneRationaleOpen = false
                        requestMicrophone.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                    },
                ) {
                    Text(stringResource(R.string.continue_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { microphoneRationaleOpen = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            text = { Text(stringResource(R.string.microphone_permission_rationale)) },
        )
    }
    if (microphoneSettingsOpen) {
        AlertDialog(
            onDismissRequest = { microphoneSettingsOpen = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        microphoneSettingsOpen = false
                        val activity = context as? Activity
                        if (activity != null) {
                            activity.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                        }
                    },
                ) {
                    Text(stringResource(R.string.open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { microphoneSettingsOpen = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            text = { Text(stringResource(R.string.microphone_permission_settings)) },
        )
    }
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
 * which calls [onModelSettingsClick]. [showSend] shows the send button, which calls [onSend] when [sendEnabled] is
 * true, and [useSendIconForEmptyInput] chooses its empty-field icon. [streaming] swaps it to a red stop button
 * instead, which calls [onStop].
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
    useSendIconForEmptyInput: Boolean = UseSendIconForEmptyInput,
    sendEnabled: Boolean = true,
    onSend: () -> Unit = {},
    streaming: Boolean = false,
    onStop: () -> Unit = {},
    voiceInputState: VoiceInputUiState = VoiceInputUiState(),
    onVoiceInputClick: () -> Unit = {},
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
    // The plus menu's buttons take the window width less the screen margins. They shrink when the full row is wider.
    val containerWidth = LocalWindowInfo.current.containerSize.width
    val menu = inputBarMenuSize(
        modelSelected = modelSelected,
        availableWidth = if (containerWidth > 0) {
            with(density) { containerWidth.toDp() } - InputBarMenuScreenMargin * 2
        } else {
            Dp.Infinity
        },
    )
    val plusSize by animateDpAsState(
        targetValue = if (menuExpanded) menu.buttonSize else ActionButtonSize,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "input bar plus size",
    )
    // The text controls are measured while the menu is closed. While the menu moves, the controls animate between
    // that height and the menu's button height, so the bar's height moves with its width.
    var textControlsHeight by remember { mutableStateOf(ActionButtonSize) }
    val controlsHeight by animateDpAsState(
        targetValue = if (menuExpanded) menu.buttonSize else textControlsHeight,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "input bar controls height",
    )
    val menuMoving = menuSlideProgress > 0f && menuSlideProgress < 1f
    Box(
        modifier = modifier.fillMaxWidth().barWidth(
            extra = expansion,
            menuWidth = menu.width,
            progress = menuSlideProgress,
        ),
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
                        enabled = voiceInputState.status == VoiceInputStatus.Idle,
                        modifier = Modifier.size(plusSize),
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
                            modifier = Modifier.size(plusSize * (ActionIconSize / ActionButtonSize)),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clipToBounds()
                            .then(if (menuMoving) Modifier.height(controlsHeight) else Modifier)
                            .onSizeChanged {
                                if (menuSlideProgress == 0f) textControlsHeight = with(density) { it.height.toDp() }
                            },
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        if (menuExpanded || menuSlideProgress > 0f) {
                            InputBarMenuIcons(
                                modelSelected = modelSelected,
                                menu = menu,
                                contentColor = toolbarContentColor,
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
                                when (voiceInputState.status) {
                                    VoiceInputStatus.Idle -> {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(max = fieldMaxHeight)
                                                .verticalScroll(fieldScrollState),
                                        ) {
                                            BasicTextField(
                                                state = fieldState,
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
                                    }
                                    VoiceInputStatus.Starting, VoiceInputStatus.Recording -> {
                                        val description = stringResource(R.string.recording_audio)
                                        Waveform(
                                            samples = voiceInputState.samples,
                                            sampleCount = voiceInputState.sampleCount,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(ActionButtonSize)
                                                .semantics { contentDescription = description },
                                        )
                                    }
                                    VoiceInputStatus.Transcribing -> {
                                        val description = stringResource(R.string.transcribing_audio)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(ActionButtonSize),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .semantics { contentDescription = description },
                                            )
                                        }
                                    }
                                }
                                val recording = voiceInputState.status == VoiceInputStatus.Starting ||
                                    voiceInputState.status == VoiceInputStatus.Recording
                                IconButton(
                                    onClick = onVoiceInputClick,
                                    enabled = !menuExpanded && (recording ||
                                        (!streaming && voiceInputState.status == VoiceInputStatus.Idle)),
                                    modifier = Modifier.size(ActionButtonSize),
                                    colors = IconButtonDefaults.iconButtonColors(
                                        contentColor = if (recording) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    ),
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (recording) R.drawable.ic_stop else R.drawable.ic_mic,
                                        ),
                                        contentDescription = stringResource(
                                            if (recording) R.string.stop_recording else R.string.voice_input,
                                        ),
                                        modifier = Modifier.size(ActionIconSize),
                                    )
                                }
                                Spacer(Modifier.width(TrailingButtonGap))
                                val primaryButtonAlpha = if (
                                    !streaming && !showSend && useSendIconForEmptyInput
                                ) {
                                    EmptyInputButtonAlpha
                                } else {
                                    1f
                                }
                                FilledIconButton(
                                    // The empty-field action does nothing yet. Send is only reachable once there is text.
                                    // Stop is reachable while a reply streams in, whatever the field holds.
                                    onClick = {
                                        if (voiceInputState.status == VoiceInputStatus.Idle) {
                                            if (streaming) onStop() else if (showSend) onSend()
                                        }
                                    },
                                    enabled = !menuExpanded &&
                                        voiceInputState.status == VoiceInputStatus.Idle &&
                                        (streaming || !showSend || sendEnabled),
                                    modifier = Modifier
                                        .padding(bottom = ActionButtonSize - VoiceButtonSize)
                                        .size(VoiceButtonSize)
                                        .alpha(primaryButtonAlpha),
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
                                            painter = painterResource(
                                                if (useSendIconForEmptyInput) {
                                                    R.drawable.ic_arrow_upward
                                                } else {
                                                    R.drawable.ic_voice_selection
                                                },
                                            ),
                                            contentDescription = stringResource(
                                                if (useSendIconForEmptyInput) R.string.send else R.string.voice_mode,
                                            ),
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
 * readers, so no text sits beside it. The buttons are sized by [menu], so they fit the bar on a narrow window.
 */
@Composable
private fun InputBarMenuIcons(
    modelSelected: Boolean,
    menu: InputBarMenuSize,
    contentColor: Color,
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
        horizontalArrangement = Arrangement.spacedBy(MenuIconGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InputBarMenuIcon(R.string.camera, R.drawable.ic_photo_camera, menu, contentColor, enabled) {
            onMenuExpandedChange(false)
            onCameraClick()
        }
        InputBarMenuIcon(R.string.gallery, R.drawable.ic_image, menu, contentColor, enabled) {
            onMenuExpandedChange(false)
            onGalleryClick()
        }
        InputBarMenuIcon(R.string.files, R.drawable.ic_folder, menu, contentColor, enabled) {
            onMenuExpandedChange(false)
            onFilesClick()
        }
        InputBarMenuIcon(R.string.chat_settings, R.drawable.ic_settings, menu, contentColor, enabled) {
            onMenuExpandedChange(false)
            onChatSettingsClick()
        }
        if (modelSelected) {
            InputBarMenuIcon(R.string.model_settings, R.drawable.ic_tune, menu, contentColor, enabled) {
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
    menu: InputBarMenuSize,
    contentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(menu.buttonSize),
        colors = IconButtonDefaults.iconButtonColors(contentColor = contentColor),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(label),
            modifier = Modifier.size(menu.iconSize),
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

/** The plus menu's size. [width] is the bar's width while the menu is open, and [buttonSize] sizes its buttons. */
internal class InputBarMenuSize(val width: Dp, val buttonSize: Dp) {
    /** The icon keeps the same proportion to its button as the default sizes do. */
    val iconSize: Dp get() = buttonSize * (ActionIconSize / ActionButtonSize)
}

/**
 * The plus menu's size inside [availableWidth]. The buttons keep their full size when the row fits. Otherwise the
 * buttons, and their icons with them, shrink until the row fills [availableWidth]. The plus button counts as a button,
 * and the paddings and gaps keep their size.
 */
internal fun inputBarMenuSize(modelSelected: Boolean, availableWidth: Dp): InputBarMenuSize {
    val iconCount = if (modelSelected) 5 else 4
    val buttonCount = iconCount + 1
    val fixedWidth = ToolbarContentStartPadding + ToolbarContentEndPadding + MenuIconGap * (iconCount - 1)
    val fullWidth = fixedWidth + ActionButtonSize * buttonCount
    if (fullWidth <= availableWidth) return InputBarMenuSize(width = fullWidth, buttonSize = ActionButtonSize)
    val buttonSize = ((availableWidth - fixedWidth) / buttonCount).coerceAtLeast(0.dp)
    return InputBarMenuSize(width = availableWidth, buttonSize = buttonSize)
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
 * Sizes the content to the idle bar widened by [extra], and to [menuWidth] while the plus menu is open. [progress]
 * moves between the two, so the width animates with the menu. The content is centered on the parent and may extend
 * past its bounds, and the parent keeps the width it was given.
 */
private fun Modifier.barWidth(extra: Dp, menuWidth: Dp, progress: Float): Modifier = layout { measurable, constraints ->
    val parentWidth = constraints.maxWidth
    val idleWidth = parentWidth + extra.roundToPx()
    val fraction = progress.coerceIn(0f, 1f)
    val width = (idleWidth + (menuWidth.roundToPx() - idleWidth) * fraction).roundToInt().coerceAtLeast(0)
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(parentWidth, placeable.height) {
        placeable.placeRelative(x = (parentWidth - width) / 2, y = 0)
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
