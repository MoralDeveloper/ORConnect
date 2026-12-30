package com.example.aichat.ui.video

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.example.aichat.R
import com.example.aichat.data.models.OpenRouterModel
import com.example.aichat.data.models.ParameterDescriptor
import com.example.aichat.data.video.VideoJobStatus
import com.example.aichat.ui.main.SentVideo
import com.example.aichat.ui.main.modelDisplayName

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoGenerationContent(
    uiState: VideoGenerationUiState,
    onPromptChange: (String) -> Unit = {},
    onModelSelect: (String) -> Unit = {},
    onParameterChange: (String, String) -> Unit = { _, _ -> },
    onGenerate: () -> Unit = {},
    onStop: () -> Unit = {},
    onRetryCatalog: () -> Unit = {},
    onNavigateUp: () -> Unit = {},
    onDownload: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val adaptiveInfo = currentWindowAdaptiveInfoV2()
    val windowSizeClass = adaptiveInfo.windowSizeClass
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val twoPanes = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) ||
        (landscape && windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND))
    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.video_generation)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (twoPanes) {
            Row(
                modifier = Modifier
                    .padding(innerPadding)
                    .padding(16.dp)
                    .fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    VideoForm(
                        state = uiState,
                        onPromptChange = onPromptChange,
                        onModelSelect = onModelSelect,
                        onParameterChange = onParameterChange,
                        onGenerate = onGenerate,
                        onStop = onStop,
                        onRetryCatalog = onRetryCatalog,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    VideoOutput(
                        state = uiState,
                        onDownload = onDownload,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(innerPadding).fillMaxSize(),
                state = rememberLazyListState(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    VideoForm(
                        state = uiState,
                        onPromptChange = onPromptChange,
                        onModelSelect = onModelSelect,
                        onParameterChange = onParameterChange,
                        onGenerate = onGenerate,
                        onStop = onStop,
                        onRetryCatalog = onRetryCatalog,
                    )
                }
                item {
                    VideoOutput(
                        state = uiState,
                        onDownload = onDownload,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VideoForm(
    state: VideoGenerationUiState,
    onPromptChange: (String) -> Unit,
    onModelSelect: (String) -> Unit,
    onParameterChange: (String, String) -> Unit,
    onGenerate: () -> Unit,
    onStop: () -> Unit,
    onRetryCatalog: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when {
            state.catalogLoading -> LoadingIndicator(
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            state.catalogError != null -> {
                Text(
                    text = videoCatalogErrorText(state.catalogError),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = onRetryCatalog) {
                    Text(stringResource(R.string.retry))
                }
            }
            state.models.isEmpty() -> Text(
                text = stringResource(R.string.video_no_models),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                VideoModelMenu(
                    models = state.models,
                    selectedModel = state.selectedModel,
                    enabled = !state.isActive,
                    onModelSelect = onModelSelect,
                )
                OutlinedTextField(
                    value = state.prompt,
                    onValueChange = onPromptChange,
                    enabled = !state.isActive,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.video_prompt)) },
                    minLines = 3,
                    shape = OutlinedTextFieldDefaults.roundedShape,
                )
                state.parameters.forEach { (name, descriptor) ->
                    VideoParameterControl(
                        name = name,
                        descriptor = descriptor,
                        value = state.parameterValues[name].orEmpty(),
                        enabled = !state.isActive,
                        onValueChange = { value -> onParameterChange(name, value) },
                    )
                }
                if (state.isActive) {
                    OutlinedButton(
                        onClick = onStop,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.stop))
                    }
                } else {
                    Button(
                        onClick = onGenerate,
                        enabled = state.selectedModel != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.video_generate))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VideoModelMenu(
    models: List<OpenRouterModel>,
    selectedModel: OpenRouterModel?,
    enabled: Boolean,
    onModelSelect: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.video_model),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = selectedModel?.let(::modelDisplayName)
                        ?: stringResource(R.string.select_model),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(painterResource(R.drawable.ic_expand_more), contentDescription = null)
            }
            DropdownMenuPopup(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                    models.forEachIndexed { index, model ->
                        CheckableDropdownMenuItem(
                            text = { Text(modelDisplayName(model)) },
                            checked = model.id == selectedModel?.id,
                            onCheckedChange = {
                                expanded = false
                                onModelSelect(model.id)
                            },
                            shapes = MenuDefaults.itemShape(index, models.size),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoParameterControl(
    name: String,
    descriptor: ParameterDescriptor,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    val options = videoParameterOptions(name, descriptor)
    if (options.isNotEmpty()) {
        VideoParameterMenu(
            name = name,
            options = options,
            value = value,
            defaultLabel = videoParameterDefaultLabel(name, descriptor),
            enabled = enabled,
            onValueChange = onValueChange,
        )
    } else {
        val numeric = descriptor.type.lowercase() in NumericParameterTypes
        val integer = descriptor.type.equals("integer", ignoreCase = true)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(videoParameterLabel(name)) },
            supportingText = {
                videoParameterDefaultLabel(name, descriptor)?.let { default ->
                    Text(stringResource(R.string.video_parameter_default, default))
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = when {
                    integer -> KeyboardType.Number
                    numeric -> KeyboardType.Decimal
                    else -> KeyboardType.Text
                },
            ),
            shape = OutlinedTextFieldDefaults.roundedShape,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VideoParameterMenu(
    name: String,
    options: List<VideoParameterOption>,
    value: String,
    defaultLabel: String?,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    var expanded by rememberSaveable(name) { mutableStateOf(false) }
    val selectedValue = value.takeIf { it.isNotEmpty() }
    val selectedLabel = videoParameterValueLabel(VideoParameterOption(selectedValue))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(
                        R.string.video_parameter_value,
                        videoParameterLabel(name),
                        selectedLabel,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(painterResource(R.drawable.ic_expand_more), contentDescription = null)
            }
            DropdownMenuPopup(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                    options.forEachIndexed { index, option ->
                        CheckableDropdownMenuItem(
                            text = { Text(videoParameterValueLabel(option)) },
                            checked = option.rawValue == selectedValue,
                            onCheckedChange = {
                                expanded = false
                                onValueChange(option.rawValue.orEmpty())
                            },
                            shapes = MenuDefaults.itemShape(index, options.size),
                        )
                    }
                }
            }
        }
        if (defaultLabel != null) {
            Text(
                text = stringResource(R.string.video_parameter_default, defaultLabel),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VideoOutput(
    state: VideoGenerationUiState,
    onDownload: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.error?.let { error ->
            Text(
                text = videoGenerationErrorText(error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        when (state.phase) {
            VideoGenerationPhase.Submitting -> {
                Text(
                    text = stringResource(R.string.video_submitting),
                    style = MaterialTheme.typography.bodyMedium,
                )
                LoadingIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            VideoGenerationPhase.Polling -> {
                Text(
                    text = stringResource(
                        if (state.jobStatus == VideoJobStatus.pending) {
                            R.string.video_status_pending
                        } else {
                            R.string.video_status_generating
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                val progress = state.progress
                if (progress == null) {
                    LoadingIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                } else {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            VideoGenerationPhase.Downloading -> {
                Text(
                    text = stringResource(R.string.video_downloading),
                    style = MaterialTheme.typography.bodyMedium,
                )
                LoadingIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            VideoGenerationPhase.Completed -> {
                state.outputReference?.let { reference ->
                    SentVideo(
                        reference = reference,
                        preview = null,
                        size = null,
                        modifier = Modifier.fillMaxWidth(),
                        contentDescription = stringResource(R.string.generated_video_description),
                    )
                    OutlinedButton(
                        onClick = { onDownload(reference) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(painterResource(R.drawable.ic_download), contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.download_video))
                    }
                }
            }
            VideoGenerationPhase.Idle -> Unit
        }
        if (state.isActive) {
            state.statusDetail?.let { detail ->
                Text(
                    text = videoStatusDetailText(detail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val NumericParameterTypes = setOf("integer", "number", "range", "float", "double")
