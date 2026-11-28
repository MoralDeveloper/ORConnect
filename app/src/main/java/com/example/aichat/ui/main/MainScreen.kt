package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aichat.R
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.ui.components.AdaptiveContent
import com.example.aichat.ui.theme.AIChatTheme

// Touch target for the header buttons. Matches the 48dp minimum touch target.
private val HeaderButtonSize = 48.dp

// Gap between the menu button and the model icon, and between the trailing header buttons.
private val HeaderTitleGap = 12.dp
private val HeaderActionGap = 10.dp

// Lowest point the header may take, so its buttons keep a readable touch target.
private val HeaderMinHeight = 56.dp

// Space between the header and the input bar's gesture-bar inset.
private val InputBarBottomSpacing = 12.dp

// Inset of the input bar from the screen edge. Together with the header's inset, this lines the input bar up
// with the reference layout.
private val InputBarSideInset = 25.dp

@Composable
fun MainScreen(
    modelsRepository: ModelsRepository,
    settingsRepository: SettingsRepository,
    onOpenSettings: () -> Unit,
    viewModel: MainViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MainContent(
        uiState = uiState,
        onInputChange = viewModel::onInputChange,
        onAddModelsOpenChange = viewModel::onAddModelsOpenChange,
        onOpenSettings = onOpenSettings,
    )
    if (uiState.addModelsOpen) {
        AddModelsSheet(
            modelsRepository = modelsRepository,
            settingsRepository = settingsRepository,
            onDismissRequest = { viewModel.onAddModelsOpenChange(false) },
        )
    }
}

/**
 * Stateless main screen. The header sits at the top, the intro takes the space in between, and the input bar
 * sits at the bottom. The intro uses weight so the input bar keeps its height on every window size.
 */
@Composable
fun MainContent(
    uiState: MainUiState,
    onInputChange: (String) -> Unit,
    onAddModelsOpenChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        AdaptiveContent(
            modifier = Modifier.safeDrawingPadding(),
            horizontalPadding = 18.dp,
        ) {
            MainHeader(
                onAddModelsClick = { onAddModelsOpenChange(true) },
                onOpenSettings = onOpenSettings,
            )
            MainIntro(
                subtitleSeed = uiState.subtitleSeed,
                modifier = Modifier.weight(1f),
            )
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
 * Centered app name with a subtitle picked at random on launch. The seed selects one of the subtitles in
 * `R.array.intro_subtitles`.
 */
@Composable
private fun MainIntro(subtitleSeed: Int, modifier: Modifier = Modifier) {
    val subtitles = stringArrayResource(R.array.intro_subtitles)
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitles[subtitleSeed.mod(subtitles.size)],
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Header row: the menu button and model button on the left, and the new chat and settings buttons on the right.
 * The model button opens the add models side sheet.
 */
@Composable
private fun MainHeader(onAddModelsClick: () -> Unit, onOpenSettings: () -> Unit) {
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
        IconButton(
            onClick = onAddModelsClick,
            modifier = Modifier.size(HeaderButtonSize),
            colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_smart_toy),
                contentDescription = stringResource(R.string.model),
            )
        }
        Spacer(Modifier.weight(1f))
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
        Spacer(Modifier.width(HeaderActionGap))
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(HeaderButtonSize),
            colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = stringResource(R.string.settings),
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
            onAddModelsOpenChange = {},
            onOpenSettings = {},
        )
    }
}
