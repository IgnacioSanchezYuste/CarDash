package com.cardash.data.messages

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mensajes recibidos mientras CarDash escucha notificaciones. Guarda en memoria (nunca en disco)
 * los últimos sin atender y la acción "Responder" de cada conversación para contestar sin abrir
 * la app de mensajería (como Android Auto).
 */
@Singleton
class MessagesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _messages = MutableStateFlow<List<IncomingMessage>>(emptyList())

    /** Mensajes pendientes, el más reciente primero. */
    val messages: StateFlow<List<IncomingMessage>> = _messages.asStateFlow()

    private val _incoming = MutableSharedFlow<IncomingMessage>(extraBufferCapacity = 8)

    /** Cada mensaje nuevo, una vez (para leerlo en voz alta o responder automáticamente). */
    val incoming: SharedFlow<IncomingMessage> = _incoming.asSharedFlow()

    private val replyActions = mutableMapOf<String, Notification.Action>()
    private val lastSeen = mutableMapOf<String, Long>()

    fun lastSeenFor(key: String): Long = lastSeen[key] ?: 0L

    fun onMessage(message: IncomingMessage, replyAction: Notification.Action?, announce: Boolean = true) {
        lastSeen[message.key] = message.timeMillis
        if (replyAction != null) replyActions[message.key] = replyAction
        _messages.update { current -> (listOf(message) + current.filterNot { it.key == message.key }).take(MAX_PENDING) }
        if (announce) _incoming.tryEmit(message)
    }

    /** La app de mensajería quitó la notificación (leído en el móvil): ya no está pendiente. */
    fun onRemoved(key: String) {
        replyActions.remove(key)
        _messages.update { list -> list.filterNot { it.key == key } }
    }

    fun dismiss(key: String) {
        _messages.update { list -> list.filterNot { it.key == key } }
    }

    /** Responde usando la acción de la notificación. Devuelve false si la app no lo permite. */
    fun reply(key: String, text: String): Boolean {
        val action = replyActions[key] ?: return false
        val input = action.remoteInputs?.firstOrNull { it.allowFreeFormInput } ?: return false
        return runCatching {
            val intent = Intent()
            RemoteInput.addResultsToIntent(arrayOf(input), intent, Bundle().apply { putCharSequence(input.resultKey, text) })
            action.actionIntent.send(context, 0, intent)
            dismiss(key)
            true
        }.getOrDefault(false)
    }

    private companion object {
        const val MAX_PENDING = 10
    }
}
