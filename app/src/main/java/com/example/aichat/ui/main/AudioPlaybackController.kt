package com.example.aichat.ui.main

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import java.io.IOException
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@OptIn(UnstableApi::class)
internal fun audioExtractorsFactory(): DefaultExtractorsFactory =
    DefaultExtractorsFactory().setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)

@OptIn(UnstableApi::class)
internal fun createAudioPlayer(context: Context): Player =
    ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context, audioExtractorsFactory()))
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

internal fun correctedAudioDuration(vararg durations: Long?): Long? =
    durations.filterNotNull().filter { it > 0L }.maxOrNull()

internal enum class AudioStatus {
    IDLE,
    BUFFERING,
    PLAYING,
    PAUSED,
    ENDED,
    ERROR,
}

internal data class AudioTrackState(
    val positionMs: Long = 0L,
    val durationMs: Long? = null,
    val isSeekable: Boolean = false,
    val status: AudioStatus = AudioStatus.IDLE,
    val sampledPositionMs: Long = positionMs,
    val playbackSpeed: Float = 1f,
    val isSeekPending: Boolean = false,
)

internal data class AudioPlaybackUiState(
    val activeReference: String? = null,
    val tracks: Map<String, AudioTrackState> = emptyMap(),
)

internal data class AudioPlaybackSnapshot(
    val reference: String,
    val positionMs: Long,
    val playWhenReady: Boolean,
)

private data class PendingSeek(
    val reference: String,
    val positionMs: Long,
    val previousPositionMs: Long,
    val generation: Long,
    val preserveAnchor: Boolean = false,
) {
    fun isAcknowledged(actualPositionMs: Long): Boolean =
        positionMs == previousPositionMs ||
            abs(actualPositionMs - positionMs) < abs(actualPositionMs - previousPositionMs)
}

private data class MaskedSeek(
    val reference: String,
    val targetPositionMs: Long,
    val previousPositionMs: Long,
    val generation: Long,
    val preserveAnchor: Boolean = false,
)

