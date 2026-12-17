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
    CameraSheetScreenshot(permissionGranted = true, flashOn = false, error = null)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun CameraSheetIdleLandscapeScreenshot() {
    CameraSheetScreenshot(permissionGranted = true, flashOn = false, error = null)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CameraSheetFlashOnScreenshot() {
    CameraSheetScreenshot(permissionGranted = true, flashOn = true, error = null)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CameraSheetPermissionNeededScreenshot() {
    CameraSheetScreenshot(permissionGranted = false, flashOn = false, error = null)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CameraSheetCaptureErrorScreenshot() {
    CameraSheetScreenshot(permissionGranted = true, flashOn = false, error = CameraError.CaptureFailed)
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun CameraSheetUnavailableScreenshot() {
    CameraSheetScreenshot(permissionGranted = true, flashOn = false, error = CameraError.Unavailable)
}

// The live preview needs a camera, so the screenshots show the controls over the empty viewfinder background.
@Composable
private fun CameraSheetScreenshot(permissionGranted: Boolean, flashOn: Boolean, error: CameraError?) {
    AIChatTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            CameraSheetContent(
                surfaceRequest = null,
                permissionGranted = permissionGranted,
                flashOn = flashOn,
                error = error,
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
