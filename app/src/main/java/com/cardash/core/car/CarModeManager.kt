package com.cardash.core.car

import android.Manifest
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.cardash.MainActivity
import com.cardash.core.location.LocationFix
import com.cardash.core.location.LocationRepository
import com.cardash.data.trips.Trip
import com.cardash.data.trips.TripRepository
import com.cardash.domain.model.CarSettings
import com.cardash.domain.model.ParkingSpot
import com.cardash.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Proveedor opcional de litros consumidos (OBD-II) para el diario de viajes. */
fun interface TripFuelMeter {
    /** Litros acumulados desde que se conectó el adaptador, o null si no hay datos. */
    fun litersSoFar(): Double?
}

/**
 * "Modo coche": reacciona a la conexión del Bluetooth del coche elegido en Ajustes.
 *
 *  - al conectar: abre CarDash (y Maps al lado), activa No molestar si se pidió y empieza un viaje;
 *  - al desconectar: guarda dónde has aparcado, cierra el viaje (y suma los km al cuentakilómetros),
 *    restaura No molestar y pide a la Activity que se cierre.
 *
 * Abrir una Activity desde segundo plano solo está permitido porque el coche se asocia con
 * CompanionDeviceManager; si no hay asociación se muestra una notificación para abrirla.
 */
@Singleton
class CarModeManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val location: LocationRepository,
    private val trips: TripRepository,
    private val notifications: CarNotifications,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _carConnected = MutableStateFlow(false)
    val carConnected: StateFlow<Boolean> = _carConnected.asStateFlow()

    private val _appVisible = MutableStateFlow(false)

    /** Conduciendo: coche conectado o CarDash en pantalla. Activa lectura de mensajes y respuesta automática. */
    val drivingActive: StateFlow<Boolean> = combine(_carConnected, _appVisible) { car, visible -> car || visible }
        .stateIn(scope, SharingStarted.Eagerly, false)

    private val _closeRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** La Activity debe cerrarse (el coche se ha desconectado). */
    val closeRequests: SharedFlow<Unit> = _closeRequests.asSharedFlow()

    /** Medidor de combustible del OBD (lo registra el repositorio OBD si existe). */
    var fuelMeter: TripFuelMeter? = null

    private var previousInterruptionFilter: Int? = null
    private var tripJob: Job? = null
    private var tripStart = 0L
    private var tripFuelStart: Double? = null
    private var tripDistance = 0.0
    private var tripMaxSpeed = 0f
    private var lastFix: LocationFix? = null

    fun onAppVisible(visible: Boolean) {
        _appVisible.value = visible
    }

    fun onAclConnected(address: String) {
        scope.launch {
            val s = settings.settings.first()
            if (!s.car.matches(address) || _carConnected.value) return@launch
            connected(s, launchUi = true)
        }
    }

    fun onAclDisconnected(address: String) {
        scope.launch {
            val s = settings.settings.first()
            if (!s.car.matches(address) || !_carConnected.value) return@launch
            disconnected(s)
        }
    }

    /**
     * Al arrancar la app: ¿el coche ya está conectado? (CarDash pudo abrirse a mano con el
     * Bluetooth ya enlazado). Consulta los perfiles de audio y manos libres.
     */
    fun refresh() {
        if (!hasBluetoothPermission()) return
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        scope.launch {
            val car = settings.settings.first().car ?: return@launch
            for (profile in listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)) {
                queryProfile(adapter, profile, car.address)
            }
        }
    }

    private fun queryProfile(adapter: BluetoothAdapter, profile: Int, carAddress: String) {
        runCatching {
            adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                    val connected = runCatching { proxy.connectedDevices.any { it.address.equals(carAddress, true) } }.getOrDefault(false)
                    adapter.closeProfileProxy(p, proxy)
                    if (connected && !_carConnected.value) {
                        scope.launch { connected(settings.settings.first(), launchUi = false) }
                    }
                }

                override fun onServiceDisconnected(p: Int) = Unit
            }, profile)
        }
    }

    private suspend fun connected(s: CarSettings, launchUi: Boolean) {
        _carConnected.value = true
        // Si el coche vuelve, la ubicación de aparcamiento ya no sirve
        if (s.parking != null) settings.update { it.copy(parking = null) }
        if (s.dndWhileDriving) enableDnd()
        startTrip()
        if (launchUi && s.autoLaunch) launchCarDash()
    }

    private suspend fun disconnected(s: CarSettings) {
        _carConnected.value = false
        val fix = lastFix ?: location.lastKnown()
        val trip = finishTrip()
        settings.update { current ->
            current.copy(
                parking = fix?.let { ParkingSpot(it.latitude, it.longitude, System.currentTimeMillis()) } ?: current.parking,
                odometerKm = current.odometerKm?.let { km -> km + ((trip?.distanceMeters ?: 0.0) / 1000).toInt() },
            )
        }
        restoreDnd()
        notifications.cancelCarConnected()
        if (s.closeOnDisconnect) _closeRequests.tryEmit(Unit)
    }

    private fun launchCarDash() {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            .putExtra(MainActivity.EXTRA_FROM_CAR, true)
        val started = runCatching { context.startActivity(intent) }.isSuccess
        // Sin asociación de CompanionDeviceManager el sistema bloquea el arranque en silencio:
        // la notificación permite abrirla con un toque
        if (!started || !CompanionAssociation.hasAssociation(context)) notifications.showCarConnected(intent)
    }

    private fun startTrip() {
        tripStart = System.currentTimeMillis()
        tripDistance = 0.0
        tripMaxSpeed = 0f
        tripFuelStart = fuelMeter?.litersSoFar()
        lastFix = null
        tripJob?.cancel()
        tripJob = scope.launch {
            location.fix.collect { fix ->
                if (fix == null || fix.accuracyMeters > MAX_ACCURACY_M) return@collect
                val previous = lastFix
                if (previous != null) {
                    val d = LocationRepository.distanceMeters(previous.latitude, previous.longitude, fix.latitude, fix.longitude)
                    val seconds = (fix.timeMillis - previous.timeMillis) / 1000.0
                    // Saltos imposibles (> 250 km/h) son errores del GPS
                    if (seconds > 0 && d / seconds < MAX_SPEED_MS) tripDistance += d
                }
                fix.speedKmh?.let { if (it > tripMaxSpeed) tripMaxSpeed = it }
                lastFix = fix
            }
        }
    }

    private suspend fun finishTrip(): Trip? {
        tripJob?.cancel()
        tripJob = null
        if (tripStart == 0L) return null
        val fuel = fuelMeter?.litersSoFar()?.let { end -> tripFuelStart?.let { (end - it).coerceAtLeast(0.0) } }
        val trip = Trip(tripStart, System.currentTimeMillis(), tripDistance, tripMaxSpeed, fuel)
        tripStart = 0L
        // Los viajes de menos de 1 minuto (arrancar y apagar) no se guardan
        if (trip.durationMillis >= MIN_TRIP_MS) trips.add(trip)
        return trip
    }

    private fun enableDnd() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (!nm.isNotificationPolicyAccessGranted) return
        previousInterruptionFilter = nm.currentInterruptionFilter
        runCatching { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY) }
    }

    private fun restoreDnd() {
        val previous = previousInterruptionFilter ?: return
        previousInterruptionFilter = null
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.isNotificationPolicyAccessGranted) runCatching { nm.setInterruptionFilter(previous) }
    }

    private fun hasBluetoothPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun com.cardash.domain.model.BtDevice?.matches(address: String) =
        this != null && this.address.equals(address, ignoreCase = true)

    private companion object {
        const val MAX_ACCURACY_M = 50f
        const val MAX_SPEED_MS = 70.0
        const val MIN_TRIP_MS = 60_000L
    }
}
