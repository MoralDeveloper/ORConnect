package com.example.aichat.ui.reply

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A chart described by the model in a fenced block whose info string is `chart`, as JSON such as
 * `{"type": "column", "title": "Sales", "labels": ["Jan", "Feb"], "values": [4, 7]}`. [labels] and [values] are
 * paired by position.
 */
@Serializable
internal data class ChartSpec(
    val type: ChartType,
    val title: String? = null,
    val labels: List<String>,
    val values: List<Float>,
)

@Serializable
internal enum class ChartType {
    @SerialName("column") COLUMN,
    @SerialName("line") LINE,
}

private val ChartJson = Json { ignoreUnknownKeys = true }

/**
 * Reads the JSON of a `chart` block. Returns null when the JSON is malformed, the type is unknown, there are no values,
 * the labels and values differ in count, or a value is not a finite number. The block is then shown as code.
 */
internal fun parseChartSpec(json: String): ChartSpec? {
    val spec = runCatching { ChartJson.decodeFromString<ChartSpec>(json) }.getOrNull() ?: return null
    val valid = spec.values.isNotEmpty() &&
        spec.labels.size == spec.values.size &&
        spec.values.all { it.isFinite() }
    return spec.takeIf { valid }
}