@OptIn(UnstableApi::class)
internal class AudioPlaybackController(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val metadataDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    private val metadataReader: (Context, Uri) -> Long? = ::readAudioDuration,
    private val delay: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    private val progressIntervalMs: Long = 50L,
    private val frameIntervalMs: Long = 16L,
    private val seekTimeoutMs: Long = 1_500L,
    private val playerFactory: (Context) -> Player = ::createAudioPlayer,
) {
    private val context = context.applicationContext
    private val positions = mutableMapOf<String, Long>()
    private val sampledPositions = mutableMapOf<String, Long>()
    private val durations = mutableMapOf<String, Long>()
    private val metadataDurations = mutableMapOf<String, Long>()
    private val completed = mutableSetOf<String>()
    private val trackStates = mutableMapOf<String, AudioTrackState>()
    private val trackFlows = mutableMapOf<String, MutableStateFlow<AudioTrackState>>()
    private val metadataLoaded = mutableSetOf<String>()
    private val metadataInFlight = mutableSetOf<String>()
    private val mutableUiState = MutableStateFlow(AudioPlaybackUiState())
    private var pendingSeek: PendingSeek? = null
    private var maskedSeek: MaskedSeek? = null
    private var pendingSeekJob: Job? = null
    private var tickerJob: Job? = null
    private var frameTickerJob: Job? = null
    private var positionClock = AudioPositionClock(nowMs = clock)
    private var seekGeneration = 0L
    private var retainedReferences: Set<String>? = null
    private var changingMediaItem = false
    private var seekCallInProgress = false
    private var discontinuityHandled = false

    internal var player: Player? = null
        private set

    val uiState: StateFlow<AudioPlaybackUiState> = mutableUiState.asStateFlow()

    val activeReference: String?
        get() = mutableUiState.value.activeReference

    var errorReference: String? = null
        private set

    private val playerListener = object : Player.Listener {
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (changingMediaItem) return
            val reference = activeReference ?: return
            val current = this@AudioPlaybackController.player ?: return
            discontinuityHandled = true
            handlePositionDiscontinuity(reference, current, oldPosition, newPosition, reason)
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (changingMediaItem || player !== this@AudioPlaybackController.player) return
            val reference = activeReference ?: return
            val hasDiscontinuity = events.contains(Player.EVENT_POSITION_DISCONTINUITY)
            if (hasDiscontinuity && !discontinuityHandled) {
                handlePositionDiscontinuity(
                    reference,
                    player,
                    null,
                    null,
                    Player.DISCONTINUITY_REASON_INTERNAL,
                )
            }
            discontinuityHandled = false
            val ended = events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) &&
                player.playbackState == Player.STATE_ENDED
            val seekUnavailable = events.contains(Player.EVENT_AVAILABLE_COMMANDS_CHANGED) &&
                !player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            val pending = pendingSeek?.takeIf { it.reference == reference }
            val masked = maskedSeek?.takeIf { it.reference == reference }
            val reportedPosition = player.currentPosition.coerceAtLeast(0L)
            val readyAcknowledgement = pending != null && masked?.generation == pending.generation &&
                events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) &&
                player.playbackState == Player.STATE_READY && !hasDiscontinuity &&
                pending.isAcknowledged(reportedPosition)
            val maskedCompletion = pending == null && masked != null &&
                events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) &&
                player.playbackState == Player.STATE_READY && !hasDiscontinuity
            when {
                ended -> {
                    saveActualPosition(reference, player, reportedPosition, forceSync = true)
                    clearPendingSeek(reference)
                    maskedSeek = null
                    completed.add(reference)
                }
                seekUnavailable -> {
                    retainMaskedSeek(pending, player)
                    saveActualPosition(reference, player, forceSync = true)
                    clearPendingSeek(reference)
                }
                readyAcknowledgement -> {
                    val seek = checkNotNull(pending)
                    clearPendingSeek(reference)
                    maskedSeek = null
                    saveActualPosition(
                        reference,
                        player,
                        reportedPosition,
                        forceSync = true,
                        anchorFloorMs = if (seek.preserveAnchor) seek.positionMs else null,
                    )
                }
                maskedCompletion -> {
                    val seek = checkNotNull(masked)
                    maskedSeek = null
                    saveActualPosition(
                        reference,
                        player,
                        reportedPosition,
                        forceSync = true,
                        anchorFloorMs = if (seek.preserveAnchor) seek.targetPositionMs else null,
                    )
                }
                pendingSeek == null && events.containsAny(
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_AVAILABLE_COMMANDS_CHANGED,
                    Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                ) -> saveActualPosition(reference, player)
            }
            publishTrack(reference, player)
            updateTicker()
        }

        override fun onPlayerError(error: PlaybackException) {
            val reference = activeReference ?: return
            val current = player ?: return
            val pending = pendingSeek?.takeIf { it.reference == reference }
            saveActualPosition(reference, current)
            retainMaskedSeek(pending, current)
            clearPendingSeek(reference)
            errorReference = reference
            publishTrack(reference, current)
            updateTicker()
        }
    }

    fun trackState(reference: String): StateFlow<AudioTrackState> =
        trackFlows.getOrPut(reference) {
            MutableStateFlow(trackStates[reference] ?: AudioTrackState())
        }

    fun playerFor(reference: String): Player? = player?.takeIf { activeReference == reference }

    fun positionFor(reference: String): Long =
        trackStates[reference]?.positionMs ?: positions[reference] ?: 0L

    fun durationFor(reference: String): Long? = durations[reference]

    fun metadataDurationFor(reference: String): Long? = metadataDurations[reference]

    fun hasError(reference: String): Boolean = errorReference == reference

    fun snapshot(): AudioPlaybackSnapshot? {
        val reference = activeReference ?: return null
        val current = player ?: return null
        saveActualPosition(reference, current)
        publishTrack(reference, current)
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
        if (durationMs > 0L && durationMs != C.TIME_UNSET) {
            durations[reference] = durationMs
            publishTrack(reference)
        }
    }

    fun cacheMetadataDuration(reference: String, durationMs: Long) {
        if (durationMs > 0L) {
            metadataDurations[reference] = durationMs
            metadataLoaded.add(reference)
            publishTrack(reference)
        }
    }

    fun ensureMetadataLoaded(reference: String, uri: Uri) {
        if (reference in metadataLoaded || reference in metadataInFlight) return
        if (retainedReferences?.contains(reference) == false) return
        metadataInFlight.add(reference)
        scope.launch {
            val duration = withContext(metadataDispatcher) {
                metadataReader(context, uri)
            }
            metadataInFlight.remove(reference)
            if (retainedReferences?.contains(reference) == false) return@launch
            metadataLoaded.add(reference)
            if (duration != null && duration > 0L) {
                metadataDurations[reference] = duration
                publishTrack(reference)
            }
        }
    }

    fun toggle(reference: String, uri: Uri, mimeType: String?) {
        val current = playerFor(reference)
        if (current != null && !hasError(reference)) {
            if (current.playbackState == Player.STATE_ENDED) {
                requestSeek(reference, current, 0L)
                current.play()
                saveActualPosition(reference, current)
            } else if (current.playWhenReady) {
                pause()
                return
            } else {
                saveActualPosition(reference, current)
                val resumePosition = positions[reference] ?: readActualPosition(reference, current)
                if (resumePosition != readActualPosition(reference, current)) {
                    requestSeek(reference, current, resumePosition, preserveAnchor = true)
                }
                current.play()
                saveActualPosition(reference, current)
            }
            publishTrack(reference, current)
            updateTicker()
            return
        }
        select(reference, uri, mimeType)
    }

    fun pause() {
        val current = player ?: return
        val reference = activeReference ?: return
        saveActualPosition(reference, current)
        current.pause()
        saveActualPosition(reference, current)
        publishTrack(reference, current)
        updateTicker()
    }

    fun seekTo(reference: String, positionMs: Long) {
        val current = playerFor(reference) ?: return
        if (!current.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
            clearPendingSeek(reference)
            publishTrack(reference, current)
            return
        }
        val duration = resolveDuration(reference, current) ?: return
        val position = positionMs.coerceIn(0L, duration)
        requestSeek(reference, current, position)
    }

    fun seekToFraction(reference: String, fraction: Float, expectedDurationMs: Long): Boolean {
        val current = playerFor(reference) ?: return false
        if (!fraction.isFinite() || expectedDurationMs <= 0L) return false
        if (!current.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
            clearPendingSeek(reference)
            publishTrack(reference, current)
            return false
        }
        val duration = resolveDuration(reference, current) ?: return false
        if (duration != expectedDurationMs) return false
        val position = (fraction.coerceIn(0f, 1f).toDouble() * duration.toDouble())
            .roundToLong()
            .coerceIn(0L, duration)
        requestSeek(reference, current, position)
        return true
    }

    fun retain(references: Set<String>) {
        retainedReferences = references
        if (activeReference?.let { it !in references } == true) stop()
        val knownReferences = buildSet {
            addAll(positions.keys)
            addAll(sampledPositions.keys)
            addAll(durations.keys)
            addAll(metadataDurations.keys)
            addAll(trackStates.keys)
            addAll(completed)
            addAll(metadataLoaded)
        }
        knownReferences.filterNot(references::contains).forEach { reference ->
            positions.remove(reference)
            sampledPositions.remove(reference)
            durations.remove(reference)
            metadataDurations.remove(reference)
            trackStates.remove(reference)
            completed.remove(reference)
            metadataLoaded.remove(reference)
            trackFlows[reference]?.value = AudioTrackState()
        }
        mutableUiState.value = mutableUiState.value.copy(
            tracks = mutableUiState.value.tracks.filterKeys(references::contains),
        )
    }

    fun release() {
        stop()
        player?.release()
        player = null
        scope.cancel()
        positions.clear()
        sampledPositions.clear()
        durations.clear()
        metadataDurations.clear()
        completed.clear()
        trackStates.clear()
        metadataLoaded.clear()
        metadataInFlight.clear()
        trackFlows.clear()
        mutableUiState.value = AudioPlaybackUiState()
    }

    private fun select(
        reference: String,
        uri: Uri,
        mimeType: String?,
        startPositionMs: Long? = null,
        playWhenReady: Boolean = true,
    ) {
        val previousReference = activeReference
        val previousPlayer = player
        if (previousReference != null && previousPlayer != null) {
            saveActualPosition(previousReference, previousPlayer)
        }
        val requestedPosition = (startPositionMs
            ?: if (reference in completed) 0L else positions[reference] ?: 0L)
            .coerceAtLeast(0L)
        clearPendingSeek()
        maskedSeek = null
        cancelTicker()
        positions[reference] = requestedPosition
        positionClock = AudioPositionClock(requestedPosition, nowMs = clock)
        errorReference = null
        mutableUiState.value = mutableUiState.value.copy(activeReference = reference)
        if (previousReference != null && previousReference != reference) {
            publishTrack(previousReference)
        }
        try {
            val current = ensurePlayer()
            val item = MediaItem.Builder().setUri(uri).apply {
                mimeType?.let(::setMimeType)
            }.build()
            changingMediaItem = true
            try {
                current.setMediaItem(item)
            } finally {
                changingMediaItem = false
            }
            sampledPositions[reference] = current.currentPosition.coerceAtLeast(0L)
            requestSeek(reference, current, requestedPosition, preserveAnchor = true)
            current.prepare()
            if (playWhenReady) current.play() else current.pause()
            publishTrack(reference, current)
            updateTicker()
        } catch (_: RuntimeException) {
            clearPendingSeek()
            maskedSeek = null
            errorReference = reference
            publishTrack(reference)
            updateTicker()
        }
    }

    private fun ensurePlayer(): Player {
        player?.let { return it }
        val created = playerFactory(context)
        created.addListener(playerListener)
        player = created
        return created
    }

    private fun stop() {
        val reference = activeReference
        val current = player
        if (reference != null && current != null) saveActualPosition(reference, current)
        clearPendingSeek()
        maskedSeek = null
        cancelTicker()
        current?.pause()
        if (reference != null && current != null) saveActualPosition(reference, current)
        errorReference = null
        mutableUiState.value = mutableUiState.value.copy(activeReference = null)
        if (reference != null) publishTrack(reference)
    }

    private fun requestSeek(
        reference: String,
        current: Player,
        position: Long,
        preserveAnchor: Boolean = false,
    ) {
        val previousPositionMs = readActualPosition(reference, current)
        if (preserveAnchor) {
            clearPendingSeek()
            positions[reference] = position.coerceAtLeast(0L)
            sampledPositions[reference] = previousPositionMs
        } else {
            saveActualPosition(reference, current)
            clearPendingSeek()
        }
        maskedSeek = null
        completed.remove(reference)
        val generation = ++seekGeneration
        pendingSeek = PendingSeek(reference, position, previousPositionMs, generation, preserveAnchor)
        positionClock.reset(
            positionMs = positions[reference] ?: previousPositionMs,
            playbackSpeed = current.playbackParameters.speed,
            isRendering = false,
        )
        publishTrack(reference, current)
        pendingSeekJob = scope.launch {
            delay(seekTimeoutMs)
            val pending = pendingSeek
            if (pending?.generation == generation && pending.reference == reference &&
                activeReference == reference && player === current
            ) {
                retainMaskedSeek(pending, current)
                saveActualPosition(reference, current)
                clearPendingSeek(reference)
                publishTrack(reference, current)
            }
        }
        seekCallInProgress = true
        try {
            current.seekTo(position)
        } catch (_: RuntimeException) {
            if (pendingSeek?.generation == generation) {
                retainMaskedSeek(pendingSeek, current)
                saveActualPosition(reference, current)
                clearPendingSeek()
                errorReference = reference
                publishTrack(reference, current)
                updateTicker()
            }
        } finally {
            seekCallInProgress = false
        }
    }

    private fun clearPendingSeek(reference: String? = null) {
        if (reference != null && pendingSeek?.reference != reference) return
        val cleared = pendingSeek ?: return
        pendingSeek = null
        pendingSeekJob?.cancel()
        pendingSeekJob = null
        val current = player
        if (activeReference == cleared.reference && current != null) {
            positionClock.reset(
                positionMs = positions[cleared.reference] ?: cleared.previousPositionMs,
                playbackSpeed = current.playbackParameters.speed,
                isRendering = current.isPlaying && errorReference != cleared.reference,
            )
        }
    }

    private fun retainMaskedSeek(pending: PendingSeek?, current: Player) {
        val reference = pending?.reference ?: activeReference ?: return
        val reportedPosition = current.currentPosition.coerceAtLeast(0L)
        val existing = maskedSeek?.takeIf { it.reference == reference }
        if (existing != null && reportedPosition != existing.targetPositionMs) {
            maskedSeek = null
        }
        if (pending != null && reportedPosition == pending.positionMs &&
            (positions[reference] ?: pending.previousPositionMs) != pending.positionMs
        ) {
            maskedSeek = MaskedSeek(
                reference = reference,
                targetPositionMs = pending.positionMs,
                previousPositionMs = pending.previousPositionMs,
                generation = pending.generation,
                preserveAnchor = pending.preserveAnchor,
            )
        }
    }

    private fun readActualPosition(reference: String, current: Player): Long {
        val reportedPosition = current.currentPosition.coerceAtLeast(0L)
        if (errorReference == reference) return positions[reference] ?: reportedPosition
        val pending = pendingSeek?.takeIf { it.reference == reference }
        if (pending != null && reportedPosition == pending.positionMs) {
            return positions[reference] ?: pending.previousPositionMs
        }
        val masked = maskedSeek?.takeIf { it.reference == reference }
        if (masked != null && reportedPosition == masked.targetPositionMs &&
            (current.playbackState == Player.STATE_BUFFERING || errorReference == reference ||
                !current.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
        ) {
            return positions[reference] ?: masked.previousPositionMs
        }
        return reportedPosition
    }

    private fun saveActualPosition(
        reference: String,
        current: Player,
        positionOverride: Long? = null,
        forceSync: Boolean = false,
        anchorFloorMs: Long? = null,
    ) {
        val timestampMs = clock()
        val reportedPosition = positionOverride ?: readActualPosition(reference, current)
        val interpolatedPosition = positionClock.positionAt(timestampMs)
        val position = if (forceSync) {
            maxOf(reportedPosition, anchorFloorMs ?: reportedPosition)
        } else {
            maxOf(reportedPosition, positions[reference] ?: 0L, interpolatedPosition)
        }
        val isRendering = current.isPlaying && pendingSeek?.reference != reference &&
            errorReference != reference && current.playbackState != Player.STATE_ENDED
        positions[reference] = position
        sampledPositions[reference] = reportedPosition
        positionClock.reset(
            positionMs = position,
            timestampMs = timestampMs,
            playbackSpeed = current.playbackParameters.speed,
            isRendering = isRendering,
        )
        resolveDuration(reference, current)?.let { durations[reference] = it }
    }

    private fun handlePositionDiscontinuity(
        reference: String,
        current: Player,
        oldPosition: Player.PositionInfo?,
        newPosition: Player.PositionInfo?,
        reason: Int,
    ) {
        val pending = pendingSeek?.takeIf { it.reference == reference }
        val masked = maskedSeek?.takeIf { it.reference == reference }
        val reportedPosition = newPosition?.positionMs?.coerceAtLeast(0L)
            ?: current.currentPosition.coerceAtLeast(0L)
        val trackChanged = reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION ||
            reason == Player.DISCONTINUITY_REASON_SKIP ||
            reason == Player.DISCONTINUITY_REASON_REMOVE ||
            (oldPosition != null && newPosition != null && (
                oldPosition.mediaItemIndex != newPosition.mediaItemIndex ||
                    oldPosition.periodIndex != newPosition.periodIndex ||
                    oldPosition.mediaItem != newPosition.mediaItem
                ))
        val seekDiscontinuity = reason == Player.DISCONTINUITY_REASON_SEEK ||
            reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
        val ended = current.playbackState == Player.STATE_ENDED
        val seekUnavailable = !current.isCommandAvailable(
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
        )
        val initialMaskedSeek = pending?.takeIf {
            seekCallInProgress && reason == Player.DISCONTINUITY_REASON_SEEK &&
                current.playbackState == Player.STATE_BUFFERING &&
                reportedPosition == it.positionMs && it.positionMs != it.previousPositionMs
        }
        if (initialMaskedSeek != null) {
            maskedSeek = MaskedSeek(
                reference = reference,
                targetPositionMs = initialMaskedSeek.positionMs,
                previousPositionMs = initialMaskedSeek.previousPositionMs,
                generation = initialMaskedSeek.generation,
                preserveAnchor = initialMaskedSeek.preserveAnchor,
            )
            saveActualPosition(
                reference,
                current,
                positions[reference] ?: initialMaskedSeek.previousPositionMs,
            )
        } else if (ended || trackChanged) {
            maskedSeek = null
            clearPendingSeek(reference)
            saveActualPosition(reference, current, reportedPosition, forceSync = true)
        } else if (seekUnavailable) {
            retainMaskedSeek(pending, current)
            saveActualPosition(reference, current, forceSync = true)
            clearPendingSeek(reference)
        } else if (pending != null && seekDiscontinuity && pending.isAcknowledged(reportedPosition)) {
            clearPendingSeek(reference)
            maskedSeek = null
            saveActualPosition(
                reference,
                current,
                reportedPosition,
                forceSync = true,
                anchorFloorMs = if (pending.preserveAnchor) pending.positionMs else null,
            )
        } else if (pending == null && masked != null &&
            (reportedPosition != masked.targetPositionMs || current.playbackState != Player.STATE_BUFFERING)
        ) {
            maskedSeek = null
            saveActualPosition(
                reference,
                current,
                reportedPosition,
                forceSync = true,
                anchorFloorMs = if (masked.preserveAnchor) masked.targetPositionMs else null,
            )
        } else {
            saveActualPosition(reference, current)
        }
        publishTrack(reference, current)
        updateTicker()
    }

    private fun resolveDuration(reference: String, current: Player? = player): Long? {
        if (reference in completed) return durations[reference]
        val playerDuration = current?.duration?.takeIf { it > 0L && it != C.TIME_UNSET }
        val cachedDuration = durations[reference]?.takeIf { it > 0L }
        val metadataDuration = metadataDurations[reference]?.takeIf { it > 0L }
        val sampledPosition = sampledPositions[reference] ?: positions[reference] ?: 0L
        if (current?.playbackState == Player.STATE_ENDED && sampledPosition > 0L) {
            durations[reference] = sampledPosition
            return sampledPosition
        }
        val knownDuration = correctedAudioDuration(playerDuration, cachedDuration, metadataDuration)
        if (current != null && sampledPosition > 0L &&
            (knownDuration == null || sampledPosition > knownDuration)
        ) {
            durations[reference] = sampledPosition
            return sampledPosition
        }
        return knownDuration
    }

    private fun publishTrack(reference: String, current: Player? = player) {
        val activePlayer = current?.takeIf { activeReference == reference }
        val pendingPosition = pendingSeek?.takeIf { it.reference == reference }?.positionMs
        val actualPosition = sampledPositions[reference] ?: positions[reference] ?: 0L
        val duration = resolveDuration(reference, activePlayer)
        val displayedPosition = (pendingPosition ?: positions[reference] ?: actualPosition)
            .coerceAtLeast(0L)
        val status = when {
            errorReference == reference -> AudioStatus.ERROR
            activePlayer == null -> if (displayedPosition > 0L) AudioStatus.PAUSED else AudioStatus.IDLE
            activePlayer.playbackState == Player.STATE_ENDED -> AudioStatus.ENDED
            activePlayer.playbackState == Player.STATE_BUFFERING -> {
                if (activePlayer.playWhenReady) AudioStatus.BUFFERING else AudioStatus.PAUSED
            }
            activePlayer.isPlaying -> AudioStatus.PLAYING
            displayedPosition > 0L || activePlayer.playWhenReady -> AudioStatus.PAUSED
            else -> AudioStatus.IDLE
        }
        val state = AudioTrackState(
            positionMs = displayedPosition,
            durationMs = duration,
            isSeekable = activePlayer?.isCommandAvailable(
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
            ) == true && errorReference != reference,
            status = status,
            sampledPositionMs = actualPosition,
            playbackSpeed = activePlayer?.playbackParameters?.speed ?: 1f,
            isSeekPending = pendingPosition != null,
        )
        trackStates[reference] = state
        trackFlows.getOrPut(reference) { MutableStateFlow(state) }.value = state
        val currentState = mutableUiState.value
        if (currentState.tracks[reference] != state) {
            mutableUiState.value = currentState.copy(
                tracks = currentState.tracks + (reference to state),
            )
        }
    }

    private fun updateTicker() {
        val current = player
        val shouldTick = current?.isPlaying == true && activeReference != null && errorReference == null
        if (!shouldTick) {
            cancelTicker()
            return
        }
        if (tickerJob?.isActive == true && frameTickerJob?.isActive == true) return
        cancelTicker()
        tickerJob = scope.launch {
            while (isActive) {
                val reference = activeReference
                if (reference != null && pendingSeek == null) {
                    saveActualPosition(reference, current)
                    publishTrack(reference, current)
                }
                delay(progressIntervalMs)
            }
        }
        frameTickerJob = scope.launch {
            while (isActive) {
                val reference = activeReference
                if (reference != null && pendingSeek == null) {
                    advancePosition(reference)
                    publishTrack(reference, current)
                }
                delay(frameIntervalMs)
            }
        }
    }

    private fun advancePosition(reference: String) {
        val timestampMs = clock()
        val position = maxOf(
            positions[reference] ?: 0L,
            positionClock.positionAt(timestampMs),
        )
        positions[reference] = position
        positionClock.reset(
            positionMs = position,
            timestampMs = timestampMs,
            playbackSpeed = positionClock.playbackSpeed,
            isRendering = positionClock.isRendering,
        )
    }

    private fun cancelTicker() {
        tickerJob?.cancel()
        tickerJob = null
        frameTickerJob?.cancel()
        frameTickerJob = null
    }
}

