package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aichat.R
import com.example.aichat.data.models.ModelsRepository
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.OutputModality
import com.example.aichat.data.settings.SettingsRepository
import com.example.aichat.ui.components.ModalSideSheet
import com.example.aichat.ui.components.ModalSideSheetContent
import com.example.aichat.ui.theme.AIChatTheme

// Space between the search field, the tabs, and the model list.
private val SearchGap = 12.dp

// Space between a model row's start edge and its name. Matches the 16dp row inset of the other side sheets, so the
// names line up with the chat rows and switch rows.
private val RowStartPadding = 16.dp

/**
 * The add model side sheet. It loads the [output] catalog through [AddModelViewModel] the first time it is shown,
 * and keeps that state while the sheet is closed. [headline] is the title shown on the sheet.
 */
@Composable
fun AddModelSheet(
    modelsRepository: ModelsRepository,
    settingsRepository: SettingsRepository,
    headline: String,
    selectedModelId: String?,
    onModelSelect: (OpenRouterModel) -> Unit,
    onDismissRequest: () -> Unit,
    output: OutputModality = OutputModality.All,
) {
    val viewModel: AddModelViewModel = viewModel {
        AddModelViewModel(modelsRepository, settingsRepository, output)
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ModalSideSheet(
        headline = headline,
        onDismissRequest = onDismissRequest,
    ) {
        AddModelContent(
            uiState = uiState,
            selectedModelId = selectedModelId,
            onQueryChange = viewModel::onQueryChange,
            onTabSelect = viewModel::onTabSelect,
            onFavoriteClick = viewModel::onFavoriteToggle,
            onModelClick = { model ->
                viewModel.onModelPick(model.id)
                onModelSelect(model)
            },
            onRetry = viewModel::onRetry,
        )
    }
}

/**
 * Search field, tabs, and the model list for the sheet. It holds no state, so previews and screenshot tests can
 * show each state. The model whose id is [selectedModelId], if any, is marked as selected.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ColumnScope.AddModelContent(
    uiState: AddModelUiState,
    selectedModelId: String?,
    onQueryChange: (String) -> Unit,
    onTabSelect: (ModelTab) -> Unit,
    onFavoriteClick: (String) -> Unit,
    onModelClick: (OpenRouterModel) -> Unit,
    onRetry: () -> Unit,
) {
    SearchField(query = uiState.query, onQueryChange = onQueryChange)
    Spacer(Modifier.height(SearchGap))
    ModelTabs(selectedTab = uiState.selectedTab, onTabSelect = onTabSelect)
    when (val catalog = uiState.catalog) {
        ModelCatalog.Loading -> Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            LoadingIndicator()
        }
        ModelCatalog.Failed -> LoadFailed(onRetry = onRetry, modifier = Modifier.weight(1f))
        is ModelCatalog.Loaded -> {
            val models = uiState.visibleModels
            if (models.isEmpty()) {
                EmptyModels(
                    messageRes = emptyMessage(uiState),
                    modifier = Modifier.weight(1f),
                )
            } else {
                ModelList(
                    models = models,
                    favoriteIds = uiState.favoriteIds,
                    selectedModelId = selectedModelId,
                    onFavoriteClick = onFavoriteClick,
                    onModelClick = onModelClick,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val searchLabel = stringResource(R.string.search_models)
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(searchLabel) },
        shape = OutlinedTextFieldDefaults.roundedShape,
        colors = OutlinedTextFieldDefaults.tonalColors(),
        leadingIcon = {
            Icon(painter = painterResource(R.drawable.ic_search), contentDescription = null)
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.clear_search),
                    )
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun ModelTabs(selectedTab: ModelTab, onTabSelect: (ModelTab) -> Unit) {
    PrimaryTabRow(
        selectedTabIndex = selectedTab.ordinal,
        containerColor = Color.Transparent,
    ) {
        ModelTab.entries.forEach { tab ->
            Tab(
                selected = tab == selectedTab,
                onClick = { onTabSelect(tab) },
                text = { Text(stringResource(tab.labelRes())) },
            )
        }
    }
}

@Composable
private fun ModelList(
    models: List<OpenRouterModel>,
    favoriteIds: List<String>,
    selectedModelId: String?,
    onFavoriteClick: (String) -> Unit,
    onModelClick: (OpenRouterModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxWidth()) {
        items(models, key = { it.id }) { model ->
            ModelRow(
                model = model,
                isFavorite = model.id in favoriteIds,
                isSelected = model.id == selectedModelId,
                onClick = { onModelClick(model) },
                onFavoriteClick = { onFavoriteClick(model.id) },
            )
        }
    }
}

@Composable
private fun ModelRow(
    model: OpenRouterModel,
    isFavorite: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().selectable(
            selected = isSelected,
            onClick = onClick,
            role = Role.RadioButton,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(start = RowStartPadding, top = 8.dp, bottom = 8.dp)) {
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
        if (isSelected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        IconButton(
            onClick = onFavoriteClick,
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = if (isFavorite) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            ),
        ) {
            Icon(
                painter = painterResource(if (isFavorite) R.drawable.ic_star_fill else R.drawable.ic_star),
                contentDescription = stringResource(
                    if (isFavorite) R.string.remove_favorite else R.string.add_favorite,
                ),
            )
        }
    }
}

@Composable
private fun LoadFailed(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.models_load_error),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(SearchGap))
        Button(onClick = onRetry) {
            Text(stringResource(R.string.retry))
        }
    }
}

@Composable
private fun EmptyModels(messageRes: Int, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(messageRes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * OpenRouter names look like "Company: Model". The company is dropped here because the list shows the model
 * name on its own; search still matches the full name.
 */
internal fun modelDisplayName(model: OpenRouterModel): String {
    val name = model.name.ifBlank { model.id }
    return name.substringAfter(": ", name).ifBlank { name }
}

private fun ModelTab.labelRes(): Int = when (this) {
    ModelTab.All -> R.string.tab_all
    ModelTab.Favorite -> R.string.tab_favorite
    ModelTab.Recent -> R.string.tab_recent
}

private fun emptyMessage(uiState: AddModelUiState): Int = when {
    uiState.query.isNotBlank() -> R.string.no_matching_models
    uiState.selectedTab == ModelTab.Favorite -> R.string.no_favorite_models
    uiState.selectedTab == ModelTab.Recent -> R.string.no_recent_models
    else -> R.string.no_models
}

/** Sample state for previews and screenshot tests. */
internal object AddModelSamples {
    val models = listOf(
        OpenRouterModel("openai/gpt-4o", "OpenAI: GPT-4o"),
        OpenRouterModel("anthropic/claude-sonnet-4.5", "Anthropic: Claude Sonnet 4.5"),
        OpenRouterModel("google/gemini-2.5-flash", "Google: Gemini 2.5 Flash"),
        OpenRouterModel("meta-llama/llama-3.3-70b-instruct:free", "Meta: Llama 3.3 70B Instruct (free)"),
    )

    val loaded = AddModelUiState(
        catalog = ModelCatalog.Loaded(models),
        favoriteIds = listOf(models[1].id),
        recentIds = listOf(models[0].id),
    )

    /** The model selected in the main screen, shown as selected on its row. */
    val selectedId = models[0].id

    /** Transcription models, as the add microphone model sheet lists them. */
    val transcriptionModels = listOf(
        OpenRouterModel("openai/whisper-1", "OpenAI: Whisper"),
        OpenRouterModel("groq/whisper-large-v3", "Groq: Whisper Large v3"),
    )

    val transcriptionLoaded = AddModelUiState(
        catalog = ModelCatalog.Loaded(transcriptionModels),
        favoriteIds = listOf(transcriptionModels[1].id),
        recentIds = listOf(transcriptionModels[0].id),
    )
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun AddModelContentPreview() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            ModalSideSheetContent(
                headline = stringResource(R.string.add_model),
                onCloseClick = {},
            ) {
                AddModelContent(
                    uiState = AddModelSamples.loaded,
                    selectedModelId = AddModelSamples.selectedId,
                    onQueryChange = {},
                    onTabSelect = {},
                    onFavoriteClick = {},
                    onModelClick = {},
                    onRetry = {},
                )
            }
        }
    }
}
