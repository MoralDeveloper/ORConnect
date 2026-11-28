package com.example.aichat.ui.math

import io.ratex.DisplayItem
import io.ratex.DisplayList
import io.ratex.RaTeXEngine
import io.ratex.RaTeXException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Runs the real RaTeX engine over a corpus of display and inline formulas, and checks the structure of each result.
 * Pixel output is checked separately by FormulaRenderingTest. Runs under Robolectric so that it shares the sandbox
 * classloader that loads `libratex_ffi` (see RaTeXEngineTest).
 */
@RunWith(RobolectricTestRunner::class)
class FormulaLayoutTest {

    private fun layout(latex: String, displayMode: Boolean = true): DisplayList =
        RaTeXEngine.parseBlocking(latex, displayMode, 0xFF000000.toInt())

    private fun DisplayList.glyphs(): List<DisplayItem.GlyphPath> = items.filterIsInstance<DisplayItem.GlyphPath>()

    private fun DisplayList.glyphText(): String = glyphs().joinToString("") { it.charCode.toChar().toString() }

    @Test
    fun everyCorpusFormulaLaysOutWithinItsBoundingBox() {
        for (latex in DisplayCorpus) {
            val list = try {
                layout(latex)
            } catch (error: RaTeXException) {
                fail("Failed to parse \"$latex\": ${error.message}")
                continue
            }
            assertTrue("width of \"$latex\"", list.width > 0.0)
            assertTrue("height+depth of \"$latex\"", list.height + list.depth > 0.0)
            assertTrue("no items for \"$latex\"", list.items.isNotEmpty())
            for (item in list.items) {
                assertBoundedItem(latex, list, item)
            }
        }
    }

    @Test
    fun everyInlineCorpusFormulaLaysOut() {
        for (latex in InlineCorpus) {
            val list = try {
                layout(latex, displayMode = false)
            } catch (error: RaTeXException) {
                fail("Failed to parse inline \"$latex\": ${error.message}")
                continue
            }
            assertTrue("width of inline \"$latex\"", list.width > 0.0)
            assertTrue("items of inline \"$latex\"", list.items.isNotEmpty())
        }
    }

    @Test
    fun invalidFormulasAreReportedAsErrors() {
        for (latex in InvalidCorpus) {
            try {
                layout(latex)
                fail("Expected RaTeXException for \"$latex\"")
            } catch (expected: RaTeXException) {
                assertTrue(expected.message.orEmpty().isNotBlank())
            }
        }
    }

    @Test
    fun fractionDrawsTheNumeratorDenominatorAndABar() {
        val list = layout("\\frac{1}{2}")

        assertEquals("12", list.glyphText())
        val bar = list.items.filterIsInstance<DisplayItem.Line>().single()
        assertTrue(bar.width > 0.0)
        assertTrue(bar.thickness > 0.0)
    }

    @Test
    fun squareRootDrawsARadicalSign() {
        val list = layout("\\sqrt{2}")

        assertTrue(list.glyphText().contains('2'))
        assertTrue(list.items.any { it is DisplayItem.Path || it is DisplayItem.Rect || it is DisplayItem.Line })
    }

    @Test
    fun textCommandKeepsItsCharactersInOrder() {
        assertEquals("abc", layout("\\text{abc}").glyphText())
    }

    @Test
    fun chineseTextKeepsItsCharactersInOrder() {
        assertEquals("你好世界", layout("\\text{你好世界}").glyphText())
    }

    @Test
    fun japaneseAndKoreanTextKeepTheirCharacters() {
        assertEquals("日本語", layout("\\text{日本語}").glyphText())
        assertEquals("한국어", layout("\\text{한국어}").glyphText())
    }

    @Test
    fun matrixCellsAreDrawnRowByRow() {
        val glyphs = layout("\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}").glyphText()

        assertEquals("abcd", glyphs.filter { it in 'a'..'d' })
    }

    @Test
    fun casesEnvironmentDrawsEachBranch() {
        val glyphs = layout("\\begin{cases} x & x>0 \\\\ -x & x\\le 0 \\end{cases}").glyphText()

        assertTrue(glyphs.contains('x'))
        assertTrue(glyphs.contains('0'))
    }

    @Test
    fun chemistryFormulaDrawsItsElements() {
        val glyphs = layout("\\ce{H2O}").glyphText()

        assertTrue(glyphs.contains('H'))
        assertTrue(glyphs.contains('O'))
    }

    @Test
    fun colorCommandOverridesTheDefaultColor() {
        // \color is a switch that lasts until the end of its group, so the red is scoped with braces.
        val list = layout("{\\color{red}x}+y")

        val red = list.glyphs().first { it.charCode == 'x'.code }
        val black = list.glyphs().first { it.charCode == 'y'.code }
        assertTrue("red channel of \\color{red}", red.color.r > 0.5f && red.color.g < 0.3f && red.color.b < 0.3f)
        assertTrue("default color stays dark", black.color.r < 0.2f && black.color.g < 0.2f && black.color.b < 0.2f)
    }

    @Test
    fun largerFormulaIsWiderThanItsPart() {
        assertTrue(layout("a+b+c+d").width > layout("a+b").width)
    }

    @Test
    fun inlineModeKeepsFractionsSmallerThanDisplayMode() {
        val display = layout("\\frac{1}{2}", displayMode = true)
        val inline = layout("\\frac{1}{2}", displayMode = false)

        assertTrue(inline.height + inline.depth < display.height + display.depth)
    }

