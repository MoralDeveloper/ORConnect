package com.example.aichat.ui.reply

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.round

/** The most series one column or line chart can show. Each series takes one of the theme's primary, secondary and tertiary colors. */
internal const val MaxChartSeries = 3

/** The most slices one pie chart can show. Each slice takes one of the colors of the pie chart's palette. */
internal const val MaxPieSlices = 6

/** The most values one series of a line chart on a numeric x-axis can have at the same x. */
internal const val MaxValuesPerX = 3

/**
 * The largest magnitude of an x value on a numeric x-axis. Vico's check on x spacing fails for larger values with
 * fine decimals, and throws while drawing, so such a chart is shown as code instead.
 */
internal const val MaxNumericX = 1_000.0

/** The smallest and largest width or height, in dp, that the model can ask for. A width is also kept within the reply. */
internal const val MinChartDp = 120.0
internal const val MaxChartDp = 600.0

/**
 * A chart described by the model in a fenced block whose info string is `chart`, as JSON such as
 * `{"type": "column", "title": "Sales", "labels": ["Jan", "Feb"], "series": [{"name": "2025", "values": [4, 7]}]}`.
 * Each value of a series is paired by position with [labels]. Charts with more than one series need a [ChartSeries.name]
 * for each series, which the legend shows. A pie chart has exactly one series, whose values are the parts of a whole,
 * and its [labels] name the slices.
 *
 * A line chart can have a numeric x-axis instead: then [labels] is empty and every series has [ChartSeries.x], one
 * number for each value. An x may repeat, with up to [MaxValuesPerX] values, for a curve that doubles back.
 *
 * [width] and [height] are optional sizes in dp, chosen by the model. Each is kept within [MinChartDp] and [MaxChartDp],
 * and a missing or non-positive size leaves the default.
 */
@Serializable
internal data class ChartSpec(
    val type: ChartType,
    val title: String? = null,
    val labels: List<String> = emptyList(),
    val series: List<ChartSeries>,
    val width: Double? = null,
    val height: Double? = null,
) {
    /** True when the x-axis is numeric, given by the [ChartSeries.x] values, rather than by [labels]. */
    fun usesNumericX(): Boolean = series.any { it.x != null }
}

@Serializable
internal data class ChartSeries(
    val name: String? = null,
    val values: List<Float>,
    val x: List<Double>? = null,
)

@Serializable
internal enum class ChartType {
    @SerialName("column") COLUMN,
    @SerialName("line") LINE,
    @SerialName("pie") PIE,
}

/**
 * One curve of a line chart, through some of the points of one series. A series on a numeric x-axis can have several
 * values at the same x. The curves follow the values from one x to the next: at each x, every value continues the open
 * curve whose last value is nearest, and a value with no open curve left starts a new one from where the nearest curve
 * was. A single value at an x joins every open curve, so a circle written as its two halves closes at its ends.
 */
internal data class LineCurve(val seriesIndex: Int, val x: List<Double>, val y: List<Float>)

/** The curves of every series, in the order of [ChartSpec.series]. A series on labels has one curve, through its values. */
internal fun ChartSpec.lineCurves(): List<LineCurve> = series.flatMapIndexed { index, item ->
    item.curves(seriesIndex = index, labelCount = labels.size)
}

private typealias CurvePoint = Pair<Double, Float>

private fun ChartSeries.curves(seriesIndex: Int, labelCount: Int): List<LineCurve> {
    val xs = x ?: List(labelCount) { it.toDouble() }
    val valuesAtX = sortedMapOf<Double, MutableList<Float>>()
    xs.zip(values).forEach { (xValue, yValue) -> valuesAtX.getOrPut(xValue) { mutableListOf() }.add(yValue) }
    val curves = mutableListOf<MutableList<CurvePoint>>()
    valuesAtX.forEach { (xValue, yValues) ->
        val sorted = yValues.sorted()
        when {
            curves.isEmpty() -> sorted.forEach { curves.add(mutableListOf(xValue to it)) }
            sorted.size == 1 -> curves.forEach { it.add(xValue to sorted.single()) }
            else -> continueCurvesAt(curves, xValue, sorted)
        }
    }
    return curves.map { points -> LineCurve(seriesIndex, points.map { it.first }, points.map { it.second }) }
}

