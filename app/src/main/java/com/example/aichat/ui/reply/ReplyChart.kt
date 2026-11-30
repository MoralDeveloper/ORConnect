package com.example.aichat.ui.reply

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
            CartesianChartHost(
                chart = chart,
                modelProducer = modelProducer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .semantics { contentDescription = description },
                zoomState = zoomState,
            )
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

/** The label of the x-axis at [x]: the label of that position, or the number itself on a numeric x-axis. */
private fun ChartSpec.xLabel(x: Double): String =
    if (usesNumericX()) formatAxisNumber(x) else labels.getOrElse(x.toInt()) { "" }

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
