package com.example.aichat.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.example.aichat.R

// Google Sans Flex is a variable font, so each weight is selected through the wght axis.
// ROND is set to 100 so all text uses the font's fully rounded corners by default.
private val GoogleSansFlex = FontFamily(
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(400),
            FontVariation.Setting("ROND", 100f)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(500),
            FontVariation.Setting("ROND", 100f)
        )
    ),
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(600),
            FontVariation.Setting("ROND", 100f)
        )
    )
)

private fun TextStyle.withGoogleSansFlex(): TextStyle = copy(fontFamily = GoogleSansFlex)

private val DefaultTypography = Typography()

// Starts from the Material defaults so sizes, line heights and weights stay in sync with Material 3.
// Every Material text style uses Google Sans Flex so no text falls back to the system font.
val Typography = with(DefaultTypography) {
    Typography(
        displayLarge = displayLarge.withGoogleSansFlex(),
        displayMedium = displayMedium.withGoogleSansFlex(),
        displaySmall = displaySmall.withGoogleSansFlex(),
        headlineLarge = headlineLarge.withGoogleSansFlex(),
        headlineMedium = headlineMedium.withGoogleSansFlex(),
        headlineSmall = headlineSmall.withGoogleSansFlex(),
        titleLarge = titleLarge.withGoogleSansFlex(),
        titleMedium = titleMedium.withGoogleSansFlex(),
        titleSmall = titleSmall.withGoogleSansFlex(),
        bodyLarge = bodyLarge.withGoogleSansFlex(),
        bodyMedium = bodyMedium.withGoogleSansFlex(),
        bodySmall = bodySmall.withGoogleSansFlex(),
        labelLarge = labelLarge.withGoogleSansFlex(),
        labelMedium = labelMedium.withGoogleSansFlex(),
        labelSmall = labelSmall.withGoogleSansFlex(),
    )
}