internal class AudioPositionClock(
    initialPositionMs: Long = 0L,
    initialPlaybackSpeed: Float = 1f,
    private val nowMs: () -> Long,
) {
    var positionMs = initialPositionMs.coerceAtLeast(0L)
        private set
    var playbackSpeed = initialPlaybackSpeed.normalizedPlaybackSpeed()
        private set
    var isRendering = false
        private set
    private var anchorTimeMs = nowMs()

    fun positionAt(timestampMs: Long = nowMs()): Long {
        if (!isRendering) return positionMs
        return interpolateAudioPosition(
            sampledPositionMs = positionMs,
            elapsedSinceSampleMs = timestampMs - anchorTimeMs,
            playbackSpeed = playbackSpeed,
        )
    }

    fun reset(
        positionMs: Long,
        timestampMs: Long = nowMs(),
        playbackSpeed: Float = this.playbackSpeed,
        isRendering: Boolean = this.isRendering,
    ) {
        this.positionMs = positionMs.coerceAtLeast(0L)
        anchorTimeMs = timestampMs
        this.playbackSpeed = playbackSpeed.normalizedPlaybackSpeed()
        this.isRendering = isRendering
    }
}

internal fun interpolateAudioPosition(
    sampledPositionMs: Long,
    elapsedSinceSampleMs: Long,
    playbackSpeed: Float,
): Long {
    val sampled = sampledPositionMs.coerceAtLeast(0L)
    val elapsed = elapsedSinceSampleMs.coerceAtLeast(0L)
    val speed = playbackSpeed.normalizedPlaybackSpeed()
    val increment = (elapsed.toDouble() * speed.toDouble()).toLong()
    return if (increment > Long.MAX_VALUE - sampled) Long.MAX_VALUE else sampled + increment
}

private fun Float.normalizedPlaybackSpeed(): Float =
    takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f

private fun Player.Events.containsAny(vararg events: Int): Boolean = events.any(::contains)

private fun readAudioDuration(context: Context, uri: Uri): Long? {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        return retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
            ?.takeIf { it >= 0L }
    } catch (_: RuntimeException) {
        return null
    } catch (_: IOException) {
        return null
    } finally {
        try {
            retriever.release()
        } catch (_: RuntimeException) {
        }
    }
}
