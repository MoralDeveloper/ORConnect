package com.example.aichat.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass

private val MaxContentWidth = 640.dp

/**
 * Centers the screen content and caps its width on expanded windows. The content is laid out in a box, so a screen
 * can stack layers over each other, such as a list that scrolls behind a bar.
 * Horizontal padding follows the window size class from currentWindowAdaptiveInfoV2(), unless [horizontalPadding]
 * is set, which a screen uses when its layout needs a different inset.
 */
@Composable
fun AdaptiveContent(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val isCompact = !windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val inset = horizontalPadding ?: if (isCompact) 16.dp else 24.dp
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(
            modifier = Modifier
                .widthIn(max = MaxContentWidth)
                .fillMaxSize()
                .padding(horizontal = inset),
            content = content,
        )
    }
}
