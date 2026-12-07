package com.example.aichat.ui.math

import android.util.LruCache
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.ratex.DisplayItem
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class FormulasTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val black = 0xFF000000.toInt()
    private val red = 0xFFFF0000.toInt()

    @Test
    fun laysOutAValidFormula() = runBlocking {
        val key = FormulaKey("x^2 + y^2", displayMode = true, color = black)

        assertTrue(layOutFormulaOffMainThread(context, key) is FormulaResult.Ready)
    }

    @Test
    fun anInvalidFormulaFails() = runBlocking {
        val bad = FormulaKey("\\notARealCommand{x}", displayMode = true, color = black)

        assertEquals(FormulaResult.Failed, layOutFormulaOffMainThread(context, bad))
    }

    @Test
    fun aFailedFormulaDoesNotStopTheOthers() {
        val bad = FormulaKey("\\notARealCommand{x}", displayMode = true, color = black)
        val good = FormulaKey("\\frac{1}{2}", displayMode = true, color = black)
        var results: Map<FormulaKey, FormulaResult> = emptyMap()
        composeTestRule.setContent { results = rememberFormulas(listOf(bad, good)) }

        composeTestRule.waitUntil { results.size == 2 }

        assertEquals(FormulaResult.Failed, results.getValue(bad))
        assertTrue(results.getValue(good) is FormulaResult.Ready)
    }

    @Test
    fun theSameFormulaInAnotherColorIsLaidOutSeparately() = runBlocking {
        val inBlack = FormulaKey("x", displayMode = false, color = black)
        val inRed = FormulaKey("x", displayMode = false, color = red)

        val redResult = layOutFormulaOffMainThread(context, inRed) as FormulaResult.Ready
        val redGlyph = redResult.list.items.filterIsInstance<DisplayItem.GlyphPath>().first()
        assertEquals(1f, redGlyph.color.r, 0.01f)
        assertEquals(0f, redGlyph.color.g, 0.01f)
        assertTrue(layOutFormulaOffMainThread(context, inBlack) is FormulaResult.Ready)
    }

    @Test
    fun formulaKeysTakeOnlyTheMathAndKeepItsDisplayMode() {
        val segments = parseMathSegments("a \$b\$ c \$\$d\$\$ e")

        assertEquals(
            listOf(
                FormulaKey("b", displayMode = false, color = black),
                FormulaKey("d", displayMode = true, color = black),
            ),
            formulaKeysOf(segments, black),
        )
    }

    @Test
    fun plainTextHasNoFormulaKeys() {
        assertTrue(formulaKeysOf(parseMathSegments("no math here"), black).isEmpty())
    }

    @Test
    fun aFormulaAppearsWhenItIsLaidOutNotWhenTheWholeBatchIsDone() {
        val a = inline("a")
        val b = inline("b")
        layout.finish(a)
        streamFormulas(listOf(a, b))

        composeTestRule.waitUntil { a in results }
        assertFalse(b in results)

        layout.finish(b)
        composeTestRule.waitUntil { b in results }
    }

    @Test
    fun aFormulaAlreadyLaidOutIsNotLaidOutAgainWhenMoreArrive() {
        val a = inline("a")
        val b = inline("b")
        layout.finish(a)
        layout.finish(b)
        streamFormulas(listOf(a))
        composeTestRule.waitUntil { a in results }

        streamInto(listOf(a, b))
        composeTestRule.waitUntil { b in results }

        assertEquals(listOf(a, b), layout.started)
    }

    @Test
    fun aFormulaStillInFlightIsNotStartedAgainWhenMoreArrive() {
        val a = inline("a")
        val b = inline("b")
        streamFormulas(listOf(a))
        composeTestRule.waitUntil { a in layout.started }

        streamInto(listOf(a, b))
        assertEquals(1, layout.started.count { it == a })

        layout.finish(a)
        composeTestRule.waitUntil { a in results }
        layout.finish(b)
        composeTestRule.waitUntil { b in results }

        assertEquals(listOf(a, b), layout.started)
    }

    @Test
    fun aCachedFormulaAppearsImmediatelyWhenReenteringComposition() {
        val a = inline("x^2")
        val cache = LruCache<FormulaKey, FormulaResult>(8)
        val shown = mutableStateOf(true)
        var latestResults: Map<FormulaKey, FormulaResult> = emptyMap()
        layout.finish(a)
        composeTestRule.setContent {
            if (shown.value) {
                latestResults = rememberFormulas(listOf(a), cache = cache) { key -> layout.layOut(key) }
            }
        }
        composeTestRule.waitUntil { a in latestResults }

        composeTestRule.runOnUiThread { shown.value = false }
        composeTestRule.waitForIdle()
        latestResults = emptyMap()

        composeTestRule.runOnUiThread { shown.value = true }
        composeTestRule.waitForIdle()

        assertTrue(a in latestResults)
        assertEquals(listOf(a), layout.started)
    }

    private fun inline(latex: String) = FormulaKey(latex, displayMode = false, color = black)

    /** Stands in for a reply that streams in: the keys change while earlier formulas are still in flight. */
    private fun streamInto(next: List<FormulaKey>) {
        composeTestRule.runOnUiThread { keys.value = next }
        composeTestRule.waitForIdle()
    }

    /** Lays out a formula only once the test finishes it, and records every formula that was started. */
    private class FakeLayout {
        val started = CopyOnWriteArrayList<FormulaKey>()
        private val gates = ConcurrentHashMap<FormulaKey, CompletableDeferred<Unit>>()

        fun finish(key: FormulaKey) {
            gate(key).complete(Unit)
        }

        suspend fun layOut(key: FormulaKey): FormulaResult {
            started += key
            gate(key).await()
            return layOutFormula(key)
        }

        private fun gate(key: FormulaKey): CompletableDeferred<Unit> =
            gates.computeIfAbsent(key) { CompletableDeferred<Unit>() }
    }

    private val layout = FakeLayout()
    private val keys = mutableStateOf<List<FormulaKey>>(emptyList())
    private var results: Map<FormulaKey, FormulaResult> = emptyMap()

    /** Shows [rememberFormulas] for the current [keys], starting from [initial]. */
    private fun streamFormulas(initial: List<FormulaKey>) {
        keys.value = initial
        composeTestRule.setContent {
            results = rememberFormulas(keys.value) { key -> layout.layOut(key) }
        }
    }
}
