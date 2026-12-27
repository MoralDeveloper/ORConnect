package com.example.aichat.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.aichat.R
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.OutputModality
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.ui.main.AddModelSheet
import com.example.aichat.ui.main.modelDisplayName
import kotlinx.coroutines.flow.drop

// Lines the rows up with the large title's left edge.
private val SettingsHorizontalPadding = 16.dp
private val SettingsRowVerticalPadding = 12.dp
private val SettingsRowGap = 16.dp
private val AudioModelValueMaxWidth = 120.dp
private val KeyFieldMinHeight = 48.dp
private val KeyFieldVerticalPadding = 4.dp

/**
 * Settings screen under a large top bar. The title collapses into a small bar as the screen scrolls. Each change
 * is saved through [viewModel] as the user types. The microphone model is picked in the add microphone model sheet,
 * which lists the transcription models through [modelsRepository].
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modelsRepository: ModelsRepository,
    settingsRepository: SettingsRepository,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(
        uiState = uiState,
        onOpenRouterKeyChange = viewModel::onOpenRouterKeyChange,
        onAudioModelClick = viewModel::onAudioModelClick,
        onNavigateUp = onNavigateUp,
        modifier = modifier,
    )
    if (uiState.audioModelSheetVisible) {
        AddModelSheet(
            modelsRepository = modelsRepository,
            settingsRepository = settingsRepository,
            headline = stringResource(R.string.add_microphone_model),
            selectedModelId = uiState.audioModel?.id,
            onModelSelect = viewModel::onAudioModelSelect,
            onDismissRequest = viewModel::onAudioModelDismiss,
            output = OutputModality.Transcription,
        )
    }
}

/** Stateless settings screen. */
@Composable
fun SettingsContent(
    uiState: SettingsUiState,
    onOpenRouterKeyChange: (String) -> Unit,
    onAudioModelClick: () -> Unit,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(text = stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        // The large top bar already covers the status bar, so the content must not add that inset again.
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.statusBars),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            OpenRouterKeyRow(
                key = uiState.openRouterKey,
                onKeyChange = onOpenRouterKeyChange,
            )
            AudioModelRow(
                audioModel = uiState.audioModel,
                onClick = onAudioModelClick,
            )
        }
    }
}

/**
 * The OpenRouter key label on the left and its text field on the right. The key is hidden until the eye button
 * in the field is pressed. Each change is passed to [onKeyChange] as it is typed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpenRouterKeyRow(
    key: String,
    onKeyChange: (String) -> Unit,
) {
    var keyVisible by rememberSaveable { mutableStateOf(false) }
    val keyState = rememberTextFieldState(initialText = key)
    val currentOnKeyChange by rememberUpdatedState(onKeyChange)
    LaunchedEffect(keyState) {
        // Skip the initial text so opening the screen does not save the key again.
        snapshotFlow { keyState.text.toString() }.drop(1).collect { currentOnKeyChange(it) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsHorizontalPadding, vertical = SettingsRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.settings_openrouter_key),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(SettingsRowGap))
        OutlinedSecureTextField(
            state = keyState,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = KeyFieldMinHeight),
            textStyle = MaterialTheme.typography.bodyLarge,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = KeyFieldVerticalPadding),
            // Hidden is set explicitly so the key stays masked even when the system shows passwords.
            textObfuscationMode = if (keyVisible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
            trailingIcon = {
                IconButton(onClick = { keyVisible = !keyVisible }) {
                    Icon(
                        painter = painterResource(
                            if (keyVisible) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
                        ),
                        contentDescription = stringResource(
                            if (keyVisible) R.string.hide_openrouter_key else R.string.show_openrouter_key,
                        ),
                    )
                }
            },
        )
    }
}

/**
 * The microphone model list item shows its purpose and chosen model. Tapping the row opens the add microphone model
 * sheet.
 */
@Composable
private fun AudioModelRow(
    audioModel: OpenRouterModel?,
    onClick: () -> Unit,
) {
    ListItem(
        supportingContent = {
            Text(
                text = stringResource(R.string.settings_microphone_model_supporting),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Text(
                text = audioModel?.let(::modelDisplayName) ?: stringResource(R.string.select_model),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = AudioModelValueMaxWidth),
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Text(
            text = stringResource(R.string.settings_microphone_model),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
