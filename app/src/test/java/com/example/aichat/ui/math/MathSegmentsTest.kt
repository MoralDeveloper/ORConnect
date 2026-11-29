package com.example.aichat.ui.math

import com.example.aichat.ui.math.MathSegment.Display
import com.example.aichat.ui.math.MathSegment.Inline
import com.example.aichat.ui.math.MathSegment.Text
import org.junit.Assert.assertEquals
import org.junit.Test

class MathSegmentsTest {

    @Test
    fun plainTextStaysAsOneSegment() {
        assertEquals(listOf(Text("Hello, world.")), parseMathSegments("Hello, world."))
    }

    @Test
    fun emptyTextHasNoSegments() {
        assertEquals(emptyList<MathSegment>(), parseMathSegments(""))
    }

    @Test
    fun dollarInlineFormulaIsSplitFromItsText() {
        assertEquals(
            listOf(Text("Area: "), Inline("\\pi r^2", "\$\\pi r^2\$"), Text(" here.")),
            parseMathSegments("Area: \$\\pi r^2\$ here."),
        )
    }

    @Test
    fun dollarDisplayFormulaIsDisplayMath() {
        assertEquals(listOf(Display("x^2", "\$\$x^2\$\$")), parseMathSegments("\$\$x^2\$\$"))
    }

    @Test
    fun displayFormulaCanSpanLinesAndKeepsSurroundingText() {
        assertEquals(
            listOf(Text("Solve:\n"), Display("x = 1", "\$\$\nx = 1\n\$\$"), Text("\nDone")),
            parseMathSegments("Solve:\n\$\$\nx = 1\n\$\$\nDone"),
        )
    }

    @Test
    fun parenthesisDelimitersAreInlineMath() {
        assertEquals(
            listOf(Text("Use "), Inline("a+b", "\\(a+b\\)"), Text(" now")),
            parseMathSegments("Use \\(a+b\\) now"),
        )
    }

    @Test
    fun bracketDelimitersAreDisplayMath() {
        assertEquals(
            listOf(Display("\\sum_{i=1}^n i", "\\[\\sum_{i=1}^n i\\]")),
            parseMathSegments("\\[\\sum_{i=1}^n i\\]"),
        )
    }

    @Test
    fun pricesWithTwoDollarSignsAreNotMath() {
        assertEquals(
            listOf(Text("It costs \$5 and \$10 total.")),
            parseMathSegments("It costs \$5 and \$10 total."),
        )
    }

    @Test
    fun priceBeforeAFormulaStaysTextAndTheFormulaStillRenders() {
        assertEquals(
            listOf(Text("\$5 and "), Inline("x", "\$x\$")),
            parseMathSegments("\$5 and \$x\$"),
        )
    }

    @Test
    fun escapedDollarSignIsPlainText() {
        assertEquals(listOf(Text("Price: \$5")), parseMathSegments("Price: \\\$5"))
    }

    @Test
    fun escapedDollarSignInsideInlineFormulaDoesNotClose() {
        assertEquals(
            listOf(Inline("a \\\$ b", "\$a \\\$ b\$")),
            parseMathSegments("\$a \\\$ b\$"),
        )
    }

    @Test
    fun escapedDollarSignInsideDisplayFormulaIsKept() {
        assertEquals(
            listOf(Display("\\text{\\\$5}", "\$\$\\text{\\\$5}\$\$")),
            parseMathSegments("\$\$\\text{\\\$5}\$\$"),
        )
    }

    @Test
    fun unclosedDisplayDelimiterStaysText() {
        assertEquals(listOf(Text("\$\$x^2")), parseMathSegments("\$\$x^2"))
    }

    @Test
    fun unclosedInlineDelimiterStaysText() {
        assertEquals(listOf(Text("Value \$x")), parseMathSegments("Value \$x"))
    }

    @Test
    fun unclosedParenthesisDelimiterStaysText() {
        assertEquals(listOf(Text("\\(x")), parseMathSegments("\\(x"))
    }

    @Test
    fun unclosedBracketDelimiterStaysText() {
        assertEquals(listOf(Text("\\[x")), parseMathSegments("\\[x"))
    }

    @Test
    fun inlineFormulaDoesNotCrossALine() {
        assertEquals(listOf(Text("\$a\nb\$")), parseMathSegments("\$a\nb\$"))
    }

    @Test
    fun spaceAfterOpeningDollarIsNotMath() {
        assertEquals(listOf(Text("\$ x\$")), parseMathSegments("\$ x\$"))
    }

    @Test
    fun spaceBeforeClosingDollarIsNotMath() {
        assertEquals(listOf(Text("\$x \$")), parseMathSegments("\$x \$"))
    }

    @Test
    fun closingDollarFollowedByDigitIsNotMath() {
        assertEquals(listOf(Text("\$x\$2")), parseMathSegments("\$x\$2"))
    }

    @Test
    fun emptyDisplayFormulaIsText() {
        assertEquals(listOf(Text("\$\$ \$\$")), parseMathSegments("\$\$ \$\$"))
    }

    @Test
    fun severalInlineFormulasInOneLine() {
        assertEquals(
            listOf(Inline("a", "\$a\$"), Text(" and "), Inline("b", "\$b\$")),
            parseMathSegments("\$a\$ and \$b\$"),
        )
    }

    @Test
    fun adjacentInlineFormulasAreBothMath() {
        assertEquals(
            listOf(Inline("x", "\$x\$"), Inline("y", "\$y\$")),
            parseMathSegments("\$x\$\$y\$"),
        )
    }

    @Test
    fun displayFormulaWhitespaceIsTrimmed() {
        assertEquals(
            listOf(Display("\\frac{1}{2}", "\$\$\n  \\frac{1}{2}  \n\$\$")),
            parseMathSegments("\$\$\n  \\frac{1}{2}  \n\$\$"),
        )
    }

    @Test
    fun backslashCommandsOutsideDelimitersStayText() {
        assertEquals(listOf(Text("\\alpha")), parseMathSegments("\\alpha"))
    }

    @Test
    fun dollarBeforeASpaceDoesNotBlockALaterFormula() {
        assertEquals(
            listOf(Text("cost \$ and "), Inline("y^2", "\$y^2\$")),
            parseMathSegments("cost \$ and \$y^2\$"),
        )
    }

    @Test
    fun dollarSignsInsideCodeSpansAreText() {
        assertEquals(listOf(Text("Use `\$x\$` here.")), parseMathSegments("Use `\$x\$` here."))
    }

    @Test
    fun codeSpanOnlyClosesWithTheSameNumberOfBackticks() {
        assertEquals(listOf(Text("a ``b`\$x\$`` c")), parseMathSegments("a ``b`\$x\$`` c"))
    }

    @Test
    fun unclosedBacktickDoesNotHideAFormula() {
        assertEquals(listOf(Text("a ` b "), Inline("x", "\$x\$")), parseMathSegments("a ` b \$x\$"))
    }
}
