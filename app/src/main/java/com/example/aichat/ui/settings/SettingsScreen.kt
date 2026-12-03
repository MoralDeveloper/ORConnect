package com.example.aichat.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.aichat.R
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.ui.main.ModelCatalog
import com.example.aichat.ui.main.modelDisplayName
import kotlinx.coroutines.flow.drop

// Lines the rows up with the large title's left edge.
private val SettingsHorizontalPadding = 16.dp
private val SettingsRowVerticalPadding = 12.dp
private val SettingsRowGap = 16.dp

// Space the audio model dialog reserves for its loading, error, and empty states.
private val AudioPickerStatusHeight = 160.dp
private val AudioPickerMaxHeight = 400.dp

/**
 * Settings screen under a large top bar. The title collapses into a small bar as the screen scrolls. Each change
 * is saved through [viewModel] as the user types.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(
        uiState = uiState,
        onOpenRouterKeyChange = viewModel::onOpenRouterKeyChange,
        onAudioModelClick = viewModel::onAudioModelClick,
        onAudioModelDismiss = viewModel::onAudioModelDismiss,
        onAudioModelRetry = viewModel::onAudioModelRetry,
        onAudioModelSelect = viewModel::onAudioModelSelect,
        onNavigateUp = onNavigateUp,
        modifier = modifier,
    )
}

/** Stateless settings screen. */
@Composable
fun SettingsContent(
    uiState: SettingsUiState,
    onOpenRouterKeyChange: (String) -> Unit,
    onAudioModelClick: () -> Unit,
    onAudioModelDismiss: () -> Unit,
    onAudioModelRetry: () -> Unit,
    onAudioModelSelect: (OpenRouterModel) -> Unit,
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
    if (uiState.audioModelDialogVisible) {
        AudioModelDialog(
            catalog = uiState.audioModelCatalog,
            selectedModelId = uiState.audioModel?.id,
            onModelSelect = onAudioModelSelect,
            onRetry = onAudioModelRetry,
            onDismissRequest = onAudioModelDismiss,
        )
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
            modifier = Modifier.weight(1f),
            textStyle = MaterialTheme.typography.bodyLarge,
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
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
        )
    }
}

/**
 * The audio model label on the left and the chosen model's name on a button on the right. Tapping the button
 * opens the audio model dialog.
 */
@Composable
private fun AudioModelRow(
    audioModel: OpenRouterModel?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsHorizontalPadding, vertical = SettingsRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.settings_audio_model),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(SettingsRowGap))
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = audioModel?.let(::modelDisplayName) ?: stringResource(R.string.select_model),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Dialog that lists the models accepting audio input. Choosing one saves it and closes the dialog. */
@Composable
private fun AudioModelDialog(
    catalog: ModelCatalog,
    selectedModelId: String?,
    onModelSelect: (OpenRouterModel) -> Unit,
    onRetry: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.settings_audio_model)) },
        text = {
            AudioModelPickerContent(
                catalog = catalog,
                selectedModelId = selectedModelId,
                onModelSelect = onModelSelect,
                onRetry = onRetry,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.close))
            }
        },
    )
}

/**
 * The body of the audio model dialog: a spinner while the catalog loads, a retry button when it fails, a message
 * when no model accepts audio, and otherwise the list with [selectedModelId] marked. Holds no state, so screenshot
 * tests can show each state.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AudioModelPickerContent(
    catalog: ModelCatalog,
    selectedModelId: String?,
    onModelSelect: (OpenRouterModel) -> Unit,
    onRetry: () -> Unit,
) {
    when (catalog) {
        ModelCatalog.Loading -> Box(
            modifier = Modifier.fillMaxWidth().height(AudioPickerStatusHeight),
            contentAlignment = Alignment.Center,
        ) {
            LoadingIndicator()
        }
        ModelCatalog.Failed -> Column(
            modifier = Modifier.fillMaxWidth().height(AudioPickerStatusHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.models_load_error),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(SettingsRowGap))
            Button(onClick = onRetry) {
                Text(stringResource(R.string.retry))
            }
        }
        is ModelCatalog.Loaded -> if (catalog.models.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(AudioPickerStatusHeight),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.no_audio_models),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = AudioPickerMaxHeight)) {
                items(catalog.models, key = { it.id }) { model ->
                    AudioModelOption(
                        model = model,
                        isSelected = model.id == selectedModelId,
                        onClick = { onModelSelect(model) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioModelOption(
    model: OpenRouterModel,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().selectable(
            selected = isSelected,
            onClick = onClick,
            role = Role.RadioButton,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                text = modelDisplayName(model),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = model.id,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        RadioButton(selected = isSelected, onClick = null)
    }
}
