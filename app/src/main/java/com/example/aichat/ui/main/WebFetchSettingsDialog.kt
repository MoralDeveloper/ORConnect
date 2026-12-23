package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.settings.DefaultWebFetchEngine
import com.example.aichat.data.settings.DefaultWebFetchMaxContentTokens
import com.example.aichat.data.settings.DefaultWebFetchMaxUses
import com.example.aichat.data.settings.WebFetchEngine
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.coroutines.flow.drop

// Space between the sections of the dialog, and between a field's label and its control.
private val WebFetchDialogSectionGap = 16.dp
private val WebFetchDialogLabelGap = 8.dp

// The count field is at least 48dp, the minimum touch target, and grows with larger font sizes. The 24dp text line
// with 4dp above and below it fits in 48dp at the default font size.
private val CountFieldMinHeight = 48.dp
private val CountFieldVerticalPadding = 4.dp

// The most digits a count field accepts, so every count it accepts fits in an Int.
private const val MaxCountDigits = 9

/**
 * The dialog opened by the arrow on the Web Fetch row. It holds the engine web fetch runs with, the most fetches one
 * request makes, and the longest content one fetch returns. Each change is saved as it is made, so closing the dialog
 * keeps it. [nativeFetchAvailable] says whether the model runs web fetch itself, which decides if the Native engine is
 * offered.
 */
@Composable
fun WebFetchSettingsDialog(
    engine: WebFetchEngine,
    nativeFetchAvailable: Boolean,
    maxUses: Int,
    maxContentTokens: Int,
    onEngineSelect: (WebFetchEngine) -> Unit,
    onMaxUsesChange: (Int) -> Unit,
    onMaxContentTokensChange: (Int) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var engineMenuOpen by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.web_fetch)) },
        text = {
            WebFetchSettingsContent(
                engine = engine,
                nativeFetchAvailable = nativeFetchAvailable,
                maxUses = maxUses,
                maxContentTokens = maxContentTokens,
                engineMenuOpen = engineMenuOpen,
                onEngineMenuOpenChange = { engineMenuOpen = it },
                onEngineSelect = onEngineSelect,
                onMaxUsesChange = onMaxUsesChange,
                onMaxContentTokensChange = onMaxContentTokensChange,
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
 * The body of the web fetch settings dialog: the engine button, the max fetches field, and the max content tokens
 * field. [engineMenuOpen] says whether the engine menu is showing, and the fields keep only their own typed text, so
 * screenshot tests can show each state.
 */
@Composable
internal fun WebFetchSettingsContent(
    engine: WebFetchEngine,
    nativeFetchAvailable: Boolean,
    maxUses: Int,
    maxContentTokens: Int,
    engineMenuOpen: Boolean,
    onEngineMenuOpenChange: (Boolean) -> Unit,
    onEngineSelect: (WebFetchEngine) -> Unit,
    onMaxUsesChange: (Int) -> Unit,
    onMaxContentTokensChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(WebFetchDialogSectionGap)) {
        Column {
            Text(
                text = stringResource(R.string.web_fetch_engine),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(WebFetchDialogLabelGap))
            EngineButton(
                selected = engine,
                options = availableFetchEngines(nativeFetchAvailable),
                labelRes = WebFetchEngine::labelRes,
                menuOpen = engineMenuOpen,
                onMenuOpenChange = onEngineMenuOpenChange,
                onEngineSelect = onEngineSelect,
            )
        }
        CountField(
            labelRes = R.string.web_fetch_max_uses,
            value = maxUses,
            default = DefaultWebFetchMaxUses,
            onValueChange = onMaxUsesChange,
        )
        CountField(
            labelRes = R.string.web_fetch_max_content_tokens,
            value = maxContentTokens,
            default = DefaultWebFetchMaxContentTokens,
            onValueChange = onMaxContentTokensChange,
        )
    }
}

/** The engines the menu offers. Native fetch is offered only when the model runs web fetch itself. */
private fun availableFetchEngines(nativeFetchAvailable: Boolean): List<WebFetchEngine> =
    WebFetchEngine.entries.filter { it != WebFetchEngine.Native || nativeFetchAvailable }

/**
 * A field for a count the request uses. It is empty when [value] is [default], and [default] shows as its placeholder,
 * so an empty field means the default. A count of at least 1 is passed to [onValueChange] as it is typed, and an empty
 * field passes [default]. A count below 1 is shown as an error and is not passed on. The field starts with [value], and
 * the first value is not saved again.
 */
@Composable
private fun CountField(
    @StringRes labelRes: Int,
    value: Int,
    default: Int,
    onValueChange: (Int) -> Unit,
) {
    val state = rememberTextFieldState(initialText = if (value == default) "" else value.toString())
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(state) {
        // Skip the initial text so opening the dialog does not save the value again.
        snapshotFlow { state.text.toString().toCount(default) }
            .drop(1)
            .collect { count -> if (count != null) currentOnValueChange(count) }
    }
    val valid = state.text.toString().toCount(default) != null
    val label = stringResource(labelRes)
    val errorText = stringResource(R.string.web_fetch_count_minimum)
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            // The field is named by the label below, so TalkBack does not read the label twice.
            modifier = Modifier.clearAndSetSemantics {},
        )
        Spacer(Modifier.height(WebFetchDialogLabelGap))
        OutlinedTextField(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = CountFieldMinHeight)
                .semantics {
                    // Names the field by its label and reads the count it holds. An empty field holds the default.
                    contentDescription = "$label, ${state.text.toString().ifEmpty { default.toString() }}"
                    if (!valid) error(errorText)
                },
            textStyle = MaterialTheme.typography.bodyLarge,
            lineLimits = TextFieldLineLimits.SingleLine,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = CountFieldVerticalPadding),
            inputTransformation = DigitsOnly,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            placeholder = {
                Text(
                    text = default.toString(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // The field's description already gives the default, so TalkBack does not read it again.
                    modifier = Modifier.clearAndSetSemantics {},
                )
            },
            isError = !valid,
            // The engine button above draws its border in outlineVariant, so the count fields match it at rest. Focus and
            // error keep their own colors.
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
            supportingText = if (valid) null else { { Text(errorText) } },
        )
    }
}

