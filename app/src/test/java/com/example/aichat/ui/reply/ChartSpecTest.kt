package com.example.aichat.ui.reply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
}
