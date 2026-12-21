package com.example.aichat.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.example.aichat.data.settings.DefaultWebFetchEngine
import com.example.aichat.data.settings.WebFetchEngine
import com.example.aichat.ui.theme.AIChatTheme

// Space between a field's label and its control.
private val WebFetchDialogLabelGap = 8.dp

/**
 * The dialog opened by the arrow on the Web Fetch row. It holds the engine web fetch runs with. Each change is saved as
 * it is made, so closing the dialog keeps it. [nativeFetchAvailable] says whether the model runs web fetch itself,
 * which decides if the Native engine is offered.
 */
@Composable
fun WebFetchSettingsDialog(
    engine: WebFetchEngine,
    nativeFetchAvailable: Boolean,
    onEngineSelect: (WebFetchEngine) -> Unit,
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
                engineMenuOpen = engineMenuOpen,
                onEngineMenuOpenChange = { engineMenuOpen = it },
                onEngineSelect = onEngineSelect,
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
 * The body of the web fetch settings dialog: the engine button. [engineMenuOpen] says whether the engine menu is
 * showing, so screenshot tests can show each state.
 */
@Composable
internal fun WebFetchSettingsContent(
    engine: WebFetchEngine,
    nativeFetchAvailable: Boolean,
    engineMenuOpen: Boolean,
    onEngineMenuOpenChange: (Boolean) -> Unit,
    onEngineSelect: (WebFetchEngine) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(WebFetchDialogLabelGap)) {
        Text(
            text = stringResource(R.string.web_fetch_engine),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        EngineButton(
            selected = engine,
            options = availableFetchEngines(nativeFetchAvailable),
            labelRes = WebFetchEngine::labelRes,
            menuOpen = engineMenuOpen,
            onMenuOpenChange = onEngineMenuOpenChange,
            onEngineSelect = onEngineSelect,
        )
    }
}

/** The engines the menu offers. Native fetch is offered only when the model runs web fetch itself. */
private fun availableFetchEngines(nativeFetchAvailable: Boolean): List<WebFetchEngine> =
    WebFetchEngine.entries.filter { it != WebFetchEngine.Native || nativeFetchAvailable }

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
                engineMenuOpen = false,
                onEngineMenuOpenChange = {},
                onEngineSelect = {},
            )
        }
    }
}
