package com.example.aichat.ui.math

import io.ratex.DisplayItem
import io.ratex.RaTeXEngine
import io.ratex.RaTeXException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Runs under Robolectric like the other tests that load `libratex_ffi`. The JVM loads a native library into only one
 * classloader, and Robolectric's sandbox is one such classloader, so every RaTeX test has to share it.
 */
@RunWith(RobolectricTestRunner::class)
class RaTeXEngineTest {

    @Test
    fun parsesAFormulaIntoGlyphsWithPositiveSize() {
        val list = RaTeXEngine.parseBlocking("x^2 + y^2 = z^2")

        assertTrue(list.width > 0.0)
        assertTrue(list.items.any { it is DisplayItem.GlyphPath })
    }

    @Test
    fun reportsAnInvalidFormulaAsAnError() {
        try {
            RaTeXEngine.parseBlocking("\\notARealCommand{x}")
            fail("Expected RaTeXException")
        } catch (expected: RaTeXException) {
            assertTrue(expected.message.orEmpty().isNotBlank())
        }
    }

    @Test
    fun appliesTheRequestedColorToGlyphs() {
        val red = 0xFFFF0000.toInt()

        val list = RaTeXEngine.parseBlocking("x", color = red)

        val glyph = list.items.filterIsInstance<DisplayItem.GlyphPath>().first()
        assertEquals(1f, glyph.color.r, 0.01f)
        assertEquals(0f, glyph.color.g, 0.01f)
    }
}
