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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
private const val AudioTextTickMs = 250L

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
    val progressState = rememberProgressStateWithTickInterval(player, tickIntervalMs = AudioTextTickMs)
    val positionMs = if (player != null) progressState.currentPositionMs else controller.positionFor(reference)
    val isPlaybackActive = rememberActualIsPlaying(player) && !failed
    val positionRevision = rememberPositionRevision(player)
    val interpolatedPositionMs = rememberInterpolatedAudioPosition(
        player,
        positionMs,
        isPlaybackActive,
        positionRevision,
    )
    val metadataDuration by produceState(
        initialValue = controller.metadataDurationFor(reference),
        reference,
        uri,
        controller,
    ) {
        value = controller.metadataDurationFor(reference)
        if (value == null) {
            value = readAudioDuration(context, uri)?.also {
                controller.cacheMetadataDuration(reference, it)
            }
        }
    }
    val duration = correctedAudioDuration(
        progressState.durationMs,
        controller.durationFor(reference),
        metadataDuration,
    )
    AudioAttachmentCardContent(
        name = name ?: stringResource(R.string.audio_file),
        isPlaying = isPlaying,
        playEnabled = player == null || playPauseState.isEnabled || failed,
        positionMs = positionMs,
        durationMs = duration,
        player = player,
        playbackPositionMs = { interpolatedPositionMs.longValue },
        seekEnabled = player != null && duration != null && !failed,
        failed = failed,
        onPlayPause = { controller.toggle(reference, uri, attachments.labelOf(reference)) },
        modifier = modifier,
    )
}

