package com.example.aichat.ui.main

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import com.example.aichat.data.chat.ChatMessage

@OptIn(UnstableApi::class)
internal fun audioExtractorsFactory(): DefaultExtractorsFactory =
    DefaultExtractorsFactory().setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)

@OptIn(UnstableApi::class)
internal fun createAudioPlayer(context: Context): Player =
    ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context, audioExtractorsFactory()))
        .build()

internal fun correctedAudioDuration(vararg durations: Long?): Long? =
    durations.filterNotNull().filter { it > 0L }.maxOrNull()

@OptIn(UnstableApi::class)
internal fun Player.withCorrectedDuration(durationMs: Long?): Player {
    if (durationMs == null || durationMs <= 0L) return this
    val correctedDurationMs = durationMs
    val currentDurationMs = duration
    if (currentDurationMs != C.TIME_UNSET && currentDurationMs >= correctedDurationMs) return this
    return object : ForwardingPlayer(this) {
        override fun getDuration(): Long = correctedDurationMs

        override fun getContentDuration(): Long = correctedDurationMs
    }
}

internal data class AudioPlaybackSnapshot(
    val reference: String,
    val positionMs: Long,
    val playWhenReady: Boolean,
)

@OptIn(UnstableApi::class)
internal class AudioPlaybackController(
    context: Context,
    private val playerFactory: (Context) -> Player = ::createAudioPlayer,
) {
    private val context = context.applicationContext
    var player: Player? by mutableStateOf(null)
        private set
    private val positions = mutableMapOf<String, Long>()
    private val durations = mutableMapOf<String, Long>()
    private val metadataDurations = mutableMapOf<String, Long>()

    var activeReference: String? by mutableStateOf(null)
        private set

    var errorReference: String? by mutableStateOf(null)
        private set

    fun playerFor(reference: String): Player? = player?.takeIf { activeReference == reference }

    fun positionFor(reference: String): Long = positions[reference] ?: 0L

    fun durationFor(reference: String): Long? = durations[reference]

    fun metadataDurationFor(reference: String): Long? = metadataDurations[reference]

    fun hasError(reference: String): Boolean = errorReference == reference

    fun snapshot(): AudioPlaybackSnapshot? {
        val reference = activeReference ?: return null
        val current = player ?: return null
        savePosition(reference, current)
        return AudioPlaybackSnapshot(reference, positions[reference] ?: 0L, current.playWhenReady)
    }

    fun restore(snapshot: AudioPlaybackSnapshot, uri: Uri, mimeType: String?) {
        if (activeReference != null) return
        positions[snapshot.reference] = snapshot.positionMs.coerceAtLeast(0L)
        select(
            reference = snapshot.reference,
            uri = uri,
            mimeType = mimeType,
            startPositionMs = snapshot.positionMs,
            playWhenReady = snapshot.playWhenReady,
        )
    }

    fun cacheDuration(reference: String, durationMs: Long) {
        if (durationMs >= 0L && durationMs != C.TIME_UNSET) durations[reference] = durationMs
    }

    fun cacheMetadataDuration(reference: String, durationMs: Long) {
        if (durationMs > 0L) metadataDurations[reference] = durationMs
    }

    fun toggle(reference: String, uri: Uri, mimeType: String?) {
        val current = playerFor(reference)
        if (current != null && !hasError(reference)) {
            if (current.playbackState == Player.STATE_ENDED) {
                current.seekTo(0L)
                current.play()
            } else if (current.playWhenReady) {
                current.pause()
            } else {
                current.play()
            }
            savePosition(reference, current)
            return
        }
        select(reference, uri, mimeType)
    }

    fun pause() {
        val current = player ?: return
        activeReference?.let { savePosition(it, current) }
        current.pause()
    }

    fun seekTo(reference: String, positionMs: Long) {
        val current = playerFor(reference) ?: return
        val duration = current.duration.takeIf { it >= 0L && it != C.TIME_UNSET }
            ?: durations[reference]
            ?: return
        val position = positionMs.coerceIn(0L, duration)
        current.seekTo(position)
        positions[reference] = position
    }

    fun retain(references: Set<String>) {
        if (activeReference?.let { it !in references } == true) stop()
    }

    fun release() {
        stop()
        positions.clear()
        durations.clear()
        metadataDurations.clear()
    }

    private fun select(
        reference: String,
        uri: Uri,
        mimeType: String?,
        startPositionMs: Long? = null,
        playWhenReady: Boolean = true,
    ) {
        releaseCurrent()
        activeReference = reference
        errorReference = null
        try {
            val newPlayer = playerFactory(context)
            player = newPlayer
            newPlayer.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    savePosition(reference, newPlayer)
                }

                override fun onPlayerError(error: PlaybackException) {
                    savePosition(reference, newPlayer)
                    errorReference = reference
                }
            })
            val item = MediaItem.Builder().setUri(uri).apply {
                mimeType?.let(::setMimeType)
            }.build()
            newPlayer.setMediaItem(item)
            newPlayer.seekTo(startPositionMs ?: positionFor(reference))
            newPlayer.prepare()
            if (playWhenReady) newPlayer.play() else newPlayer.pause()
        } catch (_: RuntimeException) {
            player?.let { current ->
                try {
                    current.release()
                } catch (_: RuntimeException) {
                }
            }
            player = null
            errorReference = reference
        }
    }

    private fun stop() {
        releaseCurrent()
        activeReference = null
        errorReference = null
    }

    private fun releaseCurrent() {
        val current = player ?: return
        activeReference?.let { savePosition(it, current) }
        player = null
        current.release()
    }

    private fun savePosition(reference: String, current: Player) {
        positions[reference] = current.currentPosition.coerceAtLeast(0L)
        cacheDuration(reference, current.duration)
    }
}

