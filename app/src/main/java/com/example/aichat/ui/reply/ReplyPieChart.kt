package com.example.aichat.ui.reply

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.aichat.R
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import com.patrykandpatrick.vico.compose.pie.PieChart
import com.patrykandpatrick.vico.compose.pie.PieChartHost
import com.patrykandpatrick.vico.compose.pie.data.PieChartModelProducer
import com.patrykandpatrick.vico.compose.pie.data.pieModel
import com.patrykandpatrick.vico.compose.pie.rememberPieChart
import kotlin.math.roundToInt

/**
 * Draws a pie `chart` block of a reply. Each label of [ChartSpec.labels] names a slice, and the legend gives the share
 * of the whole that each slice takes.
 */
@Composable
internal fun ReplyPieChart(spec: ChartSpec, modifier: Modifier = Modifier) {
    val modelProducer = remember { PieChartModelProducer() }
    LaunchedEffect(spec) { modelProducer.setPie(spec) }
    DrawPieChart(spec, modelProducer, modifier)
}

/**
 * Puts the parts of the pie [spec] into the model, one slice per value. Vico applies a transaction asynchronously, so
 * the chart is drawn only after this call completes.
 */
internal suspend fun PieChartModelProducer.setPie(spec: ChartSpec) {
    runTransaction {
        pieModel { series(spec.series.single().values) }
    }
}

/** Draws [spec] from a [modelProducer] that already holds its parts, as filled by [setPie]. */
@Composable
internal fun DrawPieChart(spec: ChartSpec, modelProducer: PieChartModelProducer, modifier: Modifier = Modifier) {
    val colors = pieSliceColors()
    ProvideVicoTheme(theme = rememberM3VicoTheme(pieChartColors = colors)) {
        // Each slice is outlined in its own color, which covers the anti-aliased seam where two slices meet.
        val chart = rememberPieChart(
            sliceProvider = PieChart.SliceProvider.series(
                colors.map { color ->
                    PieChart.Slice(fill = Fill(color), strokeFill = Fill(color), strokeThickness = 1.dp)
                },
            ),
        )
        val description = stringResource(R.string.chart_description)
        val values = spec.series.single().values
        val total = values.sum()
        val screenWidth = LocalConfiguration.current.screenWidthDp.dp
        val screenHeight = LocalConfiguration.current.screenHeightDp.dp
        Column(modifier = modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            spec.title?.let {
                Text(text = it, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(16.dp))
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                PieChartHost(
                    chart = chart,
                    modelProducer = modelProducer,
                    modifier = Modifier
                        .width(spec.widthWithin(maxWidth, screenWidth))
                        .height(spec.heightWithin(screenHeight, default = DefaultChartHeight))
                        .semantics { contentDescription = description },
                )
            }
            Spacer(Modifier.height(16.dp))
            ChartLegend(
                spec.labels.mapIndexed { index, label ->
                    val share = (values[index] * 100f / total).roundToInt()
                    colors[index] to stringResource(R.string.pie_slice_share, label, share)
                },
            )
        }
    }
}

/**
 * One color per slice, in the order of the labels. The first four are the accent colors of the theme; the last two are
 * blends of them, so the palette has exactly [MaxPieSlices] colors and no slice repeats a color.
 */
@Composable
private fun pieSliceColors(): List<Color> = MaterialTheme.colorScheme.run {
    listOf(
        primary,
        secondary,
        tertiary,
        error,
        lerp(primary, tertiary, 0.5f),
        lerp(secondary, error, 0.5f),
    )
}
