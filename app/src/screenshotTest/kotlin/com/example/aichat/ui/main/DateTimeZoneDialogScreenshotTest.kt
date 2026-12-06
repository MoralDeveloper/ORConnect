package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun DateTimeZoneDeviceSelectedPortrait() {
    AIChatTheme {
        DateTimeZoneOnScreen(selectedZone = null, query = "")
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
fun DateTimeZoneSearchedPortrait() {
    AIChatTheme {
        DateTimeZoneOnScreen(selectedZone = "America/New_York", query = "new_york")
    }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 891, heightDp = 411)
@Composable
fun DateTimeZoneDeviceSelectedLandscape() {
    AIChatTheme {
        DateTimeZoneOnScreen(selectedZone = null, query = "")
    }
}

// Shows the dialog body on a dialog-coloured surface, centred, as the dialog does on screen.
@Composable
private fun DateTimeZoneOnScreen(selectedZone: String?, query: String) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            modifier = Modifier.widthIn(min = 280.dp, max = 560.dp),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                DateTimeZoneContent(
                    selectedZone = selectedZone,
                    onZoneSelect = {},
                    initialQuery = query,
                )
            }
        }
    }
}
