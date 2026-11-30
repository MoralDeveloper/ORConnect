package com.example.aichat.ui.reply

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The most series one column or line chart can show. Each series takes one of the theme's primary, secondary and tertiary colors. */
internal const val MaxChartSeries = 3

/** The most slices one pie chart can show. Each slice takes one of the colors of the pie chart's palette. */
internal const val MaxPieSlices = 6

/**
 * A chart described by the model in a fenced block whose info string is `chart`, as JSON such as
 * `{"type": "column", "title": "Sales", "labels": ["Jan", "Feb"], "series": [{"name": "2025", "values": [4, 7]}]}`.
 * Each value of a series is paired by position with [labels]. Charts with more than one series need a [ChartSeries.name]
 * for each series, which the legend shows. A pie chart has exactly one series, whose values are the parts of a whole,
 * and its [labels] name the slices.
 */
@Serializable
internal data class ChartSpec(
    val type: ChartType,
    val title: String? = null,
    val labels: List<String>,
    val series: List<ChartSeries>,
)

@Serializable
internal data class ChartSeries(
    val name: String? = null,
    val values: List<Float>,
)

@Serializable
internal enum class ChartType {
    @SerialName("column") COLUMN,
    @SerialName("line") LINE,
    @SerialName("pie") PIE,
}

private val ChartJson = Json { ignoreUnknownKeys = true }

/**
 * Reads the JSON of a `chart` block. Returns null when the JSON is malformed, the type is unknown, there are no labels
 * or series, a series has no values, the labels and the values of a series differ in count, a value is not a finite
 * number, or the chart breaks the rules of its type: a pie chart needs exactly one series of non-negative values with a
 * positive total, and at most [MaxPieSlices] labels. The block is then shown as code.
 */
internal fun parseChartSpec(json: String): ChartSpec? {
    val spec = runCatching { ChartJson.decodeFromString<ChartSpec>(json) }.getOrNull() ?: return null
    return spec.takeIf { it.isValid() }
}

private fun ChartSpec.isValid(): Boolean {
    val shapeIsValid = labels.isNotEmpty() && series.isNotEmpty() && series.all { series ->
        series.values.isNotEmpty() &&
            series.values.size == labels.size &&
            series.values.all { it.isFinite() }
    }
    if (!shapeIsValid) return false
    return when (type) {
        ChartType.COLUMN, ChartType.LINE ->
            series.size <= MaxChartSeries && (series.size == 1 || series.all { !it.name.isNullOrBlank() })
        ChartType.PIE -> {
            // The parts must be non-negative amounts that add up to a finite, positive whole.
            labels.size <= MaxPieSlices &&
                series.size == 1 &&
                series.single().values.let { values ->
                    values.all { it >= 0f } && values.sum().let { it.isFinite() && it > 0f }
                }
        }
    }
}
