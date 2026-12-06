package com.example.aichat.data.graph

import com.example.aichat.ui.reply.ChartType
import com.example.aichat.ui.reply.parseChartSpec
import com.example.aichat.ui.reply.toJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

class FunctionGraphTest {

    @Test
    fun samplesEachFunctionAtEvenlySpacedRoundedXValues() {
        val series = plot("y = x", xMin = 0.0, xMax = 1.0).getOrThrow().series.single()

        val xs = series.x.orEmpty()
        assertEquals(SamplesPerFunction, xs.size)
        assertEquals(0.0, xs.first(), 0.0)
        assertEquals(1.0, xs.last(), 0.0)
        assertEquals(0.0050, xs[1], 0.0)
        xs.zip(series.values).forEach { (x, y) -> assertEquals(x, y.toDouble(), 1e-4) }
    }

    @Test
    fun plotsASemicircleWithoutPointsWhereTheRootIsOfANegativeNumber() {
        val series = plot("sqrt(4 - x^2)", xMin = -3.0, xMax = 3.0).getOrThrow().series.single()

        val xs = series.x.orEmpty()
        assertTrue(xs.all { it in -2.0..2.0 })
        xs.zip(series.values).forEach { (x, y) -> assertEquals(sqrt(4 - x * x), y.toDouble(), 1e-4) }
    }

    @Test
    fun refusesAMinusSignInFrontOfAPowerBecauseKevalWouldSquareTheNegation() {
        listOf("-x^2", "y = -x^2 + 1", "2*-x^2", "-sin(x)^2", "e^-x^2").forEach { expression ->
            val message = plot(expression).exceptionOrNull()?.message.orEmpty()

            assertTrue("$expression: $message", message.contains("-(x^2)"))
        }
    }

    @Test
    fun plotsANegatedPowerWrittenWithParentheses() {
        val series = plot("-(x^2)", xMin = 2.0, xMax = 2.5).getOrThrow().series.single()

        series.x.orEmpty().zip(series.values).forEach { (x, y) -> assertEquals(-x * x, y.toDouble(), 1e-3) }
    }

    @Test
    fun plotsAMinusSignOnABaseThatIsRaisedToAPowerInParentheses() {
        assertTrue(plot("(-x)^2", xMin = 0.0, xMax = 1.0).isSuccess)
        assertTrue(plot("2^-x", xMin = 0.0, xMax = 1.0).isSuccess)
        assertTrue(plot("x - x^2", xMin = 0.0, xMax = 1.0).isSuccess)
    }

    @Test
    fun powersAreRightAssociative() {
        val spec = plot("2^3^2", xMin = 0.0, xMax = 0.02).getOrThrow()

        assertEquals(512f, spec.series.single().values.first(), 0f)
    }

    @Test
    fun constantsPiAndEAreAvailable() {
        val spec = plot("pi + e", xMin = 0.0, xMax = 0.02).getOrThrow()

        assertEquals((PI + Math.E).toFloat(), spec.series.single().values.first(), 1e-5f)
    }

    @Test
    fun leavesOutThePointWhereADivisionByZeroHappens() {
        val series = plot("1/x", xMin = 0.0, xMax = 0.02).getOrThrow().series.single()

        assertEquals(SamplesPerFunction - 1, series.x.orEmpty().size)
        assertTrue(series.x.orEmpty().first() > 0.0)
    }

    @Test
    fun leavesOutPointsWhereTheLogarithmIsUndefined() {
        val series = plot("ln(x)", xMin = -1.0, xMax = 1.0).getOrThrow().series.single()

        assertTrue(series.x.orEmpty().all { it > 0.0 })
        assertTrue(series.values.all { it.isFinite() })
    }

    @Test
    fun endsEachHalfOfACircleAtItsRootWhenTheSampleGridStopsShortOfIt() {
        val upper = plot("sqrt(4 - x^2)", xMin = -2.1, xMax = 2.1).getOrThrow().series.single()
        val lower = plot("-sqrt(4 - x^2)", xMin = -2.1, xMax = 2.1).getOrThrow().series.single()

        listOf(upper, lower).forEach { half ->
            assertEquals(-2.0, half.x.orEmpty().first(), 0.0)
            assertEquals(2.0, half.x.orEmpty().last(), 0.0)
            assertEquals(0f, half.values.first(), 1e-6f)
            assertEquals(0f, half.values.last(), 1e-6f)
        }
    }

