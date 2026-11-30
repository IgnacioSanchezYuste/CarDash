package com.cardash.ui.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardash.data.calls.CallRepository
import com.cardash.data.calls.CallState
import com.cardash.data.messages.IncomingMessage
import com.cardash.data.messages.MessageAnnouncer
import com.cardash.data.messages.MessagesRepository
import com.cardash.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ReplyResult { SENT, FAILED }

/** Mensajes pendientes y llamadas: lo que se superpone a cualquier pantalla de CarDash. */
@HiltViewModel
class MessagesViewModel @Inject constructor(
    private val messages: MessagesRepository,
    private val announcer: MessageAnnouncer,
    private val settings: SettingsRepository,
    private val calls: CallRepository,
) : ViewModel() {

    val latest: StateFlow<IncomingMessage?> = messages.messages
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val pendingCount: StateFlow<Int> = messages.messages
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val call: StateFlow<CallState> = calls.state

    private val _result = MutableStateFlow<ReplyResult?>(null)
    val result: StateFlow<ReplyResult?> = _result.asStateFlow()
    private var resultJob: Job? = null

    fun canControlCalls(): Boolean = calls.hasPermission()

    fun read(message: IncomingMessage) = announcer.read(message)

    fun dismiss(message: IncomingMessage) = messages.dismiss(message.key)

    fun reply(message: IncomingMessage, text: String) {
        show(if (text.isNotBlank() && messages.reply(message.key, text.trim())) ReplyResult.SENT else ReplyResult.FAILED)
    }

    /** Respuesta rápida con el texto de la respuesta automática ("Voy conduciendo…"). */
    fun quickReply(message: IncomingMessage) {
        viewModelScope.launch { reply(message, settings.settings.first().autoReplyText) }
    }

    fun answer() {
        calls.answer()
    }

    fun hangUp() {
        calls.hangUp()
    }

    private fun show(value: ReplyResult) {
        resultJob?.cancel()
        _result.value = value
        resultJob = viewModelScope.launch {
            delay(RESULT_MS)
            _result.value = null
        }
    }

    companion object {
        const val RESULT_MS = 2_500L
    }
}
