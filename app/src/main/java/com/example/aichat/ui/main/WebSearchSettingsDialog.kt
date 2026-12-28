package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.settings.DefaultWebSearchContextSize
import com.example.aichat.data.settings.DefaultWebSearchEngine
import com.example.aichat.data.settings.DefaultWebSearchMaxResults
import com.example.aichat.data.settings.DefaultWebSearchMaxSearches
import com.example.aichat.data.settings.DefaultWebSearchMode
import com.example.aichat.data.settings.DefaultWebSearchTotalResultsLimit
import com.example.aichat.data.settings.MaxWebSearchResults
import com.example.aichat.data.settings.MinWebSearchMaxSearches
import com.example.aichat.data.settings.MinWebSearchResults
import com.example.aichat.data.settings.MinWebSearchTotalResultsLimit
import com.example.aichat.data.settings.WebSearchContextSize
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.data.settings.WebSearchMode
import com.example.aichat.data.settings.WebSearchModeCatalog
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.coroutines.flow.drop

// Space between the fields in the dialog, and between a field's label and its control.
private val WebSearchDialogSectionGap = 16.dp
private val WebSearchDialogLabelGap = 8.dp

private const val MaxSearchesDigits = 10
private const val MaxResultsDigits = 2
private const val MaxTotalResultsDigits = 10

/**
 * The dialog opened by the arrow on the Web Search row. It holds the engine web search runs with, the maximum number
 * of searches, how many results each search asks for, and the total results limit. Each change is saved as it is made,
 * so closing the dialog keeps it. [nativeSearchAvailable] says whether the model runs web search natively, which
 * decides if the Native engine is offered.
 */
