package com.cardash.core.system

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import com.cardash.data.notifications.CarDashNotificationListener
import com.cardash.data.notifications.MapsNotificationParser

enum class MapsLaunchResult {
    /** Se pidió abrir Maps al lado; si el sistema no lo respeta lo detectaremos al volver. */
    LAUNCHED,
    MAPS_NOT_INSTALLED,
}

/**
 * Lanza apps externas. Necesita la Activity (no el contexto de aplicación) porque
 * FLAG_ACTIVITY_LAUNCH_ADJACENT coloca la nueva ventana junto a la Activity que la lanza
 * (sin Activity de origen el sistema ignora la petición).
 */
object ExternalAppLauncher {

    /**
     * Abre Maps en pantalla dividida junto a CarDash.
     *
     * El lado lo decide el sistema: la app lanzada va a la posición secundaria (a la derecha en
     * horizontal) y no hay API pública para elegirlo. Probado en dispositivo: forzar el orden
     * inverso (abrir CarDash "al lado de Maps" con startActivities) deja la pantalla dividida del
     * sistema en un estado inconsistente, así que no se hace. Para tener Maps a la izquierda, el
     * usuario intercambia los lados una vez (doble toque en el divisor) y el sistema lo recuerda.
     */
    fun launchMapsAdjacent(activity: Activity): MapsLaunchResult {
        val maps = activity.packageManager.getLaunchIntentForPackage(MapsNotificationParser.MAPS_PACKAGE)
            ?: return MapsLaunchResult.MAPS_NOT_INSTALLED
        maps.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            activity.startActivity(maps)
            MapsLaunchResult.LAUNCHED
        } catch (_: ActivityNotFoundException) {
            MapsLaunchResult.MAPS_NOT_INSTALLED
        } catch (_: SecurityException) {
            MapsLaunchResult.MAPS_NOT_INSTALLED
        }
    }

    /**
     * Llama a un número: directamente si hay permiso CALL_PHONE (un toque) o, si no, abre el
     * marcador con el número puesto.
     */
    fun call(context: Context, number: String): Boolean {
        val uri = Uri.fromParts("tel", number, null)
        val direct = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CALL_PHONE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        return (direct && tryStart(context, Intent(Intent.ACTION_CALL, uri))) || tryStart(context, Intent(Intent.ACTION_DIAL, uri))
    }

    /**
     * Navegación en Google Maps hasta [destination] (dirección o "lat,lng"), al lado de CarDash.
     * [walking] para ir andando hasta el coche aparcado.
     */
    fun navigateTo(activity: Activity, destination: String, walking: Boolean = false): Boolean {
        val mode = if (walking) "w" else "d"
        val intent = Intent(Intent.ACTION_VIEW, "google.navigation:q=${Uri.encode(destination)}&mode=$mode".toUri())
            .setPackage(MapsNotificationParser.MAPS_PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_NEW_TASK)
        return tryStart(activity, intent) ||
            tryStart(activity, Intent(Intent.ACTION_VIEW, "geo:0,0?q=${Uri.encode(destination)}".toUri()))
    }

    /** Abre el marcador del sistema (no requiere el permiso CALL_PHONE). */
    fun openDialer(activity: Activity): Boolean =
        tryStart(activity, Intent(Intent.ACTION_DIAL))

    /** Asistente de voz manos libres; si no existe, el asistente genérico del sistema. */
    fun openVoiceAssistant(activity: Activity): Boolean =
        tryStart(activity, Intent(Intent.ACTION_VOICE_COMMAND)) ||
            tryStart(activity, Intent(Intent.ACTION_ASSIST))

    /**
     * Pantalla de acceso a notificaciones. En Android 11+ intentamos ir directos al interruptor
     * de CarDash; si el fabricante no lo admite, vamos a la lista general.
     */
    fun openNotificationAccessSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(context, CarDashNotificationListener::class.java).flattenToString(),
            )
            if (tryStart(context, detail)) return true
        }
        return tryStart(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    /** Info de la app: desde aquí se permiten los "ajustes restringidos" en apps instaladas desde APK. */
    fun openAppDetails(context: Context): Boolean =
        tryStart(
            context,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        )

    private fun tryStart(context: Context, intent: Intent): Boolean {
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
