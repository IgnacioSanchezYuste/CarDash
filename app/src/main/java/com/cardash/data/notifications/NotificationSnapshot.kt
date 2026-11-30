package com.cardash.data.notifications

/**
 * Copia neutra (sin tipos de Android) de los campos de una notificación que nos interesan.
 * Permite probar el parser en la JVM y aísla al resto de la app del formato de StatusBarNotification.
 */
data class NotificationSnapshot(
    val packageName: String,
    val isOngoing: Boolean,
    val category: String?,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val subText: String?,
)
