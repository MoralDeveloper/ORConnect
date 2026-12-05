package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.settings.DefaultWebSearchEngine
import com.example.aichat.data.settings.DefaultWebSearchMaxResults
import com.example.aichat.data.settings.MaxWebSearchResults
import com.example.aichat.data.settings.MinWebSearchResults
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.coroutines.flow.drop

// Space between the two fields in the dialog, and between a field's label and its control.
private val WebSearchDialogSectionGap = 16.dp
private val WebSearchDialogLabelGap = 8.dp

// The most results a search can ask for has two digits, so the field stops accepting a third.
private const val MaxResultsDigits = 2

/**
 * The dialog opened by the arrow on the Web Search row. It holds the engine web search runs with and how many results
 * each search asks for. Each change is saved as it is made, so closing the dialog keeps it. [nativeSearchAvailable]
 * says whether the model runs web search natively, which decides if the Native engine is offered.
 */
@Composable
fun WebSearchSettingsDialog(
    engine: WebSearchEngine,
    maxResults: Int,
    nativeSearchAvailable: Boolean,
    onEngineSelect: (WebSearchEngine) -> Unit,
    onMaxResultsChange: (Int) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var engineMenuOpen by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.web_search)) },
        text = {
            WebSearchSettingsContent(
                engine = engine,
                maxResults = maxResults,
                nativeSearchAvailable = nativeSearchAvailable,
                engineMenuOpen = engineMenuOpen,
                onEngineMenuOpenChange = { engineMenuOpen = it },
                onEngineSelect = onEngineSelect,
                onMaxResultsChange = onMaxResultsChange,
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
 * The body of the web search settings dialog: the engine button and the max results field. [engineMenuOpen] says
 * whether the engine menu is showing, and the field keeps only its own typed text, so screenshot tests can show each
 * state. A count outside the allowed range is shown as an error and is not passed to [onMaxResultsChange].
 */
@Composable
internal fun WebSearchSettingsContent(
    engine: WebSearchEngine,
    maxResults: Int,
    nativeSearchAvailable: Boolean,
    engineMenuOpen: Boolean,
    onEngineMenuOpenChange: (Boolean) -> Unit,
    onEngineSelect: (WebSearchEngine) -> Unit,
    onMaxResultsChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(WebSearchDialogSectionGap)) {
        Column {
            Text(
                text = stringResource(R.string.web_search_engine),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(WebSearchDialogLabelGap))
            EngineButton(
                engine = engine,
                nativeSearchAvailable = nativeSearchAvailable,
                menuOpen = engineMenuOpen,
                onMenuOpenChange = onEngineMenuOpenChange,
                onEngineSelect = onEngineSelect,
            )
        }
        MaxResultsField(
            maxResults = maxResults,
            onMaxResultsChange = onMaxResultsChange,
        )
    }
}

/**
 * Shows the current engine on a button. Tapping it opens a Material 3 Expressive menu of the engines offered, with a
 * check on the current one. Picking an engine closes the menu and passes the choice to [onEngineSelect].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EngineButton(
    engine: WebSearchEngine,
    nativeSearchAvailable: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onEngineSelect: (WebSearchEngine) -> Unit,
) {
    val engines = availableEngines(nativeSearchAvailable)
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { onMenuOpenChange(true) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(engine.labelRes()),
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.weight(1f))
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = null,
            )
        }
        DropdownMenuPopup(
            expanded = menuOpen,
            onDismissRequest = { onMenuOpenChange(false) },
        ) {
            DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                engines.forEachIndexed { index, option ->
                    CheckableDropdownMenuItem(
                        text = { Text(stringResource(option.labelRes())) },
                        checked = option == engine,
                        onCheckedChange = {
                            onMenuOpenChange(false)
                            onEngineSelect(option)
                        },
                        shapes = MenuDefaults.itemShape(index, engines.size),
                    )
                }
            }
        }
    }
}

/** The engines the menu offers. Native search is offered only when the model runs web search itself. */
private fun availableEngines(nativeSearchAvailable: Boolean): List<WebSearchEngine> =
    WebSearchEngine.entries.filter { it != WebSearchEngine.Native || nativeSearchAvailable }

/**
 * A text field that accepts only digits, up to [MaxResultsDigits] of them. Each count that is in range is passed to
 * [onMaxResultsChange] as it is typed. The field starts with [maxResults], and the first value is not saved again.
 */
@Composable
private fun MaxResultsField(
    maxResults: Int,
    onMaxResultsChange: (Int) -> Unit,
) {
    val state = rememberTextFieldState(initialText = maxResults.toString())
    val currentOnMaxResultsChange by rememberUpdatedState(onMaxResultsChange)
    LaunchedEffect(state) {
        // Skip the initial text so opening the dialog does not save the value again.
        snapshotFlow { state.text.toString().toResultCount() }
            .drop(1)
            .collect { count -> if (count != null) currentOnMaxResultsChange(count) }
    }
    val valid = state.text.toString().toResultCount() != null
    Column {
        Text(
            text = stringResource(R.string.web_search_max_results),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(WebSearchDialogLabelGap))
        OutlinedTextField(
            state = state,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodyLarge,
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = DigitsOnly,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = !valid,
            supportingText = if (valid) null else { { MaxResultsRangeHint() } },
        )
    }
}

@Composable
private fun MaxResultsRangeHint() {
    Text(stringResource(R.string.web_search_max_results_range, MaxWebSearchResults))
}

/** Rejects any change that would leave a character other than 0 to 9, or more digits than [MaxResultsDigits]. */
private val DigitsOnly = InputTransformation {
    val typed = asCharSequence()
    if (typed.length > MaxResultsDigits || typed.any { it !in '0'..'9' }) revertAllChanges()
}

/** The count typed in the field, or null when it is empty or outside the allowed range. */
private fun String.toResultCount(): Int? =
    toIntOrNull()?.takeIf { it in MinWebSearchResults..MaxWebSearchResults }

@StringRes
internal fun WebSearchEngine.labelRes(): Int = when (this) {
    WebSearchEngine.Auto -> R.string.web_search_engine_auto
    WebSearchEngine.Native -> R.string.web_search_engine_native
    WebSearchEngine.Exa -> R.string.web_search_engine_exa
    WebSearchEngine.Firecrawl -> R.string.web_search_engine_firecrawl
    WebSearchEngine.Parallel -> R.string.web_search_engine_parallel
    WebSearchEngine.Perplexity -> R.string.web_search_engine_perplexity
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun WebSearchSettingsContentPreview() {
    AIChatTheme {
        Box(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
            WebSearchSettingsContent(
                engine = DefaultWebSearchEngine,
                maxResults = DefaultWebSearchMaxResults,
                nativeSearchAvailable = false,
                engineMenuOpen = false,
                onEngineMenuOpenChange = {},
                onEngineSelect = {},
                onMaxResultsChange = {},
            )
        }
    }
}