internal class AudioPositionInterpolator(
    initialPositionMs: Long,
    initialPositionRevision: Long,
) {
    val positionMs = mutableLongStateOf(initialPositionMs)
    private var anchorPositionMs = initialPositionMs
    private var anchorFrameTimeMs: Long? = null
    private var latestFrameTimeMs: Long? = null
    private var lastPlayerPositionMs = initialPositionMs
    private var lastPositionRevision = initialPositionRevision
    private var playbackRate = 1f

    fun onPlayerPosition(
        positionMs: Long,
        positionRevision: Long,
        isPlaying: Boolean,
        forceSync: Boolean = false,
    ) {
        val isDiscontinuity = forceSync || positionRevision != lastPositionRevision
        lastPositionRevision = positionRevision
        if (!isPlaying && !isDiscontinuity) return
        if (!isDiscontinuity && positionMs == lastPlayerPositionMs) return
        val isForwardMove = positionMs >= lastPlayerPositionMs
        lastPlayerPositionMs = positionMs
        val currentPositionMs = this.positionMs.longValue
        if (isDiscontinuity || !isForwardMove) {
            anchorPositionMs = positionMs
            playbackRate = 1f
            this.positionMs.longValue = positionMs
        } else {
            anchorPositionMs = currentPositionMs
            val correction = (positionMs - currentPositionMs).toFloat() / CORRECTION_WINDOW_MS
            playbackRate = (1f + correction).coerceIn(MIN_CORRECTION_RATE, MAX_CORRECTION_RATE)
        }
        anchorFrameTimeMs = if (isDiscontinuity || !isForwardMove) null else latestFrameTimeMs
    }

    fun reanchor() {
        anchorPositionMs = positionMs.longValue
        anchorFrameTimeMs = null
        latestFrameTimeMs = null
        playbackRate = 1f
    }

    fun onFrame(frameTimeMs: Long) {
        latestFrameTimeMs = frameTimeMs
        val anchorTimeMs = anchorFrameTimeMs
        if (anchorTimeMs == null) {
            anchorFrameTimeMs = frameTimeMs
            positionMs.longValue = anchorPositionMs
        } else {
            val elapsedMs = (frameTimeMs - anchorTimeMs).coerceAtLeast(0L)
            positionMs.longValue = anchorPositionMs + (elapsedMs * playbackRate).toLong()
        }
    }

    private companion object {
        const val CORRECTION_WINDOW_MS = 1_000f
        const val MIN_CORRECTION_RATE = 0.75f
        const val MAX_CORRECTION_RATE = 1.25f
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun rememberActualIsPlaying(player: Player?): Boolean {
    var isPlaying by remember(player) { mutableStateOf(player?.isPlaying == true) }
    LaunchedEffect(player) {
        if (player == null) return@LaunchedEffect
        player.observeState(Player.EVENT_IS_PLAYING_CHANGED) {
            isPlaying = it.isPlaying
        }.observe()
    }
    return isPlaying
}

@OptIn(UnstableApi::class)
@Composable
private fun rememberPositionRevision(player: Player?): Long {
    var revision by remember(player) { mutableLongStateOf(0L) }
    LaunchedEffect(player) {
        if (player == null) return@LaunchedEffect
        player.observeState(Player.EVENT_POSITION_DISCONTINUITY) {
            revision++
        }.observe()
    }
    return revision
}

@OptIn(UnstableApi::class)
@Composable
private fun rememberSeekCommandAvailable(player: Player): Boolean {
    var available by remember(player) {
        mutableStateOf(player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
    }
    LaunchedEffect(player) {
        player.observeState(Player.EVENT_AVAILABLE_COMMANDS_CHANGED) {
            available = it.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
        }.observe()
    }
    return available
}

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
        if (player == null) return@LaunchedEffect
        interpolator.onPlayerPosition(player.currentPosition, positionRevision, isPlaying)
    }
    LaunchedEffect(player, isPlaying) {
        if (player != null && player.playbackState == Player.STATE_ENDED && !isPlaying) {
            interpolator.onPlayerPosition(
                player.currentPosition,
                positionRevision,
                isPlaying,
                forceSync = true,
            )
        }
        interpolator.reanchor()
        if (player == null || !isPlaying) return@LaunchedEffect
        while (isActive) {
            withFrameMillis(interpolator::onFrame)
        }
    }
    return interpolator.positionMs
}

@OptIn(UnstableApi::class)
@Composable
private fun AudioProgressSlider(
    player: Player,
    progress: Float,
    playbackPositionMs: (() -> Long)?,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val frameProgress = if (playbackPositionMs != null && durationMs > 0L) {
        (playbackPositionMs().toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        progress
    }
    val seekCommandAvailable = rememberSeekCommandAvailable(player)
    val sliderState = rememberSliderState(value = frameProgress)
    if (!sliderState.isDragging) sliderState.value = frameProgress
    Slider(
        state = sliderState,
        onValueChange = { sliderState.value = it },
        onValueChangeFinished = {
            if (durationMs > 0L && seekCommandAvailable) {
                player.seekTo((sliderState.value * durationMs).toLong())
            }
        },
        enabled = durationMs > 0L && seekCommandAvailable,
        modifier = modifier,
    )
}

@OptIn(UnstableApi::class)
@Composable
internal fun AudioAttachmentCardContent(
    name: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long?,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
    player: Player? = null,
    playbackPositionMs: (() -> Long)? = null,
    playEnabled: Boolean = true,
    seekEnabled: Boolean = false,
    failed: Boolean = false,
) {
    val displayedPosition = positionMs.coerceAtLeast(0L)
    val progress = if (durationMs != null && durationMs > 0L) {
        (displayedPosition.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val sliderDescription = stringResource(R.string.audio_progress, name)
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
                if (player != null && seekEnabled && durationMs != null && !failed) {
                    AudioProgressSlider(
                        player = player,
                        progress = progress,
                        playbackPositionMs = playbackPositionMs,
                        durationMs = durationMs,
                        modifier = Modifier.weight(1f).testTag(AudioAttachmentSliderTestTag).semantics {
                            contentDescription = sliderDescription
                        },
                    )
                } else {
                    key(progress) {
                        Slider(
                            state = rememberSliderState(value = progress),
                            onValueChange = {},
                            enabled = seekEnabled && durationMs != null && durationMs > 0L && !failed,
                            modifier = Modifier.weight(1f).testTag(AudioAttachmentSliderTestTag).semantics {
                                contentDescription = sliderDescription
                            },
                        )
                    }
                }
            }
        }
    }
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