@Composable
fun WebSearchSettingsDialog(
    engine: WebSearchEngine,
    mode: WebSearchMode?,
    modeOptions: List<WebSearchMode> = WebSearchModeCatalog.Fallback.modesFor(engine),
    contextSize: WebSearchContextSize,
    maxSearches: Int,
    maxResults: Int,
    totalResultsLimit: Int,
    nativeSearchAvailable: Boolean,
    onEngineSelect: (WebSearchEngine) -> Unit,
    onModeSelect: (WebSearchMode) -> Unit,
    onContextSizeChange: (WebSearchContextSize) -> Unit,
    onMaxSearchesChange: (Int) -> Unit,
    onMaxResultsChange: (Int) -> Unit,
    onTotalResultsLimitChange: (Int) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var engineMenuOpen by rememberSaveable { mutableStateOf(false) }
    var modeMenuOpen by rememberSaveable { mutableStateOf(false) }
    var contextSizeMenuOpen by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.web_search)) },
        text = {
            WebSearchSettingsContent(
                engine = engine,
                mode = mode,
                modeOptions = modeOptions,
                contextSize = contextSize,
                maxSearches = maxSearches,
                maxResults = maxResults,
                totalResultsLimit = totalResultsLimit,
                nativeSearchAvailable = nativeSearchAvailable,
                engineMenuOpen = engineMenuOpen,
                modeMenuOpen = modeMenuOpen,
                contextSizeMenuOpen = contextSizeMenuOpen,
                onEngineMenuOpenChange = {
                    engineMenuOpen = it
                    if (it) {
                        modeMenuOpen = false
                        contextSizeMenuOpen = false
                    }
                },
                onModeMenuOpenChange = {
                    modeMenuOpen = it
                    if (it) {
                        engineMenuOpen = false
                        contextSizeMenuOpen = false
                    }
                },
                onContextSizeMenuOpenChange = {
                    contextSizeMenuOpen = it
                    if (it) {
                        engineMenuOpen = false
                        modeMenuOpen = false
                    }
                },
                onEngineSelect = onEngineSelect,
                onModeSelect = onModeSelect,
                onContextSizeChange = onContextSizeChange,
                onMaxSearchesChange = onMaxSearchesChange,
                onMaxResultsChange = onMaxResultsChange,
                onTotalResultsLimitChange = onTotalResultsLimitChange,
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
 * The body of the web search settings dialog: the engine button and the count fields. [engineMenuOpen] says
 * whether the engine menu is showing, and the fields keep only their own typed text, so screenshot tests can show each
 * state. A count outside the allowed range is shown as an error and is not passed to its callback.
 */
@Composable
internal fun WebSearchSettingsContent(
    engine: WebSearchEngine,
    mode: WebSearchMode?,
    modeOptions: List<WebSearchMode> = WebSearchModeCatalog.Fallback.modesFor(engine),
    contextSize: WebSearchContextSize,
    maxSearches: Int?,
    maxResults: Int,
    totalResultsLimit: Int?,
    nativeSearchAvailable: Boolean,
    engineMenuOpen: Boolean,
    modeMenuOpen: Boolean,
    contextSizeMenuOpen: Boolean,
    onEngineMenuOpenChange: (Boolean) -> Unit,
    onModeMenuOpenChange: (Boolean) -> Unit,
    onContextSizeMenuOpenChange: (Boolean) -> Unit,
    onEngineSelect: (WebSearchEngine) -> Unit,
    onModeSelect: (WebSearchMode) -> Unit,
    onContextSizeChange: (WebSearchContextSize) -> Unit,
    onMaxSearchesChange: (Int) -> Unit,
    onMaxResultsChange: (Int) -> Unit,
    onTotalResultsLimitChange: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(WebSearchDialogSectionGap),
    ) {
        Column {
            Text(
                text = stringResource(R.string.web_search_engine),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(WebSearchDialogLabelGap))
            EngineButton(
                selected = engine,
                options = availableEngines(nativeSearchAvailable),
                label = { stringResource(it.labelRes()) },
                menuOpen = engineMenuOpen,
                onMenuOpenChange = onEngineMenuOpenChange,
                onEngineSelect = onEngineSelect,
            )
        }
        if (mode != null && modeOptions.isNotEmpty()) {
            Column {
                Text(
                    text = stringResource(R.string.web_search_mode),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(WebSearchDialogLabelGap))
                EngineButton(
                    selected = mode,
                    options = modeOptions,
                    label = { modeLabel(it) },
                    menuOpen = modeMenuOpen,
                    onMenuOpenChange = onModeMenuOpenChange,
                    onEngineSelect = onModeSelect,
                )
            }
        }
        if (engine.supportsContextSize) {
            Column {
                Text(
                    text = stringResource(R.string.web_search_context_size),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(WebSearchDialogLabelGap))
                EngineButton(
                    selected = contextSize,
                    options = WebSearchContextSize.entries.toList(),
                    label = { stringResource(it.labelRes()) },
                    menuOpen = contextSizeMenuOpen,
                    onMenuOpenChange = onContextSizeMenuOpenChange,
                    onEngineSelect = onContextSizeChange,
                )
            }
        }
        SearchCountField(
            labelRes = R.string.web_search_results_per_search,
            value = maxResults,
            minValue = MinWebSearchResults,
            maxValue = MaxWebSearchResults,
            maxDigits = MaxResultsDigits,
            errorText = stringResource(
                R.string.web_search_results_per_search_range,
                MinWebSearchResults,
                MaxWebSearchResults,
            ),
            onValueChange = onMaxResultsChange,
        )
        SearchCountField(
            labelRes = R.string.web_search_total_results_limit,
            value = totalResultsLimit,
            minValue = MinWebSearchTotalResultsLimit,
            maxValue = Int.MAX_VALUE,
            maxDigits = MaxTotalResultsDigits,
            errorText = stringResource(
                R.string.web_search_total_results_limit_range,
                MinWebSearchTotalResultsLimit,
                Int.MAX_VALUE,
            ),
            onValueChange = onTotalResultsLimitChange,
        )
        SearchCountField(
            labelRes = R.string.web_search_max_searches,
            value = maxSearches,
            minValue = MinWebSearchMaxSearches,
            maxValue = Int.MAX_VALUE,
            maxDigits = MaxSearchesDigits,
            errorText = stringResource(
                R.string.web_search_max_searches_range,
                MinWebSearchMaxSearches,
                Int.MAX_VALUE,
            ),
            onValueChange = onMaxSearchesChange,
        )
    }
}

/** The engines the menu offers. Native search is offered only when the model runs web search itself. */
private fun availableEngines(nativeSearchAvailable: Boolean): List<WebSearchEngine> =
    WebSearchEngine.entries.filter { it != WebSearchEngine.Native || nativeSearchAvailable }

/**
 * A text field that accepts only digits, up to [maxDigits] of them. Each count that is in range is passed to
 * [onValueChange] as it is typed. The field starts with [value], and the first value is not saved again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchCountField(
    @StringRes labelRes: Int,
    value: Int?,
    minValue: Int,
    maxValue: Int,
    maxDigits: Int,
    errorText: String,
    onValueChange: (Int) -> Unit,
) {
    val state = rememberTextFieldState(initialText = value?.toString().orEmpty())
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(state) {
        // Skip the initial text so opening the dialog does not save the value again.
        snapshotFlow { state.text.toString().toCount(minValue, maxValue) }
            .drop(1)
            .collect { count -> if (count != null) currentOnValueChange(count) }
    }
    val valid = state.text.toString().toCount(minValue, maxValue) != null
    val label = stringResource(labelRes)
    OutlinedTextField(
        state = state,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "$label, ${state.text}"
                if (!valid) error(errorText)
            },
        textStyle = MaterialTheme.typography.bodyLarge,
        label = { Text(label) },
        labelPosition = TextFieldLabelPosition.Inside(),
        lineLimits = TextFieldLineLimits.SingleLine,
        inputTransformation = remember(maxDigits) { digitsOnly(maxDigits) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = !valid,
        supportingText = if (valid) null else { { Text(errorText) } },
        shape = OutlinedTextFieldDefaults.roundedShape,
    )
}

/** Rejects any change that would leave a character other than 0 to 9, or more digits than [maxDigits]. */
private fun digitsOnly(maxDigits: Int) = InputTransformation {
    val typed = asCharSequence()
    if (typed.length > maxDigits || typed.any { it !in '0'..'9' }) revertAllChanges()
}

/** The count typed in the field, or null when it is empty or outside the allowed range. */
private fun String.toCount(minValue: Int, maxValue: Int): Int? =
    toIntOrNull()?.takeIf { it in minValue..maxValue }

@StringRes
internal fun WebSearchEngine.labelRes(): Int = when (this) {
    WebSearchEngine.Auto -> R.string.web_search_engine_auto
    WebSearchEngine.Native -> R.string.web_search_engine_native
    WebSearchEngine.Exa -> R.string.web_search_engine_exa
    WebSearchEngine.Firecrawl -> R.string.web_search_engine_firecrawl
    WebSearchEngine.Parallel -> R.string.web_search_engine_parallel
    WebSearchEngine.Perplexity -> R.string.web_search_engine_perplexity
}

@StringRes
internal fun WebSearchMode.labelRes(): Int? = when (apiValue) {
    "instant" -> R.string.web_search_mode_instant
    "fast" -> R.string.web_search_mode_fast
    "auto" -> R.string.web_search_mode_auto
    "deep-lite" -> R.string.web_search_mode_deep_lite
    "deep" -> R.string.web_search_mode_deep
    "deep-reasoning" -> R.string.web_search_mode_deep_reasoning
    "turbo" -> R.string.web_search_mode_turbo
    "basic" -> R.string.web_search_mode_basic
    "advanced" -> R.string.web_search_mode_advanced
    else -> null
}

@Composable
private fun modeLabel(mode: WebSearchMode): String {
    val labelRes = mode.labelRes()
    return if (labelRes != null) stringResource(labelRes) else mode.apiValue
}

@StringRes
internal fun WebSearchContextSize.labelRes(): Int = when (this) {
    WebSearchContextSize.Low -> R.string.web_search_context_size_low
    WebSearchContextSize.Medium -> R.string.web_search_context_size_medium
    WebSearchContextSize.High -> R.string.web_search_context_size_high
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun WebSearchSettingsContentPreview() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
            WebSearchSettingsContent(
                engine = DefaultWebSearchEngine,
                mode = DefaultWebSearchMode,
                contextSize = DefaultWebSearchContextSize,
                maxSearches = DefaultWebSearchMaxSearches,
                maxResults = DefaultWebSearchMaxResults,
                totalResultsLimit = DefaultWebSearchTotalResultsLimit,
                nativeSearchAvailable = false,
                engineMenuOpen = false,
                modeMenuOpen = false,
                contextSizeMenuOpen = false,
                onEngineMenuOpenChange = {},
                onModeMenuOpenChange = {},
                onContextSizeMenuOpenChange = {},
                onEngineSelect = {},
                onModeSelect = {},
                onContextSizeChange = {},
                onMaxSearchesChange = {},
                onMaxResultsChange = {},
                onTotalResultsLimitChange = {},
            )
        }
    }
}