    private fun assertBoundedItem(latex: String, list: DisplayList, item: DisplayItem) {
        val tolerance = 0.5
        val maxY = list.height + list.depth + tolerance
        val maxX = list.width + tolerance
        val (x, y) = when (item) {
            is DisplayItem.GlyphPath -> item.x to item.y
            is DisplayItem.Line -> item.x to item.y
            is DisplayItem.Rect -> item.x to item.y
            is DisplayItem.Path -> item.x to item.y
        }
        assertFalse("finite coordinates in \"$latex\"", x.isNaN() || y.isNaN())
        assertTrue("x=$x outside width ${list.width} in \"$latex\"", x >= -tolerance && x <= maxX)
        assertTrue("y=$y outside height+depth in \"$latex\"", y >= -list.height - tolerance && y <= maxY)
        if (item is DisplayItem.GlyphPath) {
            assertTrue("valid code point in \"$latex\"", Character.isValidCodePoint(item.charCode))
            assertTrue("font id in \"$latex\"", item.font.isNotBlank())
        }
    }

    private companion object {
        val DisplayCorpus = listOf(
            "x",
            "x^2 + y^2 = z^2",
            "a_{i,j}",
            "\\frac{1}{2}",
            "\\frac{-b \\pm \\sqrt{b^2-4ac}}{2a}",
            "\\sqrt{2}",
            "\\sqrt[3]{x}",
            "\\sum_{n=1}^{\\infty} \\frac{1}{n^2} = \\frac{\\pi^2}{6}",
            "\\int_0^1 x^2\\,dx",
            "\\frac{1}{\\sqrt{2\\pi}} \\int_{-\\infty}^{\\infty} e^{-x^2/2} dx",
            "\\lim_{x \\to 0} \\frac{\\sin x}{x} = 1",
            "\\prod_{i=1}^n i",
            "\\oint_C \\mathbf{F}\\cdot d\\mathbf{r}",
            "\\nabla \\times \\vec{E} = -\\frac{\\partial \\vec{B}}{\\partial t}",
            "e^{i\\pi} + 1 = 0",
            "\\binom{n}{k}",
            "\\left( \\frac{a}{b} \\right)^2",
            "\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}",
            "\\begin{bmatrix}1&0\\\\0&1\\end{bmatrix}",
            "\\begin{vmatrix} a & b \\\\ c & d \\end{vmatrix}",
            "\\begin{cases} x & x>0 \\\\ -x & x\\le 0 \\end{cases}",
            "\\begin{aligned} a &= b + c \\\\ &= d \\end{aligned}",
            "\\begin{align} a &= b \\\\ c &= d \\end{align}",
            "\\mathbb{R}^n",
            "\\mathcal{L}\\{f\\}(s)",
            "\\mathfrak{g}",
            "\\mathbf{v}",
            "\\mathit{Hello}",
            "\\hat{x} \\bar{y} \\vec{z} \\dot{x} \\ddot{x}",
            "\\overline{AB} + \\underline{CD}",
            "\\boxed{E = mc^2}",
            "\\text{Speed} = \\frac{d}{t}",
            "\\text{你好，世界！}",
            "\\text{日本語テスト}",
            "\\text{한국어 시험}",
            "\\text{★☆♠♣♥♦} \\quad \\text{←↑→↓↔↕}",
            "\\ce{H2SO4 + 2NaOH -> Na2SO4 + 2H2O}",
            "\\ce{Fe^{2+} + 2e- -> Fe}",
            "\\pu{1.5e-3 mol//L}",
            "\\sin^2\\theta + \\cos^2\\theta = 1",
            "\\log_b x = \\frac{\\ln x}{\\ln b}",
            "\\displaystyle \\sum_{k=0}^{n} \\binom{n}{k} = 2^n",
            "\\alpha \\beta \\gamma \\delta \\epsilon \\Omega",
            "a \\leq b \\geq c \\neq d \\approx e \\sim f",
            "A \\cup B \\cap C \\subseteq D \\in E \\notin F",
            "\\forall x \\exists y \\; P(x,y) \\Rightarrow Q",
            "\\dots \\cdots \\vdots \\ddots",
            "\\frac{\\partial^2 u}{\\partial x^2} + \\frac{\\partial^2 u}{\\partial y^2} = 0",
            "\\color{red}{x} + \\color{blue}{y}",
            "\\mathrm{d}x",
            "f''(x)",
            "\\|\\vec{v}\\|",
            "|x|",
            "\\lfloor x \\rfloor \\lceil y \\rceil",
            "\\langle u, v \\rangle",
            "\\sum_{i} a_i \\, b_i",
            "\\frac{\\mathrm{d}}{\\mathrm{d}x}\\left[\\int_a^x f(t)\\,\\mathrm{d}t\\right] = f(x)",
            "\\operatorname{argmax}_x f(x)",
            "a \\bmod b",
            "\\xrightarrow{f} \\xleftarrow{g}",
            "\\not= \\centernot\\implies",
            "\\sqrt{\\frac{1}{1-x^2}}",
            "\\frac{1}{1+\\frac{1}{1+\\frac{1}{x}}}",
            "a \\quad b \\qquad c \\hspace{1em} d",
            "\\ldots",
            "\\$5 \\text{ and } \\$10",
            "\\text{Total: } \\frac{3}{4} \\text{ of } 100",
            "\\int_0^{\\pi} \\sin x\\,dx = 2",
            "\\det(A) = \\sum_{\\sigma \\in S_n} \\operatorname{sgn}(\\sigma) \\prod_{i=1}^{n} a_{i,\\sigma(i)}",
        )

        val InlineCorpus = listOf(
            "x",
            "\\pi r^2",
            "\\frac{a}{b}",
            "\\sqrt{x}",
            "\\sum_{i=1}^n i",
            "\\text{你好}",
            "\\ce{CO2}",
        )

        val InvalidCorpus = listOf(
            "\\notARealCommand{x}",
            "\\frac{1}{",
            "\\begin{pmatrix} a",
        )
    }
}
