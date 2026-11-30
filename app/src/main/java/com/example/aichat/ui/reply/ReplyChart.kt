package com.example.aichat.ui.reply

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnModel
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round

/**
 * Draws a `chart` block of a reply. A column or line chart shows [ChartSpec.labels] on its x-axis, or numbers when the
 * chart has a numeric x-axis. Each series is drawn as its own set of columns or as its own lines, in a color of the
 * Material 3 theme. A legend names the series when there are several. A pie chart is drawn by [ReplyPieChart].
 */
@Composable
internal fun ReplyChart(spec: ChartSpec, modifier: Modifier = Modifier) {
    if (spec.type == ChartType.PIE) {
        ReplyPieChart(spec, modifier)
    } else {
        val modelProducer = remember { CartesianChartModelProducer() }
        LaunchedEffect(spec) { modelProducer.setChart(spec) }
        DrawChart(spec, modelProducer, modifier)
    }
}

/**
 * Puts the values of every series of [spec] into the model, one series per entry. Vico applies a transaction
 * asynchronously, so the chart is drawn only after this call completes.
 */
internal suspend fun CartesianChartModelProducer.setChart(spec: ChartSpec) {
    runTransaction {
        when (spec.type) {
            ChartType.COLUMN -> columnModel { spec.series.forEach { series(it.values) } }
            ChartType.LINE -> lineModel { spec.lineCurves().forEach { series(it.x, it.y) } }
            ChartType.PIE -> error("Pie charts are filled by setPie")
        }
    }
}

/** Draws [spec] from a [modelProducer] that already holds its values, as filled by [setChart]. */
@Composable
internal fun DrawChart(spec: ChartSpec, modelProducer: CartesianChartModelProducer, modifier: Modifier = Modifier) {
    val xFormatter = remember(spec) { CartesianValueFormatter { _, x, _ -> spec.xLabel(x) } }
    val numericX = spec.usesNumericX()
    val colors = seriesColors()
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    ProvideVicoTheme(
        theme = rememberM3VicoTheme(columnCartesianLayerColors = colors, lineCartesianLayerColors = colors),
    ) {
        val layer = when (spec.type) {
            ChartType.COLUMN -> rememberColumnCartesianLayer()
            ChartType.LINE -> rememberLineCartesianLayer(lineProvider = rememberSmoothLines(spec, colors))
            ChartType.PIE -> error("Pie charts are drawn by DrawPieChart")
        }
        val chart = rememberCartesianChart(
            layer,
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = xFormatter),
            // A numeric x-axis gets readable steps between its labels, instead of one label for every x-value.
            getXStep = { model, minX, maxX -> if (numericX) niceTickStep(maxX - minX) else model.getXDeltaGcd() },
        )
        // Vico opens a chart at a fixed zoom, which crops a numeric x-axis, so such a chart starts fitted to its content.
        // Charts on labels keep Vico's default zoom.
        val initialZoom = remember(numericX) {
            if (numericX) Zoom.Content else Zoom.max(Zoom.fixed(), Zoom.Content)
        }
        val zoomState = rememberVicoZoomState(initialZoom = initialZoom)
        val description = stringResource(R.string.chart_description)
        Column(modifier = modifier.fillMaxWidth()) {
            spec.title?.let { Text(text = it, style = MaterialTheme.typography.titleSmall) }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val chartWidth = spec.widthWithin(maxWidth, screenWidth)
                val chartHeight = spec.heightWithin(screenHeight, default = if (numericX) equalScaleHeight(spec, chartWidth) else DefaultChartHeight)
                CartesianChartHost(
                    chart = chart,
                    modelProducer = modelProducer,
                    modifier = Modifier
                        .width(chartWidth)
                        .height(chartHeight)
                        .semantics { contentDescription = description },
                    zoomState = zoomState,
                )
            }
            if (spec.series.size > 1) {
                ChartLegend(spec.series.mapIndexed { index, series -> colors[index] to series.name.orEmpty() })
            }
        }
    }
}

