package com.example.aichat.ui.reply

import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class ChartSpecTest {

    @Test
    fun parsesAColumnChartWithItsTitle() {
        assertEquals(
            ChartSpec(ChartType.COLUMN, "Sales", listOf("Jan", "Feb"), listOf(ChartSeries(values = listOf(4f, 7.5f)))),
            parseChartSpec("""{"type": "column", "title": "Sales", "labels": ["Jan", "Feb"], "series": [{"values": [4, 7.5]}]}"""),
        )
    }

    @Test
    fun parsesALineChartWithoutATitle() {
        assertEquals(
            ChartSpec(ChartType.LINE, null, listOf("Mon"), listOf(ChartSeries(values = listOf(3f)))),
            parseChartSpec("""{"type": "line", "labels": ["Mon"], "series": [{"values": [3]}]}"""),
        )
    }

    @Test
    fun parsesSeveralNamedSeriesInTheirOrder() {
        assertEquals(
            ChartSpec(
                ChartType.LINE,
                null,
                listOf("Jan", "Feb"),
                listOf(ChartSeries("High", listOf(5f, 6f)), ChartSeries("Low", listOf(1f, 2f))),
            ),
            parseChartSpec(
                """{"type": "line", "labels": ["Jan", "Feb"], "series": [{"name": "High", "values": [5, 6]}, {"name": "Low", "values": [1, 2]}]}""",
            ),
        )
    }

    @Test
    fun ignoresKeysItDoesNotKnow() {
        assertEquals(
            ChartSpec(ChartType.LINE, null, listOf("a"), listOf(ChartSeries(values = listOf(1f)))),
            parseChartSpec("""{"type": "line", "color": "red", "labels": ["a"], "series": [{"values": [1], "color": "red"}]}"""),
        )
    }

    @Test
    fun parsesAPieChartWithItsSlices() {
        assertEquals(
            ChartSpec(ChartType.PIE, "Time", listOf("Work", "Sleep"), listOf(ChartSeries(values = listOf(9f, 7f)))),
            parseChartSpec("""{"type": "pie", "title": "Time", "labels": ["Work", "Sleep"], "series": [{"values": [9, 7]}]}"""),
        )
    }

    @Test
    fun parsesAPieChartWithTheMostSlicesItsPaletteHas() {
        val labels = (1..MaxPieSlices).map { "s$it" }
        assertEquals(
            ChartSpec(ChartType.PIE, null, labels, listOf(ChartSeries(values = labels.map { 1f }))),
            parseChartSpec(
                """{"type": "pie", "labels": ${labels.joinToString(",", "[", "]") { "\"$it\"" }}, """ +
                    """"series": [{"values": [${labels.joinToString(",") { "1" }}]}]}""",
            ),
        )
    }

    @Test
    fun keepsAZeroSliceWhileTheTotalIsPositive() {
        assertEquals(
            ChartSpec(ChartType.PIE, null, listOf("a", "b"), listOf(ChartSeries(values = listOf(0f, 3f)))),
            parseChartSpec("""{"type": "pie", "labels": ["a", "b"], "series": [{"values": [0, 3]}]}"""),
        )
    }

    @Test
    fun rejectsAPieChartWithSeveralSeries() {
        assertNull(
            parseChartSpec(
                """{"type": "pie", "labels": ["a"], "series": [{"values": [1]}, {"values": [2]}]}""",
            ),
        )
    }

    @Test
    fun rejectsAPieChartWithANegativePart() {
        assertNull(parseChartSpec("""{"type": "pie", "labels": ["a", "b"], "series": [{"values": [5, -1]}]}"""))
    }

    @Test
    fun rejectsAPieChartWhosePartsAddUpToZeroOrOverflow() {
        assertNull(parseChartSpec("""{"type": "pie", "labels": ["a", "b"], "series": [{"values": [0, 0]}]}"""))
        assertNull(parseChartSpec("""{"type": "pie", "labels": ["a", "b"], "series": [{"values": [3e38, 3e38]}]}"""))
    }

    @Test
    fun rejectsAPieChartWithMoreSlicesThanTheThemeHasColors() {
        val labels = (1..MaxPieSlices + 1).joinToString(",") { "\"s$it\"" }
        val values = (1..MaxPieSlices + 1).joinToString(",") { "1" }
        assertNull(parseChartSpec("""{"type": "pie", "labels": [$labels], "series": [{"values": [$values]}]}"""))
    }

    @Test
    fun rejectsAnUnknownChartType() {
        assertNull(parseChartSpec("""{"type": "bar", "labels": ["a"], "series": [{"values": [1]}]}"""))
    }

    @Test
    fun rejectsTheOldSingleValuesFormat() {
        assertNull(parseChartSpec("""{"type": "column", "labels": ["a"], "values": [1]}"""))
    }

    @Test
    fun rejectsLabelsAndValuesOfDifferentLengths() {
        assertNull(parseChartSpec("""{"type": "column", "labels": ["a", "b"], "series": [{"values": [1]}]}"""))
    }

    @Test
    fun rejectsASeriesWhoseLengthDiffersFromTheLabels() {
        assertNull(
            parseChartSpec(
                """{"type": "line", "labels": ["a", "b"], "series": [{"name": "x", "values": [1, 2]}, {"name": "y", "values": [1]}]}""",
            ),
        )
    }

    @Test
    fun rejectsAChartWithNoLabelsOrNoSeries() {
        assertNull(parseChartSpec("""{"type": "column", "labels": [], "series": [{"values": []}]}"""))
        assertNull(parseChartSpec("""{"type": "column", "labels": ["a"], "series": []}"""))
    }

    @Test
    fun rejectsMoreSeriesThanTheThemeHasColors() {
        val series = (1..MaxChartSeries + 1).joinToString(",") { """{"name": "s$it", "values": [1]}""" }
        assertNull(parseChartSpec("""{"type": "line", "labels": ["a"], "series": [$series]}"""))
    }

    @Test
    fun rejectsASeriesWithoutANameWhenThereAreSeveral() {
        assertNull(
            parseChartSpec(
                """{"type": "line", "labels": ["a"], "series": [{"name": "x", "values": [1]}, {"values": [2]}]}""",
            ),
        )
    }

    @Test
    fun rejectsANonFiniteValue() {
        assertNull(parseChartSpec("""{"type": "line", "labels": ["a"], "series": [{"values": [1e400]}]}"""))
    }

    @Test
    fun rejectsMalformedJson() {
        assertNull(parseChartSpec("""{"type": "column", "labels": ["a"""))
    }

    @Test
    fun parsesALineChartOnANumericXAxisWithRepeatedXValues() {
        assertEquals(
            ChartSpec(
                ChartType.LINE,
                null,
                emptyList(),
                listOf(ChartSeries(name = "circle", values = listOf(1f, -1f, 0f), x = listOf(0.0, 0.0, 1.0))),
            ),
            parseChartSpec("""{"type": "line", "series": [{"name": "circle", "x": [0, 0, 1], "values": [1, -1, 0]}]}"""),
        )
    }

    @Test
    fun rejectsNumericXTogetherWithLabels() {
        assertNull(parseChartSpec("""{"type": "line", "labels": ["a"], "series": [{"values": [1], "x": [0]}]}"""))
    }

    @Test
    fun rejectsNumericXWithADifferentCountFromTheValues() {
        assertNull(parseChartSpec("""{"type": "line", "series": [{"values": [1, 2], "x": [0]}]}"""))
    }

    @Test
    fun rejectsMoreValuesAtOneXThanTheChartAllows() {
        assertNull(parseChartSpec("""{"type": "line", "series": [{"values": [1, 2, 3, 4], "x": [0, 0, 0, 0]}]}"""))
    }

    @Test
    fun rejectsNumericXOnAColumnChart() {
        assertNull(parseChartSpec("""{"type": "column", "series": [{"values": [1], "x": [0]}]}"""))
    }

    @Test
    fun rejectsNumericXOnlyOnSomeSeries() {
        assertNull(
            parseChartSpec(
                """{"type": "line", "series": [{"name": "a", "values": [1], "x": [0]}, {"name": "b", "values": [2]}]}""",
            ),
        )
    }

    @Test
    fun splitsRepeatedXValuesIntoCurvesThatFollowTheNearestValue() {
        val spec = checkNotNull(parseChartSpec("""{"type": "line", "series": [{"x": [0, 1, 0, 1], "values": [5, 2, -5, -2]}]}"""))
        assertEquals(
            listOf(LineCurve(0, listOf(0.0, 1.0), listOf(-5f, -2f)), LineCurve(0, listOf(0.0, 1.0), listOf(5f, 2f))),
            spec.lineCurves(),
        )
    }

    @Test
    fun aSingleValueAtAnXJoinsEveryOpenCurve() {
        val spec = checkNotNull(parseChartSpec("""{"type": "line", "series": [{"x": [0, 0, 1], "values": [5, -5, 2]}]}"""))
        assertEquals(
            listOf(LineCurve(0, listOf(0.0, 1.0), listOf(-5f, 2f)), LineCurve(0, listOf(0.0, 1.0), listOf(5f, 2f))),
            spec.lineCurves(),
        )
    }

    @Test
    fun aCircleWrittenAsItsHalvesClosesWhereOneValueIsAlone() {
        // x = -1 and x = 1 each have one value, y = 0, so both halves start and end at the same points.
        val spec = checkNotNull(
            parseChartSpec("""{"type": "line", "series": [{"x": [-1, 0, 0, 1], "values": [0, -1, 1, 0]}]}"""),
        )
        assertEquals(
            listOf(
                LineCurve(0, listOf(-1.0, 0.0, 1.0), listOf(0f, -1f, 0f)),
                LineCurve(0, listOf(-1.0, 0.0, 1.0), listOf(0f, 1f, 0f)),
            ),
            spec.lineCurves(),
        )
    }

    @Test
    fun aSeriesOnLabelsIsOneCurveThroughItsValuesForEachSeries() {
        val spec = checkNotNull(
            parseChartSpec(
                """{"type": "line", "labels": ["a", "b"], "series": [{"name": "x", "values": [1, 2]}, {"name": "y", "values": [3, 4]}]}""",
            ),
        )
        assertEquals(
            listOf(LineCurve(0, listOf(0.0, 1.0), listOf(1f, 2f)), LineCurve(1, listOf(0.0, 1.0), listOf(3f, 4f))),
            spec.lineCurves(),
        )
    }

    @Test
    fun rejectsNumericXBeyondTheRangeTheChartCanDraw() {
        assertNull(
            parseChartSpec("""{"type": "line", "series": [{"name": "far", "x": [0, 5000], "values": [1, 2]}]}"""),
        )
    }

    @Test
    fun roundsNumericXToFourDecimalPlaces() {
        assertEquals(
            listOf(0.1235, 2.9877),
            parseChartSpec("""{"type": "line", "series": [{"name": "p", "x": [0.123456, 2.98769], "values": [1, 2]}]}""")
                ?.series?.single()?.x,
        )
    }

    @Test
    fun aHeartWithFullPrecisionXValuesIsDrawableByVico() {
        // A parametric heart, sampled with x values that do not fall on a short decimal grid.
        val samples = (0 until 96).map { i ->
            val t = 2 * PI * i / 96
            val x = 16 * sin(t).let { it * it * it }
            val y = 13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)
            x to y
        }
        val xs = samples.joinToString { it.first.toString() }
        val ys = samples.joinToString { it.second.toString() }
        val spec = parseChartSpec("""{"type": "line", "series": [{"name": "heart", "x": [$xs], "values": [$ys]}]}""")
        assertNotNull(spec)
        // Vico throws when the gaps between x values need more than four decimal places; the chart must not.
        val model = CartesianChartModel(
            LineCartesianLayerModel.build { spec!!.lineCurves().forEach { series(it.x, it.y) } },
        )
        model.getXDeltaGcd()
    }

    @Test
    fun parsesTheWidthAndHeightTheModelChose() {
        assertEquals(
            ChartSpec(ChartType.COLUMN, null, listOf("a"), listOf(ChartSeries(values = listOf(1f))), width = 280.0, height = 200.0),
            parseChartSpec("""{"type": "column", "width": 280, "height": 200, "labels": ["a"], "series": [{"values": [1]}]}"""),
        )
    }

    @Test
    fun keepsAWidthAndHeightWithinTheRangeTheChartCanBeDrawnAt() {
        val spec = parseChartSpec("""{"type": "line", "width": 50, "height": 2000, "labels": ["a"], "series": [{"values": [1]}]}""")
        assertEquals(MinChartDp, spec?.width)
        assertEquals(MaxChartDp, spec?.height)
    }

    @Test
    fun dropsAWidthOrHeightThatIsNotPositiveAndKeepsTheChart() {
        val spec = parseChartSpec("""{"type": "pie", "width": 0, "height": -5, "labels": ["a", "b"], "series": [{"values": [1, 2]}]}""")
        assertNotNull(spec)
        assertNull(spec?.width)
        assertNull(spec?.height)
    }
}
