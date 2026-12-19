package com.example.aichat.ui.main

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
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
    fun flashItemCallsOnFlashClick() {
        var flashClicks = 0
        showCameraSheet(moreMenuExpanded = true, onFlashClick = { flashClicks++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.flash_on)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, flashClicks)
    }

    @Test
    fun flashItemIsHiddenWhenTheCameraHasNoFlash() {
        showCameraSheet(flashAvailable = false, moreMenuExpanded = true)

        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.flash_on)).assertCountEquals(0)
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.flash_off)).assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.switch_camera)).assertIsDisplayed()
    }

    @Test
    fun switchItemCallsOnSwitchClick() {
        var switches = 0
        showCameraSheet(moreMenuExpanded = true, onSwitchClick = { switches++ })

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.switch_camera)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, switches)
    }

    @Test
    fun pickingAMenuItemClosesTheMenu() {
        showCameraSheet(moreMenuExpanded = true)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.switch_camera)).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.switch_camera)).assertIsNotDisplayed()
    }

    @Test
    fun moreButtonOpensTheFlashAndSwitchItems() {
        showCameraSheet()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.more_options)).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.flash_on)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.switch_camera)).assertIsDisplayed()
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
    fun flashItemOffersTurningTheFlashOffWhileItIsOn() {
        showCameraSheet(flashOn = true, moreMenuExpanded = true)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.flash_off)).assertIsDisplayed()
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

    @Test
    fun sheetIsThe63PercentOfTheScreenHeight() {
        assertEquals(561.33, cameraSheetHeight(891.dp).value.toDouble(), 0.01)
    }

    @Test
    fun moreButtonCentersOnTheSameRowAsTheBackButtonAndShutter() {
        showCameraSheet()

        val back = composeTestRule.onNodeWithContentDescription(context.getString(R.string.back))
            .fetchSemanticsNode().boundsInRoot.center.y.toDouble()
        val shutter = composeTestRule.onNodeWithContentDescription(context.getString(R.string.take_photo))
            .fetchSemanticsNode().boundsInRoot.center.y.toDouble()
        val more = composeTestRule.onNodeWithContentDescription(context.getString(R.string.more_options))
            .fetchSemanticsNode().boundsInRoot.center.y.toDouble()

        assertEquals(back, shutter, 0.5)
        assertEquals(back, more, 0.5)
    }

    private fun showCameraSheet(
        permissionGranted: Boolean = true,
        flashOn: Boolean = false,
        flashAvailable: Boolean = true,
        error: CameraError? = null,
        moreMenuExpanded: Boolean = false,
        onBackClick: () -> Unit = {},
        onShutterClick: () -> Unit = {},
        onFlashClick: () -> Unit = {},
        onSwitchClick: () -> Unit = {},
        onAllowClick: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            // The menu's open state is kept here, so the tests can open and close it like the real sheet does.
            var menuExpanded by remember { mutableStateOf(moreMenuExpanded) }
            AIChatTheme {
                CameraSheetContent(
                    surfaceRequest = null,
                    permissionGranted = permissionGranted,
                    flashOn = flashOn,
                    flashAvailable = flashAvailable,
                    error = error,
                    moreMenuExpanded = menuExpanded,
                    onMoreMenuExpandedChange = { menuExpanded = it },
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