/**
 * One color per series, in the order of [ChartSpec.series]. The colors are the same for columns, lines and the legend,
 * and there are exactly [MaxChartSeries] of them.
 */
@Composable
private fun seriesColors(): List<Color> = MaterialTheme.colorScheme.run { listOf(primary, secondary, tertiary) }

/** A line for each curve of [spec], curved through its points and colored like its series, so the lines match the legend. */
@Composable
private fun rememberSmoothLines(spec: ChartSpec, colors: List<Color>): LineCartesianLayer.LineProvider =
    remember(spec, colors) {
        LineCartesianLayer.LineProvider.series(
            spec.lineCurves().map { curve ->
                LineCartesianLayer.Line(
                    fill = LineCartesianLayer.LineFill.single(Fill(colors[curve.seriesIndex])),
                    interpolator = LineCartesianLayer.Interpolator.catmullRom(),
                )
            },
        )
    }

/** The y-axis and x-axis labels take space around the plot, so the plot is this much smaller than the chart. */
private val YAxisLabelWidth = 40.dp
private val XAxisLabelHeight = 28.dp
private val MinNumericChartHeight = 200.dp
private val MaxNumericChartHeight = 420.dp

/** The height of a chart whose height the model did not choose. */
internal val DefaultChartHeight = 240.dp

/**
 * The width of this chart in a reply [available] wide: the fraction of [screenWidth] that the model chose, at most
 * [available], or all of [available] when the model chose no width.
 */
internal fun ChartSpec.widthWithin(available: Dp, screenWidth: Dp): Dp =
    width?.let { screenWidth * it.toFloat() }?.coerceAtMost(available) ?: available

/** The height of this chart: the fraction of [screenHeight] that the model chose, or [default] when it chose none. */
internal fun ChartSpec.heightWithin(screenHeight: Dp, default: Dp): Dp =
    height?.let { screenHeight * it.toFloat() } ?: default

/**
 * The height of a numeric x-axis chart that is [width] wide, with one unit of y the same length as one unit of x, so a
 * circle is round. It is kept within [MinNumericChartHeight] and [MaxNumericChartHeight], so a very tall or flat
 * function is drawn with the scale of the nearest allowed height instead.
 */
private fun equalScaleHeight(spec: ChartSpec, width: Dp): Dp {
    val xs = spec.lineCurves().flatMap { it.x }
    val ys = spec.series.flatMap { it.values }.map { it.toDouble() }
    val xSpan = (xs.maxOrNull() ?: 0.0) - (xs.minOrNull() ?: 0.0)
    val ySpan = (ys.maxOrNull() ?: 0.0) - (ys.minOrNull() ?: 0.0)
    if (xSpan <= 0.0 || ySpan <= 0.0) return DefaultChartHeight
    val plotWidth = width - YAxisLabelWidth
    return (plotWidth * (ySpan / xSpan).toFloat() + XAxisLabelHeight).coerceIn(MinNumericChartHeight, MaxNumericChartHeight)
}

/** The label of the x-axis at [x]: the label of that position, or the number itself on a numeric x-axis. */
private fun ChartSpec.xLabel(x: Double): String =
    if (usesNumericX()) formatAxisNumber(x) else labels.getOrElse(x.toInt()) { "" }

/** A step of 1, 2, 2.5 or 5 times a power of ten that gives about five labels across [span]. */
private fun niceTickStep(span: Double): Double {
    val raw = span / 5
    if (raw <= 0.0 || !raw.isFinite()) return 1.0
    val magnitude = 10.0.pow(floor(log10(raw)))
    return listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * magnitude }.first { it >= raw }
}

/** Rounds [value] to two decimals, without a trailing ".0" for whole numbers. */
private fun formatAxisNumber(value: Double): String {
    val rounded = round(value * 100) / 100
    return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString() else rounded.toString()
}

/** Names the series or slices of a chart, each entry with the [Color] it is drawn in. */
@Composable
internal fun ChartLegend(entries: List<Pair<Color, String>>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        entries.forEach { (color, text) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(color, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
