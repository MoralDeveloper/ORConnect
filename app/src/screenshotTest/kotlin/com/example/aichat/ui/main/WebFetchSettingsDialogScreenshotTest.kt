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
import com.example.aichat.data.settings.DefaultWebFetchMaxContentTokens
import com.example.aichat.data.settings.DefaultWebFetchMaxUses
import com.example.aichat.data.settings.WebFetchEngine
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebFetchSettingsDefaultPortrait() {
    AIChatTheme {
        WebFetchSettingsOnScreen(engine = WebFetchEngine.Exa, engineMenuOpen = false)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebFetchSettingsCustomLimitsPortrait() {
    AIChatTheme {
        WebFetchSettingsOnScreen(
            engine = WebFetchEngine.Exa,
            engineMenuOpen = false,
            maxUses = 3,
            maxContentTokens = 20000,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebFetchSettingsErrorPortrait() {
    AIChatTheme {
        WebFetchSettingsOnScreen(
            engine = WebFetchEngine.Exa,
            engineMenuOpen = false,
            maxUses = 0,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891, fontScale = 2f)
@Composable
fun WebFetchSettingsLargeFontPortrait() {
    AIChatTheme {
        WebFetchSettingsOnScreen(
            engine = WebFetchEngine.Exa,
            engineMenuOpen = false,
            maxUses = 3,
            maxContentTokens = 20000,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebFetchSettingsEngineMenuOpenPortrait() {
    AIChatTheme {
        WebFetchSettingsOnScreen(
            engine = WebFetchEngine.OpenRouter,
            engineMenuOpen = true,
            nativeFetchAvailable = true,
        )
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun WebFetchSettingsEngineMenuWithoutNativePortrait() {
    AIChatTheme {
        WebFetchSettingsOnScreen(engine = WebFetchEngine.Exa, engineMenuOpen = true, nativeFetchAvailable = false)
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun WebFetchSettingsDefaultLandscape() {
    AIChatTheme {
        WebFetchSettingsOnScreen(engine = WebFetchEngine.Parallel, engineMenuOpen = false)
    }
}

// Shows the dialog body on a dialog-coloured surface, centred, as the dialog does on screen.
@Composable
private fun WebFetchSettingsOnScreen(
    engine: WebFetchEngine,
    engineMenuOpen: Boolean,
    nativeFetchAvailable: Boolean = false,
    maxUses: Int = DefaultWebFetchMaxUses,
    maxContentTokens: Int = DefaultWebFetchMaxContentTokens,
) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
        ) {
            Box(modifier = Modifier.padding(24.dp)) {
                WebFetchSettingsContent(
                    engine = engine,
                    nativeFetchAvailable = nativeFetchAvailable,
                    maxUses = maxUses,
                    maxContentTokens = maxContentTokens,
                    engineMenuOpen = engineMenuOpen,
                    onEngineMenuOpenChange = {},
                    onEngineSelect = {},
                    onMaxUsesChange = {},
                    onMaxContentTokensChange = {},
                )
            }
        }
    }
}
