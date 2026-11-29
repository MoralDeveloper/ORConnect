package com.example.aichat.ui.components

import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal const val ModalSideSheetScrimTag = "ModalSideSheetScrim"

// Share of the window width the sheet covers, in every orientation. The scrim keeps the rest.
private const val SideSheetWidthFraction = 0.75f

// Space around the sheet content, kept clear of the status and navigation bars.
private val SideSheetPadding = 24.dp

// Space between the headline row and the sheet content.
private val SideSheetHeaderGap = 16.dp

/** The window edge a [ModalSideSheet] is anchored to and slides in from. */
enum class ModalSideSheetSide { Start, End }

/**
 * A Material 3 modal side sheet anchored to [side] of the window. It shows [headline] with a close button above
 * [content], over a scrim. It closes on the close button, a tap on the scrim, or back. The exit animation runs
 * before [onDismissRequest] is called, so the caller removes the sheet once it has left the screen.
 *
 * [content] receives a `closeSheet` callback, which starts the same exit animation. Use it to close the sheet after
 * an action inside it.
 */
@Composable
fun ModalSideSheet(
    headline: String,
    onDismissRequest: () -> Unit,
    side: ModalSideSheetSide = ModalSideSheetSide.End,
    content: @Composable ColumnScope.(closeSheet: () -> Unit) -> Unit = {},
) {
    var dismissing by remember { mutableStateOf(false) }
    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    val requestDismiss = { dismissing = true }
    val dimFadeSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    Dialog(
        onDismissRequest = requestDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        if (dismissing) {
            LaunchedEffect(Unit) {
                // The dialog window covers the whole screen until it is removed, so let taps pass through
                // to the screen underneath while the sheet slides out.
                window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
                visibleState.targetState = false
                // The dialog window dims the whole screen until the dialog is removed, so fade the dim out
                // on its own, so the screen undims before the sheet has fully left.
                launch {
                    val startDim = window?.attributes?.dimAmount ?: 0f
                    animate(startDim, 0f, animationSpec = dimFadeSpec) { value, _ -> window?.setDimAmount(value) }
                }
                snapshotFlow { visibleState.isIdle && !visibleState.currentState }.first { it }
                onDismissRequest()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(ModalSideSheetScrimTag)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = requestDismiss,
                ),
            contentAlignment = if (side == ModalSideSheetSide.Start) Alignment.CenterStart else Alignment.CenterEnd,
        ) {
            AnimatedVisibility(
                visibleState = visibleState,
                modifier = Modifier.fillMaxHeight(),
                enter = slideInHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()) { side.edgeOffset(it) },
                exit = slideOutHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()) { side.edgeOffset(it) },
            ) {
                ModalSideSheetContent(
                    headline = headline,
                    onCloseClick = requestDismiss,
                    side = side,
                    content = { content(requestDismiss) },
                )
            }
        }
    }
}

// Horizontal offset of a sheet that is fully off screen: its own width past the edge it is anchored to.
private fun ModalSideSheetSide.edgeOffset(width: Int): Int = if (this == ModalSideSheetSide.Start) -width else width

/**
 * The sheet panel: a surface with the [headline] and a close button, followed by [content]. It holds no state,
 * so previews and screenshot tests can show it. Taps on the panel are consumed, so they do not reach the scrim.
 * [side] sets which edge the panel is rounded on, the edge away from the window edge it sits on.
 */
@Composable
internal fun ModalSideSheetContent(
    headline: String,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier,
    side: ModalSideSheetSide = ModalSideSheetSide.End,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val shape = MaterialTheme.shapes.extraLarge
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(SideSheetWidthFraction)
            // Consumes taps on the panel so they do not dismiss the sheet through the scrim.
            .pointerInput(Unit) { detectTapGestures {} },
        shape = if (side == ModalSideSheetSide.Start) {
            shape.copy(topStart = ZeroCornerSize, bottomStart = ZeroCornerSize)
        } else {
            shape.copy(topEnd = ZeroCornerSize, bottomEnd = ZeroCornerSize)
        },
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(SideSheetPadding),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                IconButton(
                    onClick = onCloseClick,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.close),
                    )
                }
            }
            Spacer(Modifier.height(SideSheetHeaderGap))
            content()
        }
    }
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun ModalSideSheetPreview() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(headline = stringResource(R.string.add_models), onCloseClick = {})
        }
    }
}
