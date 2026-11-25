package com.example.aichat.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aichat.R
import com.example.aichat.ui.components.AdaptiveContent
import com.example.aichat.ui.theme.AIChatTheme

// Touch target for the header buttons. Matches the 48dp minimum touch target.
private val HeaderButtonSize = 48.dp

// Gap between the menu button and the model name, and between the model name and the new chat button.
// The new chat button sits further right than the model name, where the upgrade button was in the reference.
private val HeaderTitleGap = 12.dp
private val HeaderActionGap = 24.dp

// Lowest point the header may take, so its buttons keep a readable touch target.
private val HeaderMinHeight = 56.dp

// Space between the header and the input bar's gesture-bar inset.
private val InputBarBottomSpacing = 12.dp

// Inset of the input bar from the screen edge. Together with the header's inset, this lines the input bar up
// with the reference layout.
private val InputBarSideInset = 25.dp

@Composable
fun MainScreen(viewModel: MainViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MainContent(
        uiState = uiState,
        onInputChange = viewModel::onInputChange,
    )
}

/**
 * Stateless main screen. The header sits at the top, the body takes the space in between, and the input bar
 * sits at the bottom. The body uses weight so the input bar keeps its height on every window size.
 */
@Composable
fun MainContent(
    uiState: MainUiState,
    onInputChange: (String) -> Unit,
) {
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val background = MaterialTheme.colorScheme.background
    // A blue glow rises from the bottom edge. It is built from the scheme's container color, so no
    // hard-coded colors are used.
    val backdrop = Brush.verticalGradient(
        0.55f to background,
        1f to primaryContainer.copy(alpha = 0.85f),
    )
    Surface(modifier = Modifier.fillMaxSize(), color = background) {
        AdaptiveContent(
            modifier = Modifier.background(backdrop).safeDrawingPadding(),
            horizontalPadding = 18.dp,
        ) {
            MainHeader()
            Spacer(Modifier.weight(1f))
            InputBar(
                text = uiState.inputText,
                onTextChange = onInputChange,
                modifier = Modifier
                    .padding(start = InputBarSideInset, end = InputBarSideInset, bottom = InputBarBottomSpacing),
            )
        }
    }
}

/**
 * Header row: menu button, the model selector, and the new chat button. The model selector is a clickable
 * label with a chevron, and the new chat button sits right after it.
 */
@Composable
private fun MainHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HeaderMinHeight)
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = {},
            modifier = Modifier.size(HeaderButtonSize),
            colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_menu),
                contentDescription = stringResource(R.string.menu),
            )
        }
        Spacer(Modifier.width(HeaderTitleGap))
        Row(
            modifier = Modifier
                .heightIn(min = HeaderButtonSize)
                .clickable(onClick = {})
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.model),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.width(HeaderActionGap))
        IconButton(
            onClick = {},
            modifier = Modifier.size(HeaderButtonSize),
            colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_edit_square),
                contentDescription = stringResource(R.string.new_chat),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun MainContentPreview() {
    AIChatTheme {
        MainContent(
            uiState = MainUiState(),
            onInputChange = {},
        )
    }
}
