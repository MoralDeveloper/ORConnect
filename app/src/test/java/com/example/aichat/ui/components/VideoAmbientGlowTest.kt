package com.example.aichat.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import android.view.TextureView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.PresentationState
import androidx.media3.ui.compose.state.rememberPresentationState
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@androidx.annotation.OptIn(UnstableApi::class)
class VideoAmbientGlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        ShadowMediaMetadataRetriever.reset()
    }

    @After
    fun tearDown() {
        ShadowMediaMetadataRetriever.reset()
    }

    @Test
    fun pausedSeekUsesStoryboard() {
        val path = "/video.mp4"
        val uri = Uri.parse("file://$path")
        ShadowMediaMetadataRetriever.addScaledFrame(
            DataSource.toDataSource(path),
            5_000_000L,
            AmbientCaptureWidth,
            AmbientCaptureHeight,
            solidBitmap(Color.BLUE),
        )
        val player = TestPlayer(Looper.getMainLooper())
        val surface = TestTextureView(context).apply {
            layout(0, 0, AmbientCaptureWidth, AmbientCaptureHeight)
        }
        val lifecycleOwner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle
                get() = registry
        }
        lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        var glowState: State<ImageBitmap?>? = null
        var presentationState: PresentationState? = null
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                val currentPresentationState = rememberPresentationState(player, true)
                presentationState = currentPresentationState
                glowState = rememberVideoAmbientGlow(
                    player = player,
                    surface = surface,
                    preview = null,
                    uri = uri,
                    presentationState = currentPresentationState,
                )
            }
        }

        composeTestRule.runOnIdle { player.renderFirstFrame() }
        shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { presentationState?.coverSurface == false }
        composeTestRule.waitUntil(timeoutMillis = 5_000) { glowState?.value != null }
        val initialGlow = glowState?.value
        assertTrue(initialGlow != null && initialGlow.asAndroidBitmap().isRed())

        surface.color = Color.GREEN
        composeTestRule.runOnIdle { player.seekByUser(5_000L) }
        shadowOf(Looper.getMainLooper()).idle()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            val glow = glowState?.value
            glow != null && glow.asAndroidBitmap().isBlue()
        }
        composeTestRule.runOnIdle { player.release() }
    }

    private fun solidBitmap(color: Int): Bitmap =
        Bitmap.createBitmap(
            AmbientCaptureWidth,
            AmbientCaptureHeight,
            Bitmap.Config.ARGB_8888,
        ).apply { eraseColor(color) }

    private fun Bitmap.isRed(): Boolean =
        Color.red(getPixel(16, 9)) > 100 &&
            Color.green(getPixel(16, 9)) < 20 &&
            Color.blue(getPixel(16, 9)) < 20

    private fun Bitmap.isBlue(): Boolean =
        Color.blue(getPixel(16, 9)) > 100 &&
            Color.red(getPixel(16, 9)) < 20 &&
            Color.green(getPixel(16, 9)) < 20

    private class TestTextureView(context: Context) : TextureView(context) {
        var color = Color.RED

        override fun isAvailable(): Boolean = true

        override fun getBitmap(width: Int, height: Int): Bitmap {
            return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                eraseColor(color)
            }
        }
    }

    private class TestPlayer(looper: Looper) : SimpleBasePlayer(looper) {
        private var currentState = State.Builder()
            .setPlaylist(
                listOf(
                    SimpleBasePlayer.MediaItemData.Builder("video")
                        .setDurationUs(10_000_000L)
                        .setIsSeekable(true)
                        .build(),
                ),
            )
            .setPlaybackState(Player.STATE_READY)
            .setPlayWhenReady(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setVideoSize(VideoSize(AmbientCaptureWidth, AmbientCaptureHeight))
            .setContentPositionMs(0L)
            .build()

        override fun getState(): State = currentState

        fun renderFirstFrame() {
            currentState = currentState.buildUpon().setNewlyRenderedFirstFrame(false).build()
            invalidateState()
            currentState = currentState.buildUpon().setNewlyRenderedFirstFrame(true).build()
            invalidateState()
            currentState = currentState.buildUpon().setNewlyRenderedFirstFrame(false).build()
        }

        fun seekByUser(positionMs: Long) {
            currentState = currentState.buildUpon()
                .setContentPositionMs(positionMs)
                .setPositionDiscontinuity(Player.DISCONTINUITY_REASON_SEEK, positionMs)
                .build()
            invalidateState()
            currentState = currentState.buildUpon().clearPositionDiscontinuity().build()
        }
    }
}
