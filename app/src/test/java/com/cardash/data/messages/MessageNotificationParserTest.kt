package com.cardash.data.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageNotificationParserTest {

    private fun snapshot(
        pkg: String = "com.whatsapp",
        category: String? = "msg",
        conversationTitle: String? = null,
        isGroup: Boolean = false,
        title: String? = "Ana",
        text: String? = "¿Llegas ya?",
        messages: List<MessageLine> = emptyList(),
        summary: Boolean = false,
        ongoing: Boolean = false,
        canReply: Boolean = true,
    ) = MessageSnapshot(
        key = "k1", packageName = pkg, appName = "WhatsApp", category = category, isGroupSummary = summary,
        isOngoing = ongoing, conversationTitle = conversationTitle, isGroupConversation = isGroup,
        title = title, text = text, messages = messages, postTimeMillis = 1_000, canReply = canReply,
    )

    @Test
    fun `chat individual con MessagingStyle toma el ultimo mensaje`() {
        val m = MessageNotificationParser.parse(
            snapshot(messages = listOf(MessageLine("Ana", "Hola", 10), MessageLine("Ana", "¿Llegas ya?", 20))),
        )!!
        assertEquals("Ana", m.sender)
        assertEquals("Ana", m.conversation)
        assertEquals("¿Llegas ya?", m.text)
        assertEquals(20L, m.timeMillis)
        assertFalse(m.isGroup)
        assertTrue(m.canReply)
    }

    @Test
    fun `grupo usa el titulo de la conversacion`() {
        val m = MessageNotificationParser.parse(
            snapshot(conversationTitle = "Familia", isGroup = true, messages = listOf(MessageLine("Papá", "Cena a las 9", 5))),
        )!!
        assertEquals("Papá", m.sender)
        assertEquals("Familia", m.conversation)
        assertTrue(m.isGroup)
    }

    @Test
    fun `los mensajes ya vistos y los propios no se repiten`() {
        val s = snapshot(messages = listOf(MessageLine("Ana", "Hola", 10)))
        assertNull(MessageNotificationParser.parse(s, lastSeenMillis = 10))
        // remitente null en MessagingStyle = lo envió el propio usuario
        assertNull(MessageNotificationParser.parse(snapshot(messages = listOf(MessageLine(null, "Voy", 30)))))
    }

    @Test
    fun `sin MessagingStyle usa titulo y texto`() {
        val m = MessageNotificationParser.parse(snapshot(pkg = "com.google.android.apps.messaging"))!!
        assertEquals("Ana", m.sender)
        assertEquals("¿Llegas ya?", m.text)
    }

    @Test
    fun `descarta resumenes, notificaciones fijas y apps que no son de mensajes`() {
        assertNull(MessageNotificationParser.parse(snapshot(summary = true)))
        assertNull(MessageNotificationParser.parse(snapshot(ongoing = true)))
        assertNull(MessageNotificationParser.parse(snapshot(text = "5 mensajes nuevos")))
        assertNull(MessageNotificationParser.parse(snapshot(pkg = "com.example.shop", category = "promo")))
        assertNull(MessageNotificationParser.parse(snapshot(text = "  ")))
    }
}
