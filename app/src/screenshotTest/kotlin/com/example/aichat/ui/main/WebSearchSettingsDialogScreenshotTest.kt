package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.data.settings.DefaultWebSearchContextSize
import com.example.aichat.data.settings.DefaultWebSearchMode
import com.example.aichat.data.settings.WebSearchContextSize
import com.example.aichat.data.settings.WebSearchEngine
import com.example.aichat.data.settings.WebSearchMode
import com.example.aichat.data.settings.WebSearchModeCatalog
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebSearchSettingsDefaultPortrait() {
    AIChatTheme {
        WebSearchSettingsOnScreen(engine = WebSearchEngine.Exa, maxResults = 5, engineMenuOpen = false)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebSearchSettingsEngineMenuOpenPortrait() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Parallel,
            maxResults = 12,
            engineMenuOpen = true,
            nativeSearchAvailable = true,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebSearchSettingsEngineMenuWithoutNativePortrait() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Exa,
            maxResults = 5,
            engineMenuOpen = true,
            nativeSearchAvailable = false,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebSearchSettingsModeMenuOpenPortrait() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Exa,
            mode = WebSearchMode.Auto,
            maxResults = 5,
            engineMenuOpen = false,
            modeMenuOpen = true,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebSearchSettingsRuntimeModeMenuOpenPortrait() {
    val runtimeMode = WebSearchMode("ultra-deep")
    val modeCatalog = WebSearchModeCatalog(
        mapOf(
            WebSearchEngine.Exa.apiValue to WebSearchModeCatalog.EngineModes(
                modes = listOf(WebSearchMode.Auto, runtimeMode),
                defaultMode = WebSearchMode.Auto,
            ),
        ),
    )
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Exa,
            mode = runtimeMode,
            modeCatalog = modeCatalog,
            maxResults = 5,
            engineMenuOpen = false,
            modeMenuOpen = true,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun WebSearchSettingsModeMenuOpenLandscape() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Exa,
            mode = WebSearchMode.Auto,
            maxResults = 5,
            engineMenuOpen = false,
            modeMenuOpen = true,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebSearchSettingsContextSizeMenuOpenPortrait() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Exa,
            contextSize = WebSearchContextSize.Medium,
            maxResults = 5,
            engineMenuOpen = false,
            contextSizeMenuOpen = true,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun WebSearchSettingsContextSizeMenuOpenLandscape() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Exa,
            contextSize = WebSearchContextSize.Medium,
            maxResults = 5,
            engineMenuOpen = false,
            contextSizeMenuOpen = true,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebSearchSettingsNativeWithoutContextSizePortrait() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Native,
            maxResults = 5,
            engineMenuOpen = false,
            nativeSearchAvailable = true,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun WebSearchSettingsFirecrawlWithoutContextSizeLandscape() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Firecrawl,
            maxResults = 5,
            engineMenuOpen = false,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebSearchSettingsResultsPerSearchOutOfRangePortrait() {
    AIChatTheme {
        WebSearchSettingsOnScreen(engine = WebSearchEngine.Exa, maxResults = 26, engineMenuOpen = false)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebSearchSettingsMaxSearchesEmptyPortrait() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Exa,
            maxResults = 5,
            engineMenuOpen = false,
            maxSearches = null,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun WebSearchSettingsMaxSearchesEmptyLandscape() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Exa,
            maxResults = 5,
            engineMenuOpen = false,
            maxSearches = null,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebSearchSettingsTotalResultsLimitEmptyPortrait() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Exa,
            maxResults = 5,
            engineMenuOpen = false,
            totalResultsLimit = null,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun WebSearchSettingsTotalResultsLimitEmptyLandscape() {
    AIChatTheme {
        WebSearchSettingsOnScreen(
            engine = WebSearchEngine.Exa,
            maxResults = 5,
            engineMenuOpen = false,
            totalResultsLimit = null,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun WebSearchSettingsDefaultLandscape() {
    AIChatTheme {
        WebSearchSettingsOnScreen(engine = WebSearchEngine.Perplexity, maxResults = 20, engineMenuOpen = false)
    }
}

// Shows the dialog body on a dialog-coloured surface, centred, as the dialog does on screen.
@Composable
private fun WebSearchSettingsOnScreen(
    engine: WebSearchEngine,
    mode: WebSearchMode = DefaultWebSearchMode,
    modeCatalog: WebSearchModeCatalog = WebSearchModeCatalog.Fallback,
    contextSize: WebSearchContextSize = DefaultWebSearchContextSize,
    maxResults: Int,
    engineMenuOpen: Boolean,
    modeMenuOpen: Boolean = false,
    contextSizeMenuOpen: Boolean = false,
    nativeSearchAvailable: Boolean = false,
    maxSearches: Int? = 5,
    totalResultsLimit: Int? = 50,
) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
        ) {
            Box(modifier = Modifier.padding(24.dp)) {
                WebSearchSettingsContent(
                    engine = engine,
                    mode = modeCatalog.resolveMode(engine, mode),
                    modeOptions = modeCatalog.modesFor(engine),
                    contextSize = contextSize,
                    maxSearches = maxSearches,
                    maxResults = maxResults,
                    totalResultsLimit = totalResultsLimit,
                    nativeSearchAvailable = nativeSearchAvailable,
                    engineMenuOpen = engineMenuOpen,
                    modeMenuOpen = modeMenuOpen,
                    contextSizeMenuOpen = contextSizeMenuOpen,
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
}
