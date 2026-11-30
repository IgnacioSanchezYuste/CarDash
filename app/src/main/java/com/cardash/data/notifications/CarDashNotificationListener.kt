package com.cardash.data.notifications

import android.app.Notification
import android.graphics.Bitmap
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.toBitmap
import com.cardash.data.calls.CallRepository
import com.cardash.data.messages.MessageAnnouncer
import com.cardash.data.messages.MessageLine
import com.cardash.data.messages.MessageNotificationParser
import com.cardash.data.messages.MessageSnapshot
import com.cardash.data.messages.MessagesRepository
import com.cardash.domain.repository.MediaRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Servicio que el sistema enlaza cuando el usuario concede el acceso a notificaciones.
 *
 * - Su existencia (y el permiso) es lo que nos autoriza a llamar a MediaSessionManager.getActiveSessions().
 * - Reenvía las notificaciones de Google Maps al repositorio de navegación.
 *
 * Todo el procesado va protegido: una notificación con un formato inesperado no debe tumbar el servicio.
 */
@AndroidEntryPoint
class CarDashNotificationListener : NotificationListenerService() {

    @Inject lateinit var navigationRepository: NotificationNavigationRepository
    @Inject lateinit var mediaRepository: MediaRepository
    @Inject lateinit var messagesRepository: MessagesRepository
    @Inject lateinit var messageAnnouncer: MessageAnnouncer
    @Inject lateinit var callRepository: CallRepository

    private var initialSync = false

    override fun onListenerConnected() {
        super.onListenerConnected()
        mediaRepository.start()
        messageAnnouncer.start()
        callRepository.start()
        safely {
            // Lo que ya estaba al conectar no es "nuevo": se registra sin leerlo en voz alta
            initialSync = true
            try {
                activeNotifications.orEmpty().forEach(::handlePosted)
            } finally {
                initialSync = false
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        navigationRepository.clear()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) safely { handlePosted(sbn) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        safely {
            if (sbn.packageName in MapsNotificationParser.NAVIGATION_PACKAGES) navigationRepository.onNotificationRemoved(sbn.key)
            else messagesRepository.onRemoved(sbn.key)
        }
    }

    private fun handlePosted(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        if (sbn.packageName == packageName) return
        if (notification.category == Notification.CATEGORY_CALL) {
            callRepository.onCallNotification(notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString())
            return
        }
        if (sbn.packageName !in MapsNotificationParser.NAVIGATION_PACKAGES) {
            handleMessage(sbn, notification)
            return
        }
        navigationRepository.onNotificationPosted(
            key = sbn.key,
            snapshot = notification.toSnapshot(sbn),
            loadIcon = { notification.loadManeuverIcon() },
        )
    }

    private fun Notification.toSnapshot(sbn: StatusBarNotification): NotificationSnapshot {
        val extras = extras
        return NotificationSnapshot(
            packageName = sbn.packageName,
            isOngoing = sbn.isOngoing,
            category = category,
            title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
        )
    }

    private fun handleMessage(sbn: StatusBarNotification, notification: Notification) {
        val replyAction = notification.actions?.firstOrNull { action ->
            action.remoteInputs?.any { it.allowFreeFormInput } == true
        }
        val snapshot = notification.toMessageSnapshot(sbn, canReply = replyAction != null)
        val message = MessageNotificationParser.parse(snapshot, messagesRepository.lastSeenFor(sbn.key)) ?: return
        messagesRepository.onMessage(message, replyAction, announce = !initialSync)
    }

    private fun Notification.toMessageSnapshot(sbn: StatusBarNotification, canReply: Boolean): MessageSnapshot {
        val extras = extras
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(this)
        return MessageSnapshot(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appLabel(sbn.packageName),
            category = category,
            isGroupSummary = flags and Notification.FLAG_GROUP_SUMMARY != 0,
            isOngoing = sbn.isOngoing,
            conversationTitle = style?.conversationTitle?.toString()
                ?: extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            isGroupConversation = style?.isGroupConversation == true,
            title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            messages = style?.messages.orEmpty().mapNotNull { m ->
                val text = m.text?.toString() ?: return@mapNotNull null
                MessageLine(m.person?.name?.toString(), text, m.timestamp)
            },
            postTimeMillis = sbn.postTime,
            canReply = canReply,
        )
    }

    private fun appLabel(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    /** Maps usa el icono grande de la notificación para la flecha de la maniobra. */
    private fun Notification.loadManeuverIcon(): Bitmap? {
        val drawable = getLargeIcon()?.loadDrawable(this@CarDashNotificationListener) ?: return null
        val width = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(MAX_ICON_PX) ?: MAX_ICON_PX
        val height = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(MAX_ICON_PX) ?: MAX_ICON_PX
        return drawable.toBitmap(width, height)
    }

    private inline fun safely(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo procesar una notificación", e)
        }
    }

    private companion object {
        const val TAG = "CarDashListener"
        const val MAX_ICON_PX = 256
    }
}
