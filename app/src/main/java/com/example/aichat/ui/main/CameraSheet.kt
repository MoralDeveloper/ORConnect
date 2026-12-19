package com.example.aichat.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.SurfaceRequest
import androidx.camera.viewfinder.core.ImplementationMode
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.FloatingActionButtonMenuScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.coroutines.launch

private val ControlButtonSize = 48.dp
private val ControlIconSize = 24.dp
private val ControlsHorizontalPadding = 24.dp
private val ControlsBottomPadding = 24.dp

// FloatingActionButtonMenu insets its button by 16dp at the bottom and the side. The menu's padding makes up the rest,
// so the more button is inset from the edges the same way as the bottom row's controls.
private val FabMenuButtonInset = 16.dp

// The sheet covers this share of the screen height. The preview fills the whole sheet, so the drag handle sits over it.
private const val CameraSheetHeightFraction = 0.63f

// The shutter is a white disc inside a translucent ring.
private val ShutterSize = 84.dp
private val ShutterRingWidth = 6.dp

/**
 * The height of the camera sheet for a screen that is [screenHeight] tall. The sheet reaches the bottom of the screen,
 * behind the navigation bar, so the preview fills the whole sheet.
 */
internal fun cameraSheetHeight(screenHeight: Dp): Dp = screenHeight * CameraSheetHeightFraction

/**
 * The camera sheet opened from the plus menu. It asks for the camera permission when it opens, then shows the live
 * camera with its controls. A taken photo is passed to [onPhotoTaken] and the sheet closes. [onDismissRequest] runs
 * when the sheet closes without a photo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraSheet(
    onPhotoTaken: (Uri) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val viewModel: CameraViewModel = viewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val surfaceRequest by viewModel.surfaceRequest.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val sheetHeight = cameraSheetHeight(LocalConfiguration.current.screenHeightDp.dp)
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    // Saved so that a rotation, which recreates the activity, does not ask for the permission again.
    var permissionRequested by rememberSaveable { mutableStateOf(false) }
    var moreMenuExpanded by rememberSaveable { mutableStateOf(false) }
    val requestPermission = rememberLauncherForActivityResult(RequestPermission()) { permissionGranted = it }

    LaunchedEffect(Unit) {
        if (!permissionGranted && !permissionRequested) {
            permissionRequested = true
            requestPermission.launch(Manifest.permission.CAMERA)
        }
    }
    // Binds again when the lens changes and once the permission is granted.
    LaunchedEffect(permissionGranted, uiState.lensFacing, lifecycleOwner) {
        if (permissionGranted) viewModel.bindCamera(lifecycleOwner)
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.unbindCamera() }
    }

    // Slides the sheet away before [then] runs, so the sheet closes with its animation.
    fun close(then: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
    }

    // No drag handle or insets: the content covers the whole sheet, down behind the navigation bar. The handle is
    // drawn over the preview by CameraSheetContent.
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        CameraSheetContent(
            surfaceRequest = if (permissionGranted) surfaceRequest else null,
            permissionGranted = permissionGranted,
            flashOn = uiState.flashOn,
            flashAvailable = uiState.flashAvailable,
            error = uiState.error,
            moreMenuExpanded = moreMenuExpanded,
            onMoreMenuExpandedChange = { moreMenuExpanded = it },
            onBackClick = { close(onDismissRequest) },
            onShutterClick = { viewModel.takePhoto { uri -> close { onPhotoTaken(uri) } } },
            onFlashClick = viewModel::toggleFlash,
            onSwitchClick = viewModel::switchCamera,
            onAllowClick = { requestPermission.launch(Manifest.permission.CAMERA) },
            modifier = Modifier.height(sheetHeight),
        )
    }
}

/**
 * The camera sheet's layout. It holds no state, so previews and screenshot tests can pin the permission, flash,
 * menu and error states. [surfaceRequest] is the live preview, and it is null when no camera is bound. The preview
 * fills the sheet, and the drag handle is drawn over it. [permissionGranted] false shows the permission prompt, which
 * calls [onAllowClick]. The back button, the shutter and the more button form the bottom row. The more button opens a
 * menu above it with the camera switch, and with the flash when [flashAvailable] is true. [moreMenuExpanded] and
 * [onMoreMenuExpandedChange] control that menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CameraSheetContent(
    surfaceRequest: SurfaceRequest?,
    permissionGranted: Boolean,
    flashOn: Boolean,
    flashAvailable: Boolean,
    error: CameraError?,
    moreMenuExpanded: Boolean,
    onMoreMenuExpandedChange: (Boolean) -> Unit,
    onBackClick: () -> Unit,
    onShutterClick: () -> Unit,
    onFlashClick: () -> Unit,
    onSwitchClick: () -> Unit,
    onAllowClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Back closes the menu first, before it closes the sheet.
    BackHandler(enabled = moreMenuExpanded) { onMoreMenuExpandedChange(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        if (surfaceRequest != null) {
            // EMBEDDED draws the preview in a TextureView, which the sheet clips. The default SurfaceView
            // ignores clipping and can extend past the sheet.
            CameraXViewfinder(
                surfaceRequest = surfaceRequest,
                modifier = Modifier.fillMaxSize(),
                implementationMode = ImplementationMode.EMBEDDED,
            )
        } else if (!permissionGranted) {
            PermissionPrompt(onAllowClick = onAllowClick, modifier = Modifier.align(Alignment.Center))
        }
        if (error != null) {
            CameraErrorMessage(error = error, modifier = Modifier.align(Alignment.Center))
        }
        BottomSheetDefaults.DragHandle(
            modifier = Modifier.align(Alignment.TopCenter),
            color = MaterialTheme.colorScheme.inverseSurface,
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(
                    start = ControlsHorizontalPadding,
                    end = ControlsHorizontalPadding,
                    bottom = ControlsBottomPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CameraControlButton(
                icon = R.drawable.ic_chevron_left,
                label = R.string.back,
                onClick = onBackClick,
            )
            ShutterButton(onClick = onShutterClick)
            // As wide as the back button, so the shutter stays centered. The more menu is laid over this space.
            Spacer(Modifier.size(ControlButtonSize))
        }
        CameraMoreMenu(
            expanded = moreMenuExpanded,
            flashOn = flashOn,
            flashAvailable = flashAvailable,
            onExpandedChange = onMoreMenuExpandedChange,
            onFlashClick = onFlashClick,
            onSwitchClick = onSwitchClick,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(
                    end = ControlsHorizontalPadding - FabMenuButtonInset,
                    // Centers the more button on the row's center line, where the back button and shutter sit.
                    bottom = ControlsBottomPadding + (ShutterSize - ControlButtonSize) / 2 - FabMenuButtonInset,
                ),
        )
    }
}

/**
 * The more button and the menu it opens above it, in the same style as the plus menu of the input bar. The menu
 * holds the camera switch and, when [flashAvailable] is true, the flash. Picking an item closes the menu.
 */
