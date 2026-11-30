package com.cardash.data.messages

import android.content.Context
import com.cardash.R
import com.cardash.core.car.CarModeManager
import com.cardash.core.voice.Speaker
import com.cardash.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mientras conduces (coche conectado o CarDash en pantalla): lee en voz alta los mensajes nuevos
 * y, si está activado, responde automáticamente a los chats individuales (una vez cada
 * [AUTO_REPLY_COOLDOWN_MS] por conversación, para no repetir la respuesta en cada mensaje).
 */
@Singleton
class MessageAnnouncer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val messages: MessagesRepository,
    private val settings: SettingsRepository,
    private val carMode: CarModeManager,
    private val speaker: Speaker,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false
    private val lastAutoReply = mutableMapOf<String, Long>()

    fun start() {
        if (started) return
        started = true
        scope.launch {
            messages.incoming.collect { message ->
                if (!carMode.drivingActive.value) return@collect
                val s = settings.settings.first()
                if (s.readMessagesAloud) speaker.speak(announcement(message))
                if (s.autoReply && !message.isGroup && message.canReply && shouldAutoReply(message.conversation)) {
                    messages.reply(message.key, s.autoReplyText)
                }
            }
        }
    }

    fun read(message: IncomingMessage) {
        speaker.speak(announcement(message))
    }

    private fun announcement(m: IncomingMessage): String =
        if (m.isGroup) context.getString(R.string.tts_message_group, m.sender, m.conversation, m.text)
        else context.getString(R.string.tts_message, m.sender, m.text)

    private fun shouldAutoReply(conversation: String): Boolean {
        val now = System.currentTimeMillis()
        val last = lastAutoReply[conversation]
        if (last != null && now - last < AUTO_REPLY_COOLDOWN_MS) return false
        lastAutoReply[conversation] = now
        return true
    }

    private companion object {
        const val AUTO_REPLY_COOLDOWN_MS = 30 * 60_000L
    }
}
