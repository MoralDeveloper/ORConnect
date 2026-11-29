package com.example.aichat.ui.reply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChartSpecTest {

    @Test
    fun parsesAColumnChartWithItsTitle() {
        assertEquals(
            ChartSpec(ChartType.COLUMN, "Sales", listOf("Jan", "Feb"), listOf(4f, 7.5f)),
            parseChartSpec("""{"type": "column", "title": "Sales", "labels": ["Jan", "Feb"], "values": [4, 7.5]}"""),
        )
    }

    @Test
    fun parsesALineChartWithoutATitle() {
        assertEquals(
            ChartSpec(ChartType.LINE, null, listOf("Mon"), listOf(3f)),
            parseChartSpec("""{"type": "line", "labels": ["Mon"], "values": [3]}"""),
        )
    }

    @Test
    fun ignoresKeysItDoesNotKnow() {
        assertEquals(
            ChartSpec(ChartType.LINE, null, listOf("a"), listOf(1f)),
            parseChartSpec("""{"type": "line", "color": "red", "labels": ["a"], "values": [1]}"""),
        )
    }

    @Test
    fun rejectsAnUnknownChartType() {
        assertNull(parseChartSpec("""{"type": "pie", "labels": ["a"], "values": [1]}"""))
    }

    @Test
    fun rejectsLabelsAndValuesOfDifferentLengths() {
        assertNull(parseChartSpec("""{"type": "column", "labels": ["a", "b"], "values": [1]}"""))
    }

    @Test
    fun rejectsAChartWithNoValues() {
        assertNull(parseChartSpec("""{"type": "column", "labels": [], "values": []}"""))
    }

    @Test
    fun rejectsANonFiniteValue() {
        assertNull(parseChartSpec("""{"type": "line", "labels": ["a"], "values": [1e400]}"""))
    }

    @Test
    fun rejectsMalformedJson() {
        assertNull(parseChartSpec("""{"type": "column", "labels": ["a"""))
    }
}