/** Rejects any change that would leave a character other than 0 to 9, or more digits than [MaxCountDigits]. */
private val DigitsOnly = InputTransformation {
    val typed = asCharSequence()
    if (typed.length > MaxCountDigits || typed.any { it !in '0'..'9' }) revertAllChanges()
}

/**
 * The count the text stands for: [default] when the text is empty, and the number otherwise. Null when the number is
 * below 1.
 */
private fun String.toCount(default: Int): Int? {
    if (isEmpty()) return default
    return toIntOrNull()?.takeIf { it >= 1 }
}

@StringRes
internal fun WebFetchEngine.labelRes(): Int = when (this) {
    WebFetchEngine.Auto -> R.string.web_fetch_engine_auto
    WebFetchEngine.Native -> R.string.web_fetch_engine_native
    WebFetchEngine.Exa -> R.string.web_fetch_engine_exa
    WebFetchEngine.Firecrawl -> R.string.web_fetch_engine_firecrawl
    WebFetchEngine.Parallel -> R.string.web_fetch_engine_parallel
    WebFetchEngine.OpenRouter -> R.string.web_fetch_engine_openrouter
}

@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun WebFetchSettingsContentPreview() {
    AIChatTheme {
        Box(modifier = Modifier.padding(24.dp)) {
            WebFetchSettingsContent(
                engine = DefaultWebFetchEngine,
                nativeFetchAvailable = false,
                maxUses = DefaultWebFetchMaxUses,
                maxContentTokens = DefaultWebFetchMaxContentTokens,
                engineMenuOpen = false,
                onEngineMenuOpenChange = {},
                onEngineSelect = {},
                onMaxUsesChange = {},
                onMaxContentTokensChange = {},
            )
        }
    }
}
