package com.example.aichat.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import java.util.Locale

internal const val AudioAttachmentCardTestTag = "AudioAttachmentCard"
internal const val AudioAttachmentSliderTestTag = "AudioAttachmentSlider"

private val AudioAttachmentCardWidth = 300.dp
private const val AlmostCompleteAudioProgress = 0.999999f

@Composable
internal fun SentAudio(
    reference: String,
    name: String?,
    controller: AudioPlaybackController,
    modifier: Modifier = Modifier,
) {
    val attachments = LocalChatAttachments.current
    val uri = attachments?.playableUri(reference)
    if (uri == null) {
        FileCard(name = name, isAudio = true, modifier = modifier)
        return
    }
    val track by remember(reference, controller) {
        controller.trackState(reference)
    }.collectAsStateWithLifecycle()
    LaunchedEffect(controller, reference, uri) {
        controller.ensureMetadataLoaded(reference, uri)
    }
    val failed = track.status == AudioStatus.ERROR
    AudioAttachmentCardContent(
        name = name ?: stringResource(R.string.audio_file),
        isPlaying = track.status == AudioStatus.PLAYING || track.status == AudioStatus.BUFFERING,
        positionMs = track.positionMs,
        sampledPositionMs = track.sampledPositionMs,
        playbackStatus = track.status,
        durationMs = track.durationMs,
        seekEnabled = track.isSeekable && track.durationMs != null && !failed,
        failed = failed,
        onPlayPause = { controller.toggle(reference, uri, attachments.labelOf(reference)) },
        onSeek = { fraction, expectedDuration ->
            controller.seekToFraction(reference, fraction, expectedDuration)
        },
        reference = reference,
        modifier = modifier,
    )
}

@Composable
internal fun AudioAttachmentCardContent(
    name: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long?,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
    playEnabled: Boolean = true,
    seekEnabled: Boolean = false,
    failed: Boolean = false,
    onSeek: (Float, Long) -> Unit = { _, _ -> },
    reference: String? = null,
    sampledPositionMs: Long = positionMs,
    playbackStatus: AudioStatus = if (isPlaying) AudioStatus.PLAYING else AudioStatus.PAUSED,
) {
    var dragState by remember(reference) { mutableStateOf<AudioDragState?>(null) }
    val validDuration = durationMs?.takeIf { it > 0L }
    LaunchedEffect(reference, seekEnabled, validDuration) {
        if (!seekEnabled || validDuration == null) dragState = null
    }
    val activeDrag = dragState?.takeIf { seekEnabled && validDuration != null }
    val validDrag = activeDrag?.takeIf { it.durationMs == validDuration }
    val draggedPosition = validDrag?.let { drag ->
        (drag.fraction.coerceIn(0f, 1f).toDouble() * drag.durationMs.toDouble())
            .toLong()
            .coerceIn(0L, drag.durationMs)
    }
    val displayedPosition = (draggedPosition ?: positionMs).coerceAtLeast(0L)
    val estimatedDurationEnd = validDuration != null && displayedPosition >= validDuration &&
        playbackStatus != AudioStatus.ENDED &&
        (playbackStatus == AudioStatus.PLAYING || playbackStatus == AudioStatus.BUFFERING ||
            displayedPosition > sampledPositionMs)
    val sliderProgress = when {
        validDrag != null -> validDrag.fraction.coerceIn(0f, 1f)
        estimatedDurationEnd -> AlmostCompleteAudioProgress
        else -> audioFraction(displayedPosition, validDuration)
    }
    val sliderDescription = stringResource(R.string.audio_progress, name)
    val sliderState = rememberSliderState(value = sliderProgress)
    SideEffect {
        if (!sliderState.isDragging) sliderState.value = sliderProgress
    }
    Surface(
        modifier = modifier.width(AudioAttachmentCardWidth).testTag(AudioAttachmentCardTestTag),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                FilledTonalIconButton(
                    onClick = onPlayPause,
                    enabled = playEnabled,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow),
                        contentDescription = stringResource(
                            if (isPlaying) R.string.pause_audio else R.string.play_audio,
                            name,
                        ),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (failed) {
                        stringResource(R.string.audio_playback_error)
                    } else if (estimatedDurationEnd) {
                        "--:--"
                    } else {
                        formatAudioRemainingTime(displayedPosition, durationMs)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(min = 52.dp, max = if (failed) 160.dp else 112.dp)
                        .padding(end = 8.dp),
                )
                Slider(
                    state = sliderState,
                    onValueChange = {
                        sliderState.value = it
                        if (seekEnabled && validDuration != null) {
                            val fraction = it.coerceIn(0f, 1f)
                            dragState = dragState?.copy(fraction = fraction)
                                ?: AudioDragState(fraction, validDuration)
                        }
                    },
                    onValueChangeFinished = {
                        val completedDrag = dragState
                        val fraction = completedDrag?.fraction
                            ?: audioFraction(displayedPosition, validDuration)
                        val expectedDuration = completedDrag?.durationMs ?: validDuration
                        dragState = null
                        if (seekEnabled && validDuration != null && expectedDuration != null) {
                            onSeek(fraction, expectedDuration)
                        }
                    },
                    enabled = seekEnabled && validDuration != null && !failed,
                    modifier = Modifier.weight(1f).testTag(AudioAttachmentSliderTestTag).semantics {
                        contentDescription = sliderDescription
                    },
                )
            }
        }
    }
}

private data class AudioDragState(
    val fraction: Float,
    val durationMs: Long,
)

private fun audioFraction(positionMs: Long, durationMs: Long?): Float {
    if (durationMs == null || durationMs <= 0L) return 0f
    val boundedPosition = positionMs.coerceIn(0L, durationMs)
    return boundedPosition.toFloat() / durationMs.toFloat()
}

internal fun formatAudioRemainingTime(positionMs: Long, durationMs: Long?): String {
    if (durationMs == null || durationMs < 0L) return "--:--"
    val remainingMs = (durationMs - positionMs.coerceIn(0L, durationMs)).coerceAtLeast(0L)
    val remainingSeconds = remainingMs / 1000L + if (remainingMs % 1000L == 0L) 0L else 1L
    if (remainingSeconds == 0L) return formatAudioDuration(0L)
    return "-${formatAudioDuration(remainingSeconds)}"
}

internal fun formatAudioDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600L
    val minutes = totalSeconds % 3600L / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
    }
}

@Preview(showBackground = true)
@Composable
private fun AudioAttachmentCardPreview() {
    AIChatTheme {
        AudioAttachmentCardContent(
            name = "interview-final.wav",
            isPlaying = false,
            positionMs = 0L,
            durationMs = 90_000L,
            onPlayPause = {},
        )
    }
}
