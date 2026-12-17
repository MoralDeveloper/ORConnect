package com.example.aichat.ui.main

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class CameraSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun shutterCallsOnShutterClick() {
        var shutters = 0
        showCameraSheet(onShutterClick = { shutters++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.take_photo)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, shutters)
    }

    @Test
    fun flashButtonCallsOnFlashClick() {
        var flashClicks = 0
        showCameraSheet(onFlashClick = { flashClicks++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.flash_on)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, flashClicks)
    }

    @Test
    fun switchButtonCallsOnSwitchClick() {
        var switches = 0
        showCameraSheet(onSwitchClick = { switches++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.switch_camera)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, switches)
    }

    @Test
    fun backButtonCallsOnBackClick() {
        var backs = 0
        showCameraSheet(onBackClick = { backs++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, backs)
    }

    @Test
    fun flashButtonOffersTurningTheFlashOffWhileItIsOn() {
        showCameraSheet(flashOn = true)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.flash_off)).assertIsDisplayed()
    }

    @Test
    fun moreButtonIsDisabled() {
        showCameraSheet()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.more_options)).assertIsNotEnabled()
    }

    @Test
    fun withoutPermissionTheAllowButtonRequestsIt() {
        var allows = 0
        showCameraSheet(permissionGranted = false, onAllowClick = { allows++ })

        composeTestRule.onNodeWithText(context.getString(R.string.camera_permission_needed)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.allow_camera)).performTouchInput { click() }
        composeTestRule.waitForIdle()

        assertEquals(1, allows)
    }

    @Test
    fun aFailedPhotoShowsAnError() {
        showCameraSheet(error = CameraError.CaptureFailed)

        composeTestRule.onNodeWithText(context.getString(R.string.camera_capture_error)).assertIsDisplayed()
    }

    @Test
    fun anUnavailableCameraShowsAnError() {
        showCameraSheet(error = CameraError.Unavailable)

        composeTestRule.onNodeWithText(context.getString(R.string.camera_unavailable)).assertIsDisplayed()
    }

    private fun showCameraSheet(
        permissionGranted: Boolean = true,
        flashOn: Boolean = false,
        error: CameraError? = null,
        onBackClick: () -> Unit = {},
        onShutterClick: () -> Unit = {},
        onFlashClick: () -> Unit = {},
        onSwitchClick: () -> Unit = {},
        onAllowClick: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            AIChatTheme {
                CameraSheetContent(
                    surfaceRequest = null,
                    permissionGranted = permissionGranted,
                    flashOn = flashOn,
                    error = error,
                    onBackClick = onBackClick,
                    onShutterClick = onShutterClick,
                    onFlashClick = onFlashClick,
                    onSwitchClick = onSwitchClick,
                    onAllowClick = onAllowClick,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
