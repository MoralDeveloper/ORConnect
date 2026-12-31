package com.example.aichat.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlin.math.min

private val WaveformBarWidth = 3.dp
private val WaveformSamplePitch = 8.dp
private val WaveformMaxBarLength = 36.dp
private const val WaveformSilenceThreshold = 0.1f
private const val WaveformSampleIntervalMillis = 100

@Composable
internal fun Waveform(
    samples: List<Float>,
    sampleCount: Long,
    modifier: Modifier = Modifier,
) {
    val slid = remember { Animatable(sampleCount.toFloat()) }
    LaunchedEffect(sampleCount) {
        slid.animateTo(
            sampleCount.toFloat(),
            tween(WaveformSampleIntervalMillis, easing = LinearEasing),
        )
    }
    WaveformContent(
        samples = samples,
        sampleCount = sampleCount,
        slidSampleCount = slid.value,
        modifier = modifier,
    )
}

@Composable
internal fun WaveformContent(
    samples: List<Float>,
    sampleCount: Long,
    slidSampleCount: Float,
    modifier: Modifier = Modifier,
) {
    val barColor = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = modifier) {
        val barWidth = WaveformBarWidth.toPx()
        val pitch = WaveformSamplePitch.toPx()
        val halfMaxLength = min(WaveformMaxBarLength.toPx() / 2f, size.height / 2f)
        val centerY = size.height / 2f
        val pending = sampleCount.toFloat() - slidSampleCount
        val newestX = size.width - barWidth / 2f + pending * pitch

        for (age in samples.indices) {
            val x = newestX - age * pitch
            if (x < -barWidth) break
            val level = samples[samples.lastIndex - age].coerceIn(0f, 1f)
            val halfLength = if (level < WaveformSilenceThreshold) 0f else level * halfMaxLength
            drawLine(
                color = barColor,
                start = Offset(x, centerY - halfLength),
                end = Offset(x, centerY + halfLength),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}
