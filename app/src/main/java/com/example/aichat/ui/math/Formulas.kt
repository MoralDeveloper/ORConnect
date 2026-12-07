package com.example.aichat.ui.math

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import io.ratex.DisplayList
import io.ratex.RaTeXEngine
import io.ratex.RaTeXException
import io.ratex.RaTeXFontLoader
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val MaxCachedFormulas = 512
private val FormulaCache = LruCache<FormulaKey, FormulaResult>(MaxCachedFormulas)
private val FontsLoaded = AtomicBoolean(false)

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
 * Lays out [key] off the main thread. Fonts load on the IO dispatcher and the formula parses on the default
 * dispatcher. Cancellation is not caught, so a cancelled layout stops.
 */
internal suspend fun layOutFormulaOffMainThread(context: Context, key: FormulaKey): FormulaResult {
    withContext(Dispatchers.IO) {
        RaTeXFontLoader.ensureLoaded(context)
        FontsLoaded.set(true)
    }
    return withContext(Dispatchers.Default) { layOutFormula(key) }
}

/**
 * Lays out the formulas in [keys] that are not cached yet and stores them, so the first composition
 * of their reply finds them and draws them at once. Formulas are laid out one at a time. Call it
 * off the main thread.
 */
internal suspend fun prewarmFormulas(context: Context, keys: List<FormulaKey>) {
    for (key in keys) {
        if (FormulaCache[key] != null) continue
        FormulaCache.put(key, layOutFormulaOffMainThread(context, key))
    }
}

/**
 * Lays out [keys] in the background and returns the results so far, so formulas appear as they are laid out.
 * Formulas are laid out one at a time, and each one is stored as soon as it finishes. A formula that is still
 * in flight is not started again when more keys arrive, and results are kept when [keys] change, so a streaming
 * reply does not lay out its earlier formulas again. Previously laid out formulas are reused from cache so
 * scrolling away and back keeps their height immediately.
 */
@Composable
fun rememberFormulas(keys: List<FormulaKey>): Map<FormulaKey, FormulaResult> {
    val context = LocalContext.current.applicationContext
    return rememberFormulas(keys, cache = FormulaCache, syncWhenFontsLoaded = true) { key ->
        layOutFormulaOffMainThread(context, key)
    }
}

/** [rememberFormulas] with the layout step passed in, so tests can control when each formula finishes. */
@Composable
internal fun rememberFormulas(
    keys: List<FormulaKey>,
    cache: LruCache<FormulaKey, FormulaResult>? = null,
    syncWhenFontsLoaded: Boolean = false,
    layOut: suspend (FormulaKey) -> FormulaResult,
): Map<FormulaKey, FormulaResult> {
    val results = remember {
        mutableStateMapOf<FormulaKey, FormulaResult>().apply {
            for (key in keys) {
                val resolved = cache?.get(key)
                    ?: if (cache != null && syncWhenFontsLoaded && FontsLoaded.get()) {
                        layOutFormula(key).also { cache.put(key, it) }
                    } else {
                        null
                    }
                if (resolved != null) put(key, resolved)
            }
        }
    }
    // The layouts run in this scope rather than in the LaunchedEffect, so a change to [keys] does not cancel them.
    val scope = rememberCoroutineScope()
    val queued = remember { mutableSetOf<FormulaKey>() }
    val layoutLock = remember { Mutex() }
    LaunchedEffect(keys) {
        for (key in keys) {
            if (key in results) continue
            val cached = cache?.get(key)
            if (cached != null) {
                results[key] = cached
                continue
            }
            if (!queued.add(key)) continue
            scope.launch {
                val laidOut = layoutLock.withLock { layOut(key) }
                cache?.put(key, laidOut)
                results[key] = laidOut
                queued.remove(key)
            }
        }
    }
    return results
}