@Composable
private fun CameraMoreMenu(
    expanded: Boolean,
    flashOn: Boolean,
    flashAvailable: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onFlashClick: () -> Unit,
    onSwitchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val buttonColor = MaterialTheme.colorScheme.inverseSurface
    FloatingActionButtonMenu(
        expanded = expanded,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = onExpandedChange,
                containerColor = { buttonColor },
                containerSize = { ControlButtonSize },
                containerCornerRadius = { ControlButtonSize / 2 },
            ) {
                Icon(
                    painter = painterResource(if (expanded) R.drawable.ic_close else R.drawable.ic_more_horiz),
                    contentDescription = stringResource(R.string.more_options),
                    modifier = Modifier.size(ControlIconSize),
                    tint = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        },
        modifier = modifier,
        horizontalAlignment = Alignment.End,
    ) {
        if (flashAvailable) {
            CameraMenuItem(
                label = if (flashOn) R.string.flash_off else R.string.flash_on,
                icon = if (flashOn) R.drawable.ic_flash_on else R.drawable.ic_flash_off,
                onClick = {
                    onExpandedChange(false)
                    onFlashClick()
                },
            )
        }
        CameraMenuItem(
            label = R.string.switch_camera,
            icon = R.drawable.ic_cached,
            onClick = {
                onExpandedChange(false)
                onSwitchClick()
            },
        )
    }
}

/**
 * One icon-only item of the more menu. Choosing it runs [onClick]. The [label] is kept as the icon's content
 * description so screen readers still announce the action.
 */
@Composable
private fun FloatingActionButtonMenuScope.CameraMenuItem(
    @StringRes label: Int,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
) {
    FloatingActionButtonMenuItem(
        onClick = onClick,
        text = {},
        icon = { Icon(painter = painterResource(icon), contentDescription = stringResource(label)) },
        containerColor = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    )
}


/** Asks for the camera permission, shown in place of the preview until it is granted. */
@Composable
private fun PermissionPrompt(onAllowClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.camera_permission_needed),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        FilledTonalButton(onClick = onAllowClick) {
            Text(stringResource(R.string.allow_camera))
        }
    }
}

/** Shows a failed camera start or photo over the preview. */
@Composable
private fun CameraErrorMessage(error: CameraError, modifier: Modifier = Modifier) {
    val text = when (error) {
        CameraError.Unavailable -> R.string.camera_unavailable
        CameraError.CaptureFailed -> R.string.camera_capture_error
    }
    Surface(
        modifier = modifier.padding(24.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(16.dp),
        )
    }
}

/** A round icon button over the preview. Its colors are inverted, so it stays visible on a dark or light theme. */
@Composable
private fun CameraControlButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    onClick: () -> Unit,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.size(ControlButtonSize),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        ),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(label),
            modifier = Modifier.size(ControlIconSize),
        )
    }
}

/** The shutter: an inverse-surface disc inside a translucent ring, visible in light and dark themes. */
@Composable
private fun ShutterButton(onClick: () -> Unit) {
    val ringColor = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.5f)
    val label = stringResource(R.string.take_photo)
    Box(
        modifier = Modifier
            .size(ShutterSize)
            .border(ShutterRingWidth, ringColor, CircleShape)
            .padding(ShutterRingWidth)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.inverseSurface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
    )
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun CameraSheetPreview() {
    AIChatTheme {
        CameraSheetContent(
            surfaceRequest = null,
            permissionGranted = true,
            flashOn = false,
            flashAvailable = true,
            error = null,
            moreMenuExpanded = false,
            onMoreMenuExpandedChange = {},
            onBackClick = {},
            onShutterClick = {},
            onFlashClick = {},
            onSwitchClick = {},
            onAllowClick = {},
        )
    }
}
