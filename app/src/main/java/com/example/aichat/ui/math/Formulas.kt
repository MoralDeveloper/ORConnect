package com.example.aichat.ui.math

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.platform.LocalContext
import io.ratex.DisplayList
import io.ratex.RaTeXEngine
import io.ratex.RaTeXException
import io.ratex.RaTeXFontLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One formula to draw. [color] is an ARGB value. RaTeX bakes the color into the layout, so formulas in different
 * colors are laid out separately.
 */
data class FormulaKey(val latex: String, val displayMode: Boolean, val color: Int)

/** The outcome of laying out one [FormulaKey]. A key without a result is still being laid out. */
sealed interface FormulaResult {
    data class Ready(val list: DisplayList) : FormulaResult

    data object Failed : FormulaResult
}

/** The formulas in [segments], colored with the ARGB value [color]. Plain text yields no keys. */
fun formulaKeysOf(segments: List<MathSegment>, color: Int): List<FormulaKey> = segments.mapNotNull { segment ->
    when (segment) {
        is MathSegment.Text -> null
        is MathSegment.Inline -> FormulaKey(segment.latex, displayMode = false, color = color)
        is MathSegment.Display -> FormulaKey(segment.latex, displayMode = true, color = color)
    }
}

/** Lays out one formula on the calling thread. A formula RaTeX cannot parse gives [FormulaResult.Failed]. */
internal fun layOutFormula(key: FormulaKey): FormulaResult = try {
    FormulaResult.Ready(RaTeXEngine.parseBlocking(key.latex, key.displayMode, key.color))
} catch (_: RaTeXException) {
    FormulaResult.Failed
}

/**
 * Lays out [keys] off the main thread. Fonts load on the IO dispatcher and the formulas parse on the default
 * dispatcher. One bad formula does not affect the others. Cancellation is not caught, so a stale batch stops.
 */
internal suspend fun layOutFormulas(
    context: Context,
    keys: Collection<FormulaKey>,
): Map<FormulaKey, FormulaResult> {
    withContext(Dispatchers.IO) { RaTeXFontLoader.ensureLoaded(context) }
    return withContext(Dispatchers.Default) {
        keys.associateWith { key -> layOutFormula(key) }
    }
}

/**
 * Lays out [keys] in the background and returns the results so far, so formulas appear as they are laid out.
 * Results are kept when [keys] change, so a streaming reply does not lay out its earlier formulas again.
 */
@Composable
fun rememberFormulas(keys: List<FormulaKey>): Map<FormulaKey, FormulaResult> {
    val context = LocalContext.current.applicationContext
    val results = remember { mutableStateMapOf<FormulaKey, FormulaResult>() }
    LaunchedEffect(keys) {
        val missing = keys.filter { it !in results }
        if (missing.isNotEmpty()) results.putAll(layOutFormulas(context, missing))
    }
    return results
}
