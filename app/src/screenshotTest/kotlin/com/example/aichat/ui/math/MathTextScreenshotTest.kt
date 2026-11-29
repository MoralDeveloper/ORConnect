package com.example.aichat.ui.math

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.example.aichat.ui.theme.AIChatTheme
import io.ratex.RaTeXFontLoader

private const val MixedReply = "The quadratic formula gives \$x = \\frac{-b \\pm \\sqrt{b^2-4ac}}{2a}\$ for " +
    "roots. The series\n\$\$\\sum_{n=1}^{\\infty} \\frac{1}{n^2} = \\frac{\\pi^2}{6}\$\$\nconverges."

private const val WideDisplay = "A long sum:\n\$\$x_1 + x_2 + x_3 + x_4 + x_5 + x_6 + x_7 + x_8 + x_9 + x_{10} + " +
    "x_{11} + x_{12} + x_{13} + x_{14} + x_{15} + x_{16} + x_{17} + x_{18}\$\$"

private const val FailedAndStreaming = "Unknown \$\\notARealCommand\$ is shown as its source, and " +
    "this \$\\alpha + "

// The underbrace label hangs below the baseline. The line after it must not be drawn over that label.
private const val DeepInlineFormula = "Grouped \$\\underbrace{a+b}_{\\text{sum}}\$ here.\nNext line of text."

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 360)
@Composable
fun MathTextMixedInlineAndDisplay() {
    AIChatTheme { MathTextPreview(MixedReply) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 160)
@Composable
fun MathTextInlineFormulaWithDepthDoesNotOverlapNextLine() {
    AIChatTheme { MathTextPreview(DeepInlineFormula) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 200)
@Composable
fun MathTextWideDisplayScrolls() {
    AIChatTheme { MathTextPreview(WideDisplay) }
}

@PreviewTest
@Preview(showBackground = true, widthDp = 360, heightDp = 200)
@Composable
fun MathTextFailedFormulaAndStreamingDelimiter() {
    AIChatTheme { MathTextPreview(FailedAndStreaming) }
}

/**
 * Lays the formulas out synchronously, because a preview captures one frame and cannot wait for the background
 * layout that [MathText] uses.
 */
@Composable
private fun MathTextPreview(text: String) {
    val context = LocalContext.current
    val color = MaterialTheme.colorScheme.onSurface
    val segments = remember(text) { parseMathSegments(text) }
    val formulas = remember(text, color) {
        RaTeXFontLoader.ensureLoaded(context)
        val argb = color.toArgb()
        formulaKeysOf(segments, argb).associateWith { layOutFormula(it) }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
    ) {
        MathTextContent(
            segments = segments,
            formulas = formulas,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
        )
    }
}
