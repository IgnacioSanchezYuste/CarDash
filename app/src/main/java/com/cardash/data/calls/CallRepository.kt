package com.cardash.data.calls

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.cardash.core.permissions.PermissionFeature
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface CallState {
    data object Idle : CallState
    data class Ringing(val caller: String?) : CallState
    data class InCall(val caller: String?, val sinceMillis: Long) : CallState
}

/**
 * Estado de las llamadas (TelephonyManager) y acciones contestar/colgar (TelecomManager).
 * El nombre de quien llama sale de la notificación de llamada del marcador, que recibe el
 * listener de notificaciones (no necesitamos leer el registro de llamadas).
 */
@Singleton
class CallRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _state = MutableStateFlow<CallState>(CallState.Idle)
    val state: StateFlow<CallState> = _state.asStateFlow()

    private var callerName: String? = null
    private var started = false

    fun hasPermission(): Boolean = PermissionFeature.PHONE.isGranted(context)

    @SuppressLint("MissingPermission")
    fun start() {
        if (started) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val telephony = context.getSystemService(TelephonyManager::class.java) ?: return
        started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                telephony.registerTelephonyCallback(context.mainExecutor, object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) = onState(state)
                })
            } else {
                @Suppress("DEPRECATION")
                telephony.listen(object : PhoneStateListener() {
                    @Deprecated("API < 31")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) = onState(state)
                }, PhoneStateListener.LISTEN_CALL_STATE)
            }
            true
        }.getOrDefault(false)
    }

    /** Título de la notificación de llamada del marcador ("Ana", o el número). */
    fun onCallNotification(title: String?) {
        if (title.isNullOrBlank()) return
        callerName = title
        _state.value = when (val s = _state.value) {
            is CallState.Ringing -> s.copy(caller = title)
            is CallState.InCall -> s.copy(caller = title)
            CallState.Idle -> CallState.Idle
        }
    }

    @SuppressLint("MissingPermission")
    fun answer(): Boolean = withTelecom { it.acceptRingingCall() }

    @SuppressLint("MissingPermission")
    fun hangUp(): Boolean = withTelecom {
        @Suppress("DEPRECATION")
        it.endCall()
    }

    private fun onState(state: Int) {
        _state.value = when (state) {
            TelephonyManager.CALL_STATE_RINGING -> CallState.Ringing(callerName)
            TelephonyManager.CALL_STATE_OFFHOOK -> CallState.InCall(callerName, (_state.value as? CallState.InCall)?.sinceMillis ?: System.currentTimeMillis())
            else -> {
                callerName = null
                CallState.Idle
            }
        }
    }

    private inline fun withTelecom(block: (TelecomManager) -> Unit): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return false
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return false
        return runCatching { block(telecom) }.isSuccess
    }
}
