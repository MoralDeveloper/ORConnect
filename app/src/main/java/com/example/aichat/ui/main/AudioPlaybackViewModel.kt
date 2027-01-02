package com.example.aichat.ui.main

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.media3.common.Player
import com.example.aichat.data.chat.ChatAttachments
import com.example.aichat.data.chat.ChatMessage

class AudioPlaybackViewModel internal constructor(
    internal val controller: AudioPlaybackController,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    internal constructor(
        context: Context,
        savedStateHandle: SavedStateHandle,
        playerFactory: (Context) -> Player = ::createAudioPlayer,
    ) : this(AudioPlaybackController(context, playerFactory = playerFactory), savedStateHandle)

    private var chatId: String? = savedStateHandle[KEY_CHAT_ID]
    private var hasSynced = false
    private var restorationPending = savedStateHandle.get<String>(KEY_REFERENCE) != null

    internal fun sync(
        currentChatId: String?,
        messages: List<ChatMessage>,
        attachments: ChatAttachments?,
    ) {
        if (restorationPending && !hasSynced) {
            if (currentChatId == null) return
            if (messages.isEmpty() && currentChatId == chatId) return
        }
        hasSynced = true
        if (chatId != currentChatId) {
            controller.retain(emptySet())
            clearPlaybackSnapshot()
            chatId = currentChatId
            savedStateHandle[KEY_CHAT_ID] = currentChatId
        }
        val references = messages.flatMap { it.audios + it.generatedAudios }.toSet()
        controller.retain(references)
        if (controller.activeReference?.let { it !in references } == true) {
            clearPlaybackSnapshot()
        }
        val reference = savedStateHandle.get<String>(KEY_REFERENCE) ?: return
        if (controller.activeReference != null) return
        if (reference !in references) {
            clearPlaybackSnapshot()
            return
        }
        val uri = attachments?.playableUri(reference) ?: return
        controller.restore(
            AudioPlaybackSnapshot(
                reference = reference,
                positionMs = savedStateHandle.get<Long>(KEY_POSITION) ?: 0L,
                playWhenReady = savedStateHandle.get<Boolean>(KEY_PLAY_WHEN_READY) == true,
            ),
            uri,
            attachments.labelOf(reference),
        )
        clearPlaybackSnapshot()
    }

    internal fun saveSnapshot() {
        val snapshot = controller.snapshot()
        if (snapshot == null) {
            if (!restorationPending) clearPlaybackSnapshot()
            return
        }
        savedStateHandle[KEY_CHAT_ID] = chatId
        savedStateHandle[KEY_REFERENCE] = snapshot.reference
        savedStateHandle[KEY_POSITION] = snapshot.positionMs
        savedStateHandle[KEY_PLAY_WHEN_READY] = snapshot.playWhenReady
    }

    internal fun onHostStop() {
        controller.pause()
        saveSnapshot()
    }

    override fun onCleared() {
        saveSnapshot()
        controller.release()
        super.onCleared()
    }

    private fun clearPlaybackSnapshot() {
        restorationPending = false
        savedStateHandle.remove<String>(KEY_REFERENCE)
        savedStateHandle.remove<Long>(KEY_POSITION)
        savedStateHandle.remove<Boolean>(KEY_PLAY_WHEN_READY)
    }

    private companion object {
        const val KEY_CHAT_ID = "audio_playback_chat_id"
        const val KEY_REFERENCE = "audio_playback_reference"
        const val KEY_POSITION = "audio_playback_position"
        const val KEY_PLAY_WHEN_READY = "audio_playback_play_when_ready"
    }
}
