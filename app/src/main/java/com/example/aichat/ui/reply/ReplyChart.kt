package com.example.aichat.ui.reply

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnModel
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme

/**
 * Draws a `chart` block of a reply. The colors come from the Material 3 theme, through Vico's M3 theme. The x-axis
 * shows [ChartSpec.labels], and each value is one column or one point of the line.
 */
@Composable
internal fun ReplyChart(spec: ChartSpec, modifier: Modifier = Modifier) {
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(spec) { modelProducer.setChart(spec) }
    DrawChart(spec, modelProducer, modifier)
}

/**
 * Puts the values of [spec] into the model. Vico applies a transaction asynchronously, so the chart is drawn only
 * after this call completes.
 */
internal suspend fun CartesianChartModelProducer.setChart(spec: ChartSpec) {
    runTransaction {
        when (spec.type) {
            ChartType.COLUMN -> columnModel { series(spec.values) }
            ChartType.LINE -> lineModel { series(spec.values) }
        }
    }
}

/** Draws [spec] from a [modelProducer] that already holds its values, as filled by [setChart]. */
@Composable
internal fun DrawChart(spec: ChartSpec, modelProducer: CartesianChartModelProducer, modifier: Modifier = Modifier) {
    val labelFormatter = remember(spec.labels) {
        CartesianValueFormatter { _, x, _ -> spec.labels.getOrElse(x.toInt()) { "" } }
    }
    ProvideVicoTheme(theme = rememberM3VicoTheme()) {
        val layer = when (spec.type) {
            ChartType.COLUMN -> rememberColumnCartesianLayer()
            ChartType.LINE -> rememberLineCartesianLayer(
                lineProvider = LineCartesianLayer.LineProvider.series(
                    LineCartesianLayer.rememberLine(interpolator = LineCartesianLayer.Interpolator.catmullRom()),
                ),
            )
        }
        val chart = rememberCartesianChart(
            layer,
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = labelFormatter),
        )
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
            )
        }
    }
}
