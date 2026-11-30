package com.cardash.data.messages

/** Un mensaje dentro de una notificación MessagingStyle. */
data class MessageLine(val sender: String?, val text: String, val timeMillis: Long)

/** Copia de los campos de una notificación de mensajería, sin tipos de Android (testeable en JVM). */
data class MessageSnapshot(
    val key: String,
    val packageName: String,
    val appName: String,
    val category: String?,
    val isGroupSummary: Boolean,
    val isOngoing: Boolean,
    val conversationTitle: String?,
    val isGroupConversation: Boolean,
    val title: String?,
    val text: String?,
    val messages: List<MessageLine>,
    val postTimeMillis: Long,
    val canReply: Boolean,
)

data class IncomingMessage(
    val key: String,
    val packageName: String,
    val appName: String,
    val sender: String,
    /** Nombre del grupo o, en chats individuales, el contacto. */
    val conversation: String,
    val text: String,
    val timeMillis: Long,
    val isGroup: Boolean,
    val canReply: Boolean,
)

/**
 * Decide si una notificación es un mensaje nuevo y extrae remitente y texto. Pensado para
 * WhatsApp, Telegram, Signal, Mensajes de Google… (cualquier app que use MessagingStyle o la
 * categoría "msg"). Nunca lanza excepciones.
 */
object MessageNotificationParser {

    private val KNOWN_MESSENGERS = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.thoughtcrime.securesms",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.facebook.orca",
        "com.instagram.android", "com.discord", "com.Slack", "com.microsoft.teams",
    )

    // Resúmenes que algunas apps publican como si fueran mensajes ("5 mensajes nuevos")
    private val SUMMARY_TEXT = Regex("""^\d+\s+(mensajes?|messages?|chats?)\b.*""", RegexOption.IGNORE_CASE)

    /**
     * @param lastSeenMillis hora del último mensaje ya procesado de esta conversación (las apps
     *  vuelven a publicar la notificación con todo el historial).
     */
    fun parse(s: MessageSnapshot, lastSeenMillis: Long = 0L): IncomingMessage? = runCatching {
        if (s.isGroupSummary || s.isOngoing) return null
        val looksLikeMessage = s.category == "msg" || s.messages.isNotEmpty() || s.packageName in KNOWN_MESSENGERS
        if (!looksLikeMessage) return null

        val last = s.messages.maxByOrNull { it.timeMillis }
        val text: String
        val sender: String
        val time: Long
        if (last != null) {
            // El remitente null en MessagingStyle es el propio usuario: no se lee lo que uno envía
            sender = last.sender?.takeIf { it.isNotBlank() } ?: return null
            text = last.text
            time = last.timeMillis
        } else {
            sender = s.title?.takeIf { it.isNotBlank() } ?: return null
            text = s.text.orEmpty()
            time = s.postTimeMillis
        }
        if (text.isBlank() || SUMMARY_TEXT.matches(text.trim())) return null
        if (time <= lastSeenMillis) return null

        val conversation = s.conversationTitle?.takeIf { it.isNotBlank() } ?: sender
        IncomingMessage(
            key = s.key,
            packageName = s.packageName,
            appName = s.appName,
            sender = sender,
            conversation = conversation,
            text = text.trim(),
            timeMillis = time,
            isGroup = s.isGroupConversation || (s.conversationTitle != null && s.conversationTitle != sender),
            canReply = s.canReply,
        )
    }.getOrNull()
}