@Composable
internal fun rememberAudioPlaybackController(
    messages: List<ChatMessage>,
    playerFactory: (Context) -> Player = ::createAudioPlayer,
): AudioPlaybackController {
    val localContext = LocalContext.current
    val activity = localContext as? Activity
    val context = localContext.applicationContext
    val attachments = LocalChatAttachments.current
    val audioPlayback = remember(context) { AudioPlaybackController(context, playerFactory) }
    var restoredAudioReference by rememberSaveable { mutableStateOf<String?>(null) }
    var restoredAudioPosition by rememberSaveable { mutableLongStateOf(0L) }
    var restoredAudioPlayWhenReady by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        val snapshot = audioPlayback.snapshot()
        restoredAudioReference = snapshot?.reference
        restoredAudioPosition = snapshot?.positionMs ?: 0L
        restoredAudioPlayWhenReady = snapshot?.playWhenReady == true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity == null || !activity.isChangingConfigurations) audioPlayback.pause()
    }
    DisposableEffect(audioPlayback) {
        onDispose {
            val snapshot = audioPlayback.snapshot()
            restoredAudioReference = snapshot?.reference
            restoredAudioPosition = snapshot?.positionMs ?: 0L
            restoredAudioPlayWhenReady = snapshot?.playWhenReady == true
            audioPlayback.release()
        }
    }
    LaunchedEffect(messages, audioPlayback, attachments) {
        val reference = restoredAudioReference
        val message = messages.firstOrNull {
            reference != null && reference in (it.audios + it.generatedAudios)
        }
        val uri = reference?.let { attachments?.playableUri(it) }
        if (reference != null && message != null && uri != null && audioPlayback.activeReference == null) {
            audioPlayback.restore(
                AudioPlaybackSnapshot(reference, restoredAudioPosition, restoredAudioPlayWhenReady),
                uri,
                attachments?.labelOf(reference),
            )
            restoredAudioReference = null
        }
        audioPlayback.retain(messages.flatMap { it.audios + it.generatedAudios }.toSet())
    }
    return audioPlayback
}
