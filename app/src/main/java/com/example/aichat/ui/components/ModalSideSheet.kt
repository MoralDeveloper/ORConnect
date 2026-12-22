package com.example.aichat.ui.components

import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal const val ModalSideSheetScrimTag = "ModalSideSheetScrim"
internal const val ModalSideSheetPanelTag = "ModalSideSheetPanel"

// Share of the window width the sheet covers, in every orientation. The scrim keeps the rest.
private const val SideSheetWidthFraction = 0.75f

// The widest a sheet may grow, so that it does not cover most of a very wide window.
private val SideSheetMaxWidth = 500.dp

/** The width of a side sheet in a window [windowWidth] wide: [SideSheetWidthFraction] of it, up to 500dp. */
internal fun sideSheetWidth(windowWidth: Dp): Dp = minOf(windowWidth * SideSheetWidthFraction, SideSheetMaxWidth)

// Space around the sheet content, kept clear of the status and navigation bars.
private val SideSheetPadding = 8.dp

// Extra space at the start of the headline row. With the sheet padding it puts the headline 24dp from the start edge.
private val SideSheetTitleInset = 16.dp

// The close button's 48dp touch target leaves 12dp around its 24dp icon, and the drawn X is about 5.3dp inside that
// icon box. Shifting the button this far into the sheet padding puts the visible X 24dp from the end edge.
private val CloseButtonEndShift = 1.3.dp

// Space between the headline row and the sheet content.
private val SideSheetHeaderGap = 16.dp

/** The window edge a [ModalSideSheet] is anchored to and slides in from. */
enum class ModalSideSheetSide { Start, End }

/**
 * A Material 3 modal side sheet anchored to [side] of the window. It shows [headline] with a close button above
 * [content], over a scrim. It closes on the close button, a tap on the scrim, or back. The sheet slides out with an
 * expressive spring, which can overshoot, so [onDismissRequest] is called as soon as the sheet has left the window
 * rather than when the spring settles. The caller then removes the sheet.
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
    // The dialog window, once it is composed. Read when the sheet starts to close.
    var dialogWindow by remember { mutableStateOf<Window?>(null) }
    // 0 when the sheet is fully shown, 1 when it has slid past the window edge it is anchored to.
    val slideOut = remember { Animatable(1f) }
    val requestDismiss = {
        // The dialog window covers the whole screen until it is removed, so let taps pass through to the screen
        // underneath from the moment the sheet starts to close, in the same call as the close.
        dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        dismissing = true
    }
    val dimFadeSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    // The sheet slides towards the window edge it is not anchored to: the start edge for an end sheet, and so on.
    val slideDirection = if (side == ModalSideSheetSide.Start) -1 else 1
    Dialog(
        onDismissRequest = requestDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(window) {
            dialogWindow = window
            onDispose { dialogWindow = null }
        }
        LaunchedEffect(dismissing) {
            if (!dismissing) {
                slideOut.animateTo(0f, slideSpec)
            } else {
                // The dialog window dims the whole screen until the dialog is removed, so fade the dim out
                // on its own, so the screen undims before the sheet has fully left.
                val dimming = launch {
                    val startDim = window?.attributes?.dimAmount ?: 0f
                    animate(startDim, 0f, animationSpec = dimFadeSpec) { value, _ -> window?.setDimAmount(value) }
                }
                // The spring can overshoot and settle late, so dismiss as soon as the sheet has left the window.
                launch {
                    snapshotFlow { slideOut.value >= 1f }.first { it }
                    dimming.join()
                    onDismissRequest()
                }
                slideOut.animateTo(1f, slideSpec)
            }
        }
        BoxWithConstraints(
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
            val panelWidth = sideSheetWidth(maxWidth)
            ModalSideSheetContent(
                headline = headline,
                onCloseClick = requestDismiss,
                side = side,
                width = panelWidth,
                modifier = Modifier.offset {
                    val distance = slideOut.value * panelWidth.toPx()
                    IntOffset(x = (slideDirection * distance).roundToInt(), y = 0)
                },
                content = { content(requestDismiss) },
            )
        }
    }
}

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
    width: Dp = sideSheetWidth(LocalConfiguration.current.screenWidthDp.dp),
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val shape = MaterialTheme.shapes.extraLarge
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(width)
            .testTag(ModalSideSheetPanelTag)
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = SideSheetTitleInset),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    // Takes the space left by the close button, so a long headline wraps instead of pushing it out.
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                IconButton(
                    onClick = onCloseClick,
                    modifier = Modifier.offset(x = CloseButtonEndShift),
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
            ModalSideSheetContent(headline = stringResource(R.string.add_model), onCloseClick = {})
        }
    }
}
