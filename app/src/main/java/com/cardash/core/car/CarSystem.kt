package com.cardash.core.car

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.cardash.R
import com.cardash.domain.model.BtDevice
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recibe la conexión/desconexión Bluetooth (ACL). Estas difusiones están exentas de las
 * restricciones de difusiones implícitas, así que llegan aunque CarDash no esté abierta.
 * Requiere BLUETOOTH_CONNECT en Android 12+.
 */
@AndroidEntryPoint
class CarBluetoothReceiver : BroadcastReceiver() {

    @Inject lateinit var carMode: CarModeManager

    override fun onReceive(context: Context, intent: Intent) {
        val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        val address = runCatching { device.address }.getOrNull() ?: return
        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> carMode.onAclConnected(address)
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> carMode.onAclDisconnected(address)
        }
    }
}

/**
 * Asociación del coche con CompanionDeviceManager. Además de elegir el dispositivo con el selector
 * del sistema, da a CarDash permiso para abrirse desde segundo plano al conectar el coche.
 */
object CompanionAssociation {

    fun hasAssociation(context: Context): Boolean {
        val cdm = context.getSystemService(CompanionDeviceManager::class.java) ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) cdm.myAssociations.isNotEmpty()
            else @Suppress("DEPRECATION") cdm.associations.isNotEmpty()
        }.getOrDefault(false)
    }

    /**
     * Muestra el selector del sistema con los dispositivos Bluetooth. [onChooser] recibe el
     * IntentSender que la Activity debe lanzar; el resultado se interpreta con [deviceFromResult].
     */
    @SuppressLint("MissingPermission")
    fun requestAssociation(activity: Activity, onChooser: (IntentSender) -> Unit, onError: () -> Unit) {
        val cdm = activity.getSystemService(CompanionDeviceManager::class.java) ?: return onError()
        val request = AssociationRequest.Builder()
            .addDeviceFilter(BluetoothDeviceFilter.Builder().build())
            .setSingleDevice(false)
            .build()
        val callback = object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) = onChooser(intentSender)

            @Deprecated("API < 33")
            override fun onDeviceFound(intentSender: IntentSender) = onChooser(intentSender)

            override fun onFailure(error: CharSequence?) = onError()
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cdm.associate(request, MainExecutor, callback)
            } else {
                @Suppress("DEPRECATION")
                cdm.associate(request, callback, Handler(Looper.getMainLooper()))
            }
        }.onFailure { onError() }
    }

    @SuppressLint("MissingPermission")
    fun deviceFromResult(context: Context, data: Intent?): BtDevice? {
        data ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val info = IntentCompat.getParcelableExtra(data, CompanionDeviceManager.EXTRA_ASSOCIATION, AssociationInfo::class.java)
            val address = info?.deviceMacAddress?.toString()?.uppercase()
            if (address != null) return BtDevice(address, info.displayName?.toString() ?: address)
        }
        @Suppress("DEPRECATION")
        val device = IntentCompat.getParcelableExtra(data, CompanionDeviceManager.EXTRA_DEVICE, BluetoothDevice::class.java)
            ?: return null
        val name = if (hasConnectPermission(context)) runCatching { device.name }.getOrNull() else null
        return BtDevice(device.address, name ?: device.address)
    }

    private fun hasConnectPermission(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private object MainExecutor : Executor {
        private val handler = Handler(Looper.getMainLooper())
        override fun execute(command: Runnable) {
            handler.post(command)
        }
    }
}

/** Notificaciones propias de CarDash (respaldo para abrirla al conectar el coche). */
@Singleton
class CarNotifications @Inject constructor(@ApplicationContext private val context: Context) {

    fun showCarConnected(openIntent: Intent) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_CAR, context.getString(R.string.channel_car), NotificationManager.IMPORTANCE_HIGH),
        )
        val pending = PendingIntent.getActivity(context, 0, openIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, CHANNEL_CAR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.car_connected_title))
            .setContentText(context.getString(R.string.car_connected_body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .build()
        nm.notify(ID_CAR_CONNECTED, notification)
    }

    fun cancelCarConnected() {
        context.getSystemService(NotificationManager::class.java)?.cancel(ID_CAR_CONNECTED)
    }

    private companion object {
        const val CHANNEL_CAR = "car"
        const val ID_CAR_CONNECTED = 1
    }
}
