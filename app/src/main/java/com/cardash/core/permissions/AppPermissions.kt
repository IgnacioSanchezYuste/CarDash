package com.cardash.core.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.cardash.R

/**
 * Permisos de ejecución agrupados por función. Todos son opcionales: sin ellos la función
 * correspondiente se oculta o muestra cómo activarla.
 */
enum class PermissionFeature(@StringRes val title: Int, @StringRes val reason: Int) {
    LOCATION(R.string.perm_location, R.string.perm_location_reason),
    BLUETOOTH(R.string.perm_bluetooth, R.string.perm_bluetooth_reason),
    NOTIFICATIONS(R.string.perm_notifications, R.string.perm_notifications_reason),
    PHONE(R.string.perm_phone, R.string.perm_phone_reason),
    SMS(R.string.perm_sms, R.string.perm_sms_reason),
    CALENDAR(R.string.perm_calendar, R.string.perm_calendar_reason),
    ;

    /** Permisos de esta función en la versión de Android actual (vacío = no hace falta pedir nada). */
    val permissions: Array<String>
        get() = when (this) {
            LOCATION -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            BLUETOOTH -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyArray()
            NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()
            PHONE -> arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS)
            SMS -> arrayOf(Manifest.permission.SEND_SMS)
            CALENDAR -> arrayOf(Manifest.permission.READ_CALENDAR)
        }

    /** Concedido si lo está al menos uno (ubicación aproximada basta) o no hace falta ninguno. */
    fun isGranted(context: Context): Boolean {
        val needed = permissions
        if (needed.isEmpty()) return true
        return when (this) {
            LOCATION -> needed.any { granted(context, it) }
            else -> needed.all { granted(context, it) }
        }
    }

    companion object {
        fun granted(context: Context, permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}
