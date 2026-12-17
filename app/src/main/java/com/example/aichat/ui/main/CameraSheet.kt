package com.example.aichat.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.SurfaceRequest
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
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
private val ControlsGap = 12.dp
private val ControlsHorizontalPadding = 24.dp
private val ControlsBottomPadding = 24.dp

// The shutter is a white disc inside a translucent ring.
private val ShutterSize = 84.dp
private val ShutterRingWidth = 6.dp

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
    val requestPermission = rememberLauncherForActivityResult(RequestPermission()) { permissionGranted = it }

    LaunchedEffect(Unit) {
        if (!permissionGranted) requestPermission.launch(Manifest.permission.CAMERA)
    }
    // Binds again when the lens changes, and once the permission is granted.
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

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
    ) {
        CameraSheetContent(
            surfaceRequest = if (permissionGranted) surfaceRequest else null,
            permissionGranted = permissionGranted,
            flashOn = uiState.flashOn,
            error = uiState.error,
            onBackClick = { close(onDismissRequest) },
            onShutterClick = { viewModel.takePhoto { uri -> close { onPhotoTaken(uri) } } },
            onFlashClick = viewModel::toggleFlash,
            onSwitchClick = viewModel::switchCamera,
            onAllowClick = { requestPermission.launch(Manifest.permission.CAMERA) },
            modifier = Modifier.fillMaxHeight(),
        )
    }
}

/**
 * The camera sheet's layout. It holds no state, so previews and screenshot tests can pin the permission, flash and
 * error states. [surfaceRequest] is the live preview, and it is null when no camera is bound. [permissionGranted]
 * false shows the permission prompt, which calls [onAllowClick]. The flash and camera switch sit above the bottom row,
 * with the back button, the shutter, and the more button in that row.
 */
@Composable
internal fun CameraSheetContent(
    surfaceRequest: SurfaceRequest?,
    permissionGranted: Boolean,
    flashOn: Boolean,
    error: CameraError?,
    onBackClick: () -> Unit,
    onShutterClick: () -> Unit,
    onFlashClick: () -> Unit,
    onSwitchClick: () -> Unit,
    onAllowClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        if (surfaceRequest != null) {
            CameraXViewfinder(surfaceRequest = surfaceRequest, modifier = Modifier.fillMaxSize())
        } else if (!permissionGranted) {
            PermissionPrompt(onAllowClick = onAllowClick, modifier = Modifier.align(Alignment.Center))
        }
        if (error != null) {
            CameraErrorMessage(error = error, modifier = Modifier.align(Alignment.Center))
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(
                    start = ControlsHorizontalPadding,
                    end = ControlsHorizontalPadding,
                    bottom = ControlsBottomPadding,
                ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(ControlsGap),
            ) {
                CameraControlButton(
                    icon = if (flashOn) R.drawable.ic_flash_on else R.drawable.ic_flash_off,
                    label = if (flashOn) R.string.flash_off else R.string.flash_on,
                    onClick = onFlashClick,
                )
                CameraControlButton(
                    icon = R.drawable.ic_cached,
                    label = R.string.switch_camera,
                    onClick = onSwitchClick,
                )
            }
            Spacer(Modifier.height(ControlsGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CameraControlButton(
                    icon = R.drawable.ic_chevron_left,
                    label = R.string.back,
                    onClick = onBackClick,
                )
                ShutterButton(onClick = onShutterClick)
                // Nothing is wired to this button yet, so it is shown disabled.
                CameraControlButton(
                    icon = R.drawable.ic_more_horiz,
                    label = R.string.more_options,
                    onClick = {},
                    enabled = false,
                )
            }
        }
    }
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
    enabled: Boolean = true,
) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(ControlButtonSize),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            disabledContainerColor = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.38f),
            disabledContentColor = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.38f),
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
            error = null,
            onBackClick = {},
            onShutterClick = {},
            onFlashClick = {},
            onSwitchClick = {},
            onAllowClick = {},
        )
    }
}
