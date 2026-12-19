package com.example.aichat.ui.main

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CameraSheetIdleScreenshot() {
    CameraSheetScreenshot(permissionGranted = true, flashOn = false, moreMenuExpanded = false, error = null)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun CameraSheetIdleLandscapeScreenshot() {
    CameraSheetScreenshot(permissionGranted = true, flashOn = false, moreMenuExpanded = false, error = null)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CameraSheetMoreMenuScreenshot() {
    CameraSheetScreenshot(permissionGranted = true, flashOn = false, moreMenuExpanded = true, error = null)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CameraSheetMoreMenuFlashOnScreenshot() {
    CameraSheetScreenshot(permissionGranted = true, flashOn = true, moreMenuExpanded = true, error = null)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CameraSheetMoreMenuFrontCameraScreenshot() {
    CameraSheetScreenshot(
        permissionGranted = true,
        flashOn = false,
        flashAvailable = false,
        moreMenuExpanded = true,
        error = null,
    )
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CameraSheetPermissionNeededScreenshot() {
    CameraSheetScreenshot(permissionGranted = false, flashOn = false, moreMenuExpanded = false, error = null)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CameraSheetCaptureErrorScreenshot() {
    CameraSheetScreenshot(
        permissionGranted = true,
        flashOn = false,
        moreMenuExpanded = false,
        error = CameraError.CaptureFailed,
    )
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CameraSheetUnavailableScreenshot() {
    CameraSheetScreenshot(
        permissionGranted = true,
        flashOn = false,
        moreMenuExpanded = false,
        error = CameraError.Unavailable,
    )
}

// The live preview needs a camera, so the screenshots show the controls over the empty viewfinder background.
@Composable
private fun CameraSheetScreenshot(
    permissionGranted: Boolean,
    flashOn: Boolean,
    moreMenuExpanded: Boolean,
    error: CameraError?,
    flashAvailable: Boolean = true,
) {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            CameraSheetContent(
                surfaceRequest = null,
                permissionGranted = permissionGranted,
                flashOn = flashOn,
                flashAvailable = flashAvailable,
                error = error,
                moreMenuExpanded = moreMenuExpanded,
                onMoreMenuExpandedChange = {},
                onBackClick = {},
                onShutterClick = {},
                onFlashClick = {},
                onSwitchClick = {},
                onAllowClick = {},
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
