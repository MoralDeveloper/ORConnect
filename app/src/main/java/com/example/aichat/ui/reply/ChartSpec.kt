package com.example.aichat.ui.reply

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The most series one chart can show. Each series takes one of the theme's primary, secondary and tertiary colors. */
internal const val MaxChartSeries = 3

/**
 * A chart described by the model in a fenced block whose info string is `chart`, as JSON such as
 * `{"type": "column", "title": "Sales", "labels": ["Jan", "Feb"], "series": [{"name": "2025", "values": [4, 7]}]}`.
 * Each value of a series is paired by position with [labels]. Charts with more than one series need a [ChartSeries.name]
 * for each series, which the legend shows.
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
}

private val ChartJson = Json { ignoreUnknownKeys = true }

/**
 * Reads the JSON of a `chart` block. Returns null when the JSON is malformed, the type is unknown, there are no labels
 * or series, there are more than [MaxChartSeries] series, a series has no values, the labels and the values of a series
 * differ in count, a value is not a finite number, or a series has no name in a chart with several series. The block is
 * then shown as code.
 */
internal fun parseChartSpec(json: String): ChartSpec? {
    val spec = runCatching { ChartJson.decodeFromString<ChartSpec>(json) }.getOrNull() ?: return null
    val valid = spec.labels.isNotEmpty() &&
        spec.series.isNotEmpty() &&
        spec.series.size <= MaxChartSeries &&
        spec.series.all { series ->
            series.values.isNotEmpty() &&
                series.values.size == spec.labels.size &&
                series.values.all { it.isFinite() } &&
                (spec.series.size == 1 || !series.name.isNullOrBlank())
        }
    return spec.takeIf { valid }
}
