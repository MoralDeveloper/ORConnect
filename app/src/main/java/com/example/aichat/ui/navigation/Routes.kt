package com.example.aichat.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object MainRoute : NavKey

/** Settings, opened from the settings button on the main screen. */
@Serializable
data object SettingsRoute : NavKey

@Serializable
data object VideoRoute : NavKey
