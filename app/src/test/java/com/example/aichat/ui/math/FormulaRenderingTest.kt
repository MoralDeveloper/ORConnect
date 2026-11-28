package com.example.aichat.ui.math

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import io.ratex.RaTeXEngine
import io.ratex.RaTeXFontLoader
import io.ratex.RaTeXRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import kotlin.math.ceil

/**
 * Draws formulas with [RaTeXRenderer] into real bitmaps (Robolectric native graphics) and checks the pixels: that
 * glyphs and rules are drawn, in the requested color, at a size that fits the formula's bounding box.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FormulaRenderingTest {

    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun loadKatexFonts() {
        RaTeXFontLoader.clear()
        assertTrue("KaTeX fonts loaded", RaTeXFontLoader.ensureLoaded(context) > 0)
    }

    @Test
    fun drawsInkForARenderedFormula() {
        val bitmap = render("x^2 + y^2 = z^2")

        assertTrue("ink pixels", inkPixels(bitmap) > 200)
    }

    @Test
    fun drawsTheRequestedColorOnly() {
        val bitmap = render("\\frac{a}{b}", color = Color.RED)

        val inked = opaquePixels(bitmap)
        assertTrue("ink pixels", inked.isNotEmpty())
        inked.forEach { pixel ->
            assertTrue("red channel of $pixel", Color.red(pixel) > 200)
            assertTrue("green channel of $pixel", Color.green(pixel) < 40)
            assertTrue("blue channel of $pixel", Color.blue(pixel) < 40)
        }
    }

    @Test
    fun drawsWhiteInkForTheDarkThemeColor() {
        val bitmap = render("\\sqrt{x}", color = Color.WHITE)

        val inked = opaquePixels(bitmap)
        assertTrue("ink pixels", inked.isNotEmpty())
        inked.forEach { pixel ->
            assertTrue("white ink $pixel", Color.red(pixel) > 200 && Color.green(pixel) > 200)
        }
    }

    @Test
    fun fractionBarSpansTheWidthOfTheFraction() {
        val bitmap = render("\\frac{1}{2}")

        val longestRun = (0 until bitmap.height).maxOf { y -> longestInkRun(bitmap, y) }
        assertTrue(
            "a horizontal fraction bar of $longestRun px in ${bitmap.width}px",
            longestRun >= bitmap.width * 0.6f,
        )
    }

    @Test
    fun inkStaysInsideTheBitmap() {
        val bitmap = render("\\int_{-\\infty}^{\\infty} e^{-x^2/2}\\,dx")

        val box = inkBounds(bitmap)
        assertTrue("ink found", box != null)
        assertTrue("left edge", box!!.left >= 0)
        assertTrue("top edge", box.top >= 0)
        assertTrue("right edge", box.right < bitmap.width)
        assertTrue("bottom edge", box.bottom < bitmap.height)
    }

    @Test
    fun differentFormulasDrawDifferentPixels() {
        assertNotEquals(pixelsOf(render("a+b")).toList(), pixelsOf(render("a-b")).toList())
    }

    @Test
    fun renderingTheSameFormulaTwiceIsIdentical() {
        val latex = "\\sum_{n=1}^{\\infty} \\frac{1}{n^2}"

        assertEquals(pixelsOf(render(latex)).toList(), pixelsOf(render(latex)).toList())
    }

    @Test
    fun inlineFormulaIsShorterThanTheSameDisplayFormula() {
        val display = render("\\frac{1}{2}", displayMode = true)
        val inline = render("\\frac{1}{2}", displayMode = false)

        assertTrue("inline ${inline.height}px < display ${display.height}px", inline.height < display.height)
    }

    @Test
    fun chineseTextDrawsInk() {
        assertTrue("ink for CJK text", inkPixels(render("\\text{你好世界}")) > 50)
    }

    @Test
    fun textCommandDrawsInk() {
        assertTrue("ink for \\text", inkPixels(render("\\text{Hello}")) > 100)
    }

    @Test
    fun chemistryFormulaDrawsInk() {
        assertTrue("ink for \\ce", inkPixels(render("\\ce{H2SO4 + 2NaOH -> Na2SO4 + 2H2O}")) > 200)
    }

    private fun render(
        latex: String,
        displayMode: Boolean = true,
        color: Int = Color.BLACK,
        fontSizePx: Float = 48f,
    ): Bitmap {
        val list = RaTeXEngine.parseBlocking(latex, displayMode, color)
        val renderer = RaTeXRenderer(list, fontSizePx) { RaTeXFontLoader.getTypeface(it) }
        val bitmap = Bitmap.createBitmap(
            ceil(renderer.widthPx).toInt().coerceAtLeast(1),
            ceil(renderer.totalHeightPx).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        renderer.draw(Canvas(bitmap))
        return bitmap
    }

    private fun pixelsOf(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels
    }

    private fun opaquePixels(bitmap: Bitmap): List<Int> = pixelsOf(bitmap).filter { Color.alpha(it) > 0 }

    private fun inkPixels(bitmap: Bitmap): Int = opaquePixels(bitmap).size

    private fun longestInkRun(bitmap: Bitmap, y: Int): Int {
        var longest = 0
        var run = 0
        for (x in 0 until bitmap.width) {
            if (Color.alpha(bitmap.getPixel(x, y)) > 128) {
                run++
                if (run > longest) longest = run
            } else {
                run = 0
            }
        }
        return longest
    }

    private data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

    private fun inkBounds(bitmap: Bitmap): Bounds? {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (Color.alpha(bitmap.getPixel(x, y)) > 0) {
                    left = minOf(left, x)
                    top = minOf(top, y)
                    right = maxOf(right, x)
                    bottom = maxOf(bottom, y)
                }
            }
        }
        return if (right < 0) null else Bounds(left, top, right, bottom)
    }
}
