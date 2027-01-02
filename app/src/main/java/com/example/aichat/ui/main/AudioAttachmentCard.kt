package com.example.aichat.ui.main

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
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
import androidx.compose.runtime.LongState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.observeState
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import com.example.aichat.R
import com.example.aichat.ui.theme.AIChatTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

internal const val AudioAttachmentCardTestTag = "AudioAttachmentCard"
internal const val AudioAttachmentSliderTestTag = "AudioAttachmentSlider"

private val AudioAttachmentCardWidth = 300.dp
private const val AudioProgressTickMs = 250L

private data class PendingAudioSeek(
    val targetMs: Long,
    val startMs: Long,
)

@OptIn(UnstableApi::class)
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
    val context = LocalContext.current.applicationContext
    val player = controller.player?.takeIf { controller.activeReference == reference }
    val playPauseState = rememberPlayPauseButtonState(player)
    val failed = controller.errorReference == reference
    val isPlaying = player != null && !playPauseState.showPlay && !failed
    // val isPlaybackActive = rememberActualIsPlaying(player) && !failed
    // Interpolation is disabled: the slider uses the same coarse position as the text.
    val progressState = rememberProgressStateWithTickInterval(player, tickIntervalMs = AudioProgressTickMs)
    val positionMs = if (player != null) progressState.currentPositionMs else controller.positionFor(reference)
    // val positionRevision = rememberPositionRevision(player)
    // val interpolatedPositionMs = rememberInterpolatedAudioPosition(
    //     player,
    //     positionMs,
    //     isPlaybackActive,
    //     positionRevision,
    // )
    val loadedDuration by produceState(
        initialValue = controller.durationFor(reference),
        reference,
        uri,
        controller,
    ) {
        if (controller.durationFor(reference) == null) {
            value = readAudioDuration(context, uri)?.also { controller.cacheDuration(reference, it) }
        }
    }
    val playerDuration = progressState.durationMs.takeIf { it >= 0L && it != C.TIME_UNSET }
    val duration = playerDuration ?: controller.durationFor(reference) ?: loadedDuration
    LaunchedEffect(reference, duration, controller) {
        if (duration != null) controller.cacheDuration(reference, duration)
    }
    AudioAttachmentCardContent(
        name = name ?: stringResource(R.string.audio_file),
        isPlaying = isPlaying,
        playEnabled = player == null || playPauseState.isEnabled || failed,
        positionMs = positionMs,
        durationMs = duration,
        seekEnabled = player != null && duration != null && !failed,
        failed = failed,
        // playbackPositionMs = {
        //     if (player?.playbackState == Player.STATE_ENDED) {
        //         duration ?: interpolatedPositionMs.longValue
        //     } else {
        //         interpolatedPositionMs.longValue
        //     }
        // },
        onPlayPause = { controller.toggle(reference, uri, attachments.labelOf(reference)) },
        onSeek = { controller.seekTo(reference, it) },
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
    playbackPositionMs: (() -> Long)? = null,
    onSeek: (Long) -> Unit = {},
) {
    var seekPreviewMs by remember { mutableStateOf<Long?>(null) }
    var pendingSeek by remember { mutableStateOf<PendingAudioSeek?>(null) }
    val displayedPosition = (seekPreviewMs ?: pendingSeek?.targetMs ?: positionMs).coerceAtLeast(0L)
    val progress = if (durationMs != null && durationMs > 0L) {
        (displayedPosition.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val sliderDescription = stringResource(R.string.audio_progress, name)
    SideEffect(positionMs, pendingSeek, seekEnabled, isPlaying) {
        val seek = pendingSeek
        if (!seekEnabled) {
            seekPreviewMs = null
            pendingSeek = null
        } else if (seek != null && isPlaying && seek.isReachedBy(positionMs)) {
            pendingSeek = null
        }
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
                AudioProgressSlider(
                    progress = progress,
                    playbackPositionMs = playbackPositionMs,
                    durationMs = durationMs,
                    followPlayback = seekPreviewMs == null && pendingSeek == null,
                    enabled = seekEnabled && durationMs != null && durationMs > 0L && !failed,
                    description = sliderDescription,
                    onValueChange = { fraction ->
                        pendingSeek = null
                        if (durationMs != null && durationMs > 0L) {
                            seekPreviewMs = (fraction * durationMs.toFloat()).toLong()
                        }
                    },
                    onValueChangeFinished = {
                        val previewMs = seekPreviewMs
                        if (previewMs != null) {
                            pendingSeek = PendingAudioSeek(previewMs, positionMs)
                            seekPreviewMs = null
                            onSeek(previewMs)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Bridges Media3's coarse position updates with Compose's frame clock.
 * Normal updates keep playback monotonic; discontinuities sync immediately.
 */
private class AudioPositionInterpolator(
    initialPositionMs: Long,
    initialPositionRevision: Long,
) {
    val positionMs = mutableLongStateOf(initialPositionMs)
    private var anchorPositionMs = initialPositionMs
    private var anchorFrameTimeMs: Long? = null
    private var latestFrameTimeMs: Long? = null
    private var lastPlayerPositionMs = initialPositionMs
    private var lastPositionRevision = initialPositionRevision

    fun onPlayerPosition(
        positionMs: Long,
        positionRevision: Long,
        isPlaying: Boolean,
        forceSync: Boolean = false,
    ) {
        // Seeks must sync even while paused or buffering.
        val isDiscontinuity = forceSync || positionRevision != lastPositionRevision
        lastPositionRevision = positionRevision
        if (!isPlaying && !isDiscontinuity) return
        if (!isDiscontinuity && positionMs == lastPlayerPositionMs) return
        val isForwardMove = positionMs >= lastPlayerPositionMs
        lastPlayerPositionMs = positionMs
        val currentPositionMs = this.positionMs.longValue
        // During normal playback, never move the estimated position backward.
        anchorPositionMs = if (isDiscontinuity || !isForwardMove) {
            positionMs
        } else {
            maxOf(positionMs, currentPositionMs)
        }
        anchorFrameTimeMs = latestFrameTimeMs
        this.positionMs.longValue = anchorPositionMs
    }

    fun reanchor() {
        anchorPositionMs = positionMs.longValue
        anchorFrameTimeMs = null
        latestFrameTimeMs = null
    }

    fun onFrame(frameTimeMs: Long) {
        // Estimate the position between player updates from elapsed frame time.
        latestFrameTimeMs = frameTimeMs
        val anchorTimeMs = anchorFrameTimeMs
        if (anchorTimeMs == null) {
            anchorFrameTimeMs = frameTimeMs
            positionMs.longValue = anchorPositionMs
        } else {
            val elapsedMs = (frameTimeMs - anchorTimeMs).coerceAtLeast(0L)
            positionMs.longValue = anchorPositionMs + elapsedMs
        }
    }
}

/** Returns true only during actual playback, not merely when playWhenReady is set. */
@OptIn(UnstableApi::class)
@Composable
private fun rememberActualIsPlaying(player: Player?): Boolean {
    var isPlaying by remember(player) { mutableStateOf(player?.isPlaying == true) }
    LaunchedEffect(player) {
        val observer = player?.observeState(Player.EVENT_IS_PLAYING_CHANGED) {
            isPlaying = it.isPlaying
        }
        observer?.observe()
    }
    return isPlaying
}

/** Changes whenever Media3 reports a seek or other position discontinuity. */
@OptIn(UnstableApi::class)
@Composable
private fun rememberPositionRevision(player: Player?): Long {
    var revision by remember(player) { mutableLongStateOf(0L) }
    LaunchedEffect(player) {
        val observer = player?.observeState(Player.EVENT_POSITION_DISCONTINUITY) {
            revision++
        }
        observer?.observe()
    }
    return revision
}

/**
 * Reconciles coarse Media3 position ticks and advances the estimate on each Compose frame
 * while playback is active.
 */
@Composable
private fun rememberInterpolatedAudioPosition(
    player: Player?,
    positionMs: Long,
    isPlaying: Boolean,
    positionRevision: Long,
): LongState {
    val interpolator = remember(player) {
        AudioPositionInterpolator(positionMs, positionRevision)
    }
    LaunchedEffect(player, positionMs, positionRevision) {
        interpolator.onPlayerPosition(positionMs, positionRevision, isPlaying)
    }
    LaunchedEffect(player, isPlaying) {
        // Ended playback must land exactly on the final player position.
        if (player?.playbackState == Player.STATE_ENDED && !isPlaying) {
            interpolator.onPlayerPosition(positionMs, positionRevision, isPlaying, forceSync = true)
        }
        interpolator.reanchor()
        if (player == null || !isPlaying) return@LaunchedEffect
        // Suspend until each frame instead of busy-spinning between player updates.
        while (isActive) {
            withFrameMillis(interpolator::onFrame)
        }
    }
    return interpolator.positionMs
}

@Composable
private fun AudioProgressSlider(
    progress: Float,
    playbackPositionMs: (() -> Long)?,
    durationMs: Long?,
    followPlayback: Boolean,
    enabled: Boolean,
    description: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Read frame state here so playback updates stay scoped to the slider, not the whole card.
    val frameProgress = if (
        followPlayback && playbackPositionMs != null && durationMs != null && durationMs > 0L
    ) {
        (playbackPositionMs().toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        progress
    }
    val sliderState = rememberSliderState(value = frameProgress)
    if (followPlayback && !sliderState.isDragging) sliderState.value = frameProgress
    Slider(
        state = sliderState,
        onValueChange = { fraction ->
            sliderState.value = fraction
            onValueChange(fraction)
        },
        onValueChangeFinished = onValueChangeFinished,
        enabled = enabled,
        modifier = modifier.testTag(AudioAttachmentSliderTestTag).semantics {
            contentDescription = description
        },
    )
}

private fun PendingAudioSeek.isReachedBy(positionMs: Long): Boolean =
    if (targetMs >= startMs) {
        positionMs >= (targetMs - AudioProgressTickMs).coerceAtLeast(0L)
    } else {
        positionMs < startMs || positionMs <= targetMs || positionMs - targetMs <= AudioProgressTickMs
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

private suspend fun readAudioDuration(context: Context, uri: Uri): Long? = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
            ?.takeIf { it >= 0L }
    } catch (_: RuntimeException) {
        null
    } catch (_: IOException) {
        null
    } finally {
        try {
            retriever.release()
        } catch (_: RuntimeException) {
        }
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