    @Test
    fun doesNotDrawASpikeWhereAFunctionIsUndefinedAtADivisionByZero() {
        // The grid has x = 0, where 1/x is undefined. The points either side of it are at most 100 away from zero.
        val series = plot("1/x", xMin = -0.99, xMax = 1.0).getOrThrow().series.single()

        assertTrue(series.values.all { abs(it) <= 100.001f })
    }

    @Test
    fun failsWhenAFunctionHasFewerThanTwoDefinedPoints() {
        val message = plot("sqrt(x)", xMin = -5.0, xMax = -1.0).exceptionOrNull()?.message.orEmpty()

        assertTrue(message, message.contains("fewer than 2 defined points"))
    }

    @Test
    fun rejectsAVariableOtherThanX() {
        assertTrue(plot("y = z + x", xMin = 0.0, xMax = 1.0).isFailure)
        assertTrue(plot("sqrt(y)", xMin = 0.0, xMax = 1.0).isFailure)
    }

    @Test
    fun rejectsFunctionsOutsideTheAllowList() {
        assertTrue(plot("rand(x)", xMin = 0.0, xMax = 1.0).isFailure)
        assertTrue(plot("randRange(0, 1, 0.1)", xMin = 0.0, xMax = 1.0).isFailure)
    }

    @Test
    fun rejectsAnUnreadableExpression() {
        assertTrue(plot("sqrt(x", xMin = 0.0, xMax = 1.0).isFailure)
    }

    @Test
    fun rejectsMoreFunctionsThanSeriesTheChartCanShow() {
        val functions = listOf("x", "2*x", "3*x", "4*x").map { PlotFunction(it) }

        assertTrue(plotFunctions(null, functions, 0.0, 1.0).isFailure)
    }

    @Test
    fun rejectsARangeTooNarrowForDistinctRoundedXValues() {
        assertTrue(plot("x", xMin = 0.0, xMax = 0.01).isFailure)
        assertTrue(plot("x", xMin = 1.0, xMax = 0.0).isFailure)
    }

    @Test
    fun rejectsXValuesBeyondTheNumericAxisLimit() {
        assertTrue(plot("x", xMin = -1_001.0, xMax = 0.0).isFailure)
        assertTrue(plot("x", xMin = 0.0, xMax = Double.NaN).isFailure)
    }

    @Test
    fun rejectsAnExpressionLongerThanTheLimit() {
        val expression = "x" + "+x".repeat(100)

        assertTrue(plot(expression, xMin = 0.0, xMax = 1.0).isFailure)
    }

    @Test
    fun trimsAndLimitsTheTitle() {
        val spec = plotFunctions("  ${"T".repeat(100)}  ", listOf(PlotFunction("x")), 0.0, 1.0).getOrThrow()

        assertEquals("T".repeat(80), spec.title)
        assertEquals(null, plotFunctions("   ", listOf(PlotFunction("x")), 0.0, 1.0).getOrThrow().title)
    }

    @Test
    fun namesASeriesAfterItsNameOrItsExpressionWithoutTheYPrefix() {
        val spec = plotFunctions(
            title = null,
            functions = listOf(PlotFunction("y = sqrt(x)"), PlotFunction("x^2", name = " Square ")),
            xMin = 0.0,
            xMax = 1.0,
        ).getOrThrow()

        assertEquals(listOf("sqrt(x)", "Square"), spec.series.map { it.name })
    }

    @Test
    fun givesEachFunctionItsOwnSeries() {
        val spec = plotFunctions(
            title = "Two curves",
            functions = listOf(PlotFunction("y = x"), PlotFunction("y = -x")),
            xMin = -1.0,
            xMax = 1.0,
        ).getOrThrow()

        assertEquals(ChartType.LINE, spec.type)
        assertEquals("Two curves", spec.title)
        assertEquals(2, spec.series.size)
        assertTrue(spec.labels.isEmpty())
    }

    @Test
    fun theChartWritesAsJsonThatParsesBackToTheSameSpec() {
        val spec = plotFunctions("Circle", listOf(PlotFunction("sqrt(4 - x^2)", name = "top")), -2.0, 2.0).getOrThrow()

        assertEquals(spec, parseChartSpec(spec.toJson()))
    }

    private fun plot(expression: String, xMin: Double = -1.0, xMax: Double = 1.0) =
        plotFunctions(title = null, functions = listOf(PlotFunction(expression)), xMin = xMin, xMax = xMax)
}