/** Adds the ascending [values] at [xValue] to the [curves], each value to the open curve whose last value is nearest. */
private fun continueCurvesAt(curves: MutableList<MutableList<CurvePoint>>, xValue: Double, values: List<Float>) {
    val previous = curves.map { it.last() }
    val open = curves.indices.toMutableList()
    values.forEach { value ->
        val nearest = open.minByOrNull { abs(previous[it].second - value) }
        if (nearest != null) {
            open.remove(nearest)
            curves[nearest].add(xValue to value)
        } else {
            val source = previous.indices.minBy { abs(previous[it].second - value) }
            curves.add(mutableListOf(previous[source], xValue to value))
        }
    }
}

private val ChartJson = Json { ignoreUnknownKeys = true }

/**
 * Reads the JSON of a `chart` block. Returns null when the JSON is malformed, the type is unknown, a series has no
 * values, a value is not a finite number, or the chart breaks the rules of its type. For a column or line chart on
 * labels, the labels and the values of each series must match in count. A line chart on a numeric x-axis has no labels,
 * every series has an x for each value, and no x repeats more than [MaxValuesPerX] times. A pie chart needs exactly one
 * series of non-negative values with a positive total, and at most [MaxPieSlices] labels. The block is then shown as code.
 * A width or height that is not a positive number is dropped, and one outside the range is moved to its nearest end.
 */
internal fun parseChartSpec(json: String): ChartSpec? {
    val spec = runCatching { ChartJson.decodeFromString<ChartSpec>(json) }.getOrNull() ?: return null
    return spec.takeIf { it.isValid() }?.withXRoundedToFourDecimals()?.withSizeWithinRange()
}

/** Keeps a chosen width and height within [MinChartDp] and [MaxChartDp], and drops one that is not a positive number. */
private fun ChartSpec.withSizeWithinRange(): ChartSpec = copy(
    width = width?.let(::sizeWithinRange),
    height = height?.let(::sizeWithinRange),
)

private fun sizeWithinRange(dp: Double): Double? =
    if (dp.isFinite() && dp > 0.0) dp.coerceIn(MinChartDp, MaxChartDp) else null

/**
 * Vico refuses x values that need more than four decimal places to be told apart, and throws while drawing. The x values
 * are kept as doubles, because floats cannot hold 0.0001 steps exactly enough for Vico's check. Rounding them here keeps
 * a curve such as a heart, written with long decimals, drawable; points that round to the same x are then split into
 * curves like any other repeated x.
 */
private fun ChartSpec.withXRoundedToFourDecimals(): ChartSpec = copy(
    series = series.map { item -> item.copy(x = item.x?.map { roundToFourDecimals(it) }) },
)

private fun roundToFourDecimals(value: Double): Double = round(value * 10_000) / 10_000

private fun ChartSpec.isValid(): Boolean {
    val valuesAreFinite = series.isNotEmpty() &&
        series.all { item -> item.values.isNotEmpty() && item.values.all { it.isFinite() } }
    if (!valuesAreFinite) return false
    return if (usesNumericX()) isValidNumericLine() else isValidOnLabels()
}

private fun ChartSpec.isValidNumericLine(): Boolean {
    val xsAreValid = series.all { item ->
        val xs = item.x
        xs != null && xs.size == item.values.size && xs.all { it.isFinite() && abs(it) <= MaxNumericX } &&
            xs.groupingBy { it }.eachCount().values.all { it <= MaxValuesPerX }
    }
    return type == ChartType.LINE && labels.isEmpty() && xsAreValid &&
        series.size <= MaxChartSeries && hasSeriesNames()
}

private fun ChartSpec.isValidOnLabels(): Boolean {
    val shapeIsValid = labels.isNotEmpty() && series.all { it.values.size == labels.size }
    if (!shapeIsValid) return false
    return when (type) {
        ChartType.COLUMN, ChartType.LINE -> series.size <= MaxChartSeries && hasSeriesNames()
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

/** A single series needs no name; several series need a name each, for the legend. */
private fun ChartSpec.hasSeriesNames(): Boolean =
    series.size == 1 || series.all { !it.name.isNullOrBlank() }
