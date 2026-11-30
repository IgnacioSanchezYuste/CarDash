package com.cardash.core.permissions

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import com.cardash.data.notifications.CarDashNotificationListener
import com.cardash.domain.repository.NotificationAccessChecker
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class SystemNotificationAccessChecker @Inject constructor(
    @ApplicationContext private val context: Context,
) : NotificationAccessChecker {

    override fun isGranted(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    override fun requestRebind() {
        try {
            NotificationListenerService.requestRebind(
                ComponentName(context, CarDashNotificationListener::class.java),
            )
        } catch (_: Exception) {
            // Si el sistema no lo permite en este momento, el listener se enlazará por su cuenta
        }
    }
}
