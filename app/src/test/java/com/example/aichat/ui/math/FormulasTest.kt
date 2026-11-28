package com.example.aichat.ui.math

import io.ratex.DisplayItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class FormulasTest {

    private val context = RuntimeEnvironment.getApplication()
    private val black = 0xFF000000.toInt()
    private val red = 0xFFFF0000.toInt()

    @Test
    fun laysOutAValidFormula() = runBlocking {
        val key = FormulaKey("x^2 + y^2", displayMode = true, color = black)

        val results = layOutFormulas(context, listOf(key))

        assertTrue(results.getValue(key) is FormulaResult.Ready)
    }

    @Test
    fun anInvalidFormulaFailsWithoutAffectingTheOthers() = runBlocking {
        val bad = FormulaKey("\\notARealCommand{x}", displayMode = true, color = black)
        val good = FormulaKey("\\frac{1}{2}", displayMode = true, color = black)

        val results = layOutFormulas(context, listOf(bad, good))

        assertEquals(FormulaResult.Failed, results.getValue(bad))
        assertTrue(results.getValue(good) is FormulaResult.Ready)
    }

    @Test
    fun theSameFormulaInAnotherColorIsLaidOutSeparately() = runBlocking {
        val inBlack = FormulaKey("x", displayMode = false, color = black)
        val inRed = FormulaKey("x", displayMode = false, color = red)

        val results = layOutFormulas(context, listOf(inBlack, inRed))

        val redGlyph = (results.getValue(inRed) as FormulaResult.Ready).list.items
            .filterIsInstance<DisplayItem.GlyphPath>().first()
        assertEquals(1f, redGlyph.color.r, 0.01f)
        assertEquals(0f, redGlyph.color.g, 0.01f)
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
}
