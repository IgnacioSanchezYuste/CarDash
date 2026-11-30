package com.cardash.data.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.cardash.core.car.CarModeManager
import com.cardash.core.car.TripFuelMeter
import com.cardash.core.permissions.PermissionFeature
import com.cardash.domain.model.FuelType
import com.cardash.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class ObdStatus { NOT_CONFIGURED, DISCONNECTED, CONNECTING, CONNECTED, FAILED }

data class ObdState(
    val status: ObdStatus = ObdStatus.NOT_CONFIGURED,
    val rpm: Int? = null,
    val speedKmh: Int? = null,
    val coolantC: Int? = null,
    val voltage: Double? = null,
    val fuelLevelPercent: Int? = null,
    val litersPerHour: Double? = null,
    /** Litros acumulados desde que se conectó (para el consumo del viaje). */
    val litersTotal: Double = 0.0,
    val troubleCodes: List<String>? = null,
    val readingCodes: Boolean = false,
) {
    /** Consumo instantáneo en L/100 km (solo en marcha; parado no tiene sentido). */
    val litersPer100Km: Double?
        get() = litersPerHour?.let { lph -> speedKmh?.takeIf { it >= 5 }?.let { lph / it * 100 } }
}

/**
 * Adaptador OBD-II ELM327 por Bluetooth clásico (SPP). Se conecta solo al conectar el coche (o
 * a mano desde la pestaña Coche) y lee cada segundo RPM, velocidad, temperatura, batería,
 * nivel de combustible y consumo. Solo lectura: no borra averías ni cambia nada del coche.
 */
@Singleton
class ObdRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val carMode: CarModeManager,
) : TripFuelMeter {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(ObdState())
    val state: StateFlow<ObdState> = _state.asStateFlow()

    private var job: Job? = null
    private var socket: BluetoothSocket? = null
    private var started = false

    override fun litersSoFar(): Double? = _state.value.takeIf { it.status == ObdStatus.CONNECTED }?.litersTotal

    fun start() {
        if (started) return
        started = true
        carMode.fuelMeter = this
        scope.launch {
            settings.settings.collect { s ->
                if (s.obdDevice == null) {
                    disconnect()
                    _state.value = ObdState(ObdStatus.NOT_CONFIGURED)
                } else if (_state.value.status == ObdStatus.NOT_CONFIGURED) {
                    _state.value = ObdState(ObdStatus.DISCONNECTED)
                }
            }
        }
        scope.launch {
            carMode.carConnected.collect { connected -> if (connected) connect() else disconnect() }
        }
    }

    fun connect() {
        if (job?.isActive == true) return
        job = scope.launch {
            val device = settings.settings.first().obdDevice ?: return@launch
            if (!PermissionFeature.BLUETOOTH.isGranted(context)) {
                _state.value = ObdState(ObdStatus.FAILED)
                return@launch
            }
            _state.value = ObdState(ObdStatus.CONNECTING)
            val diesel = settings.settings.first().fuelType == FuelType.GASOLEO_A
            val ok = withContext(Dispatchers.IO) { open(device.address) }
            if (!ok) {
                _state.value = ObdState(ObdStatus.FAILED)
                return@launch
            }
            _state.update { it.copy(status = ObdStatus.CONNECTED) }
            poll(diesel)
        }
    }

    fun disconnect() {
        job?.cancel()
        job = null
        closeSocket()
        if (_state.value.status != ObdStatus.NOT_CONFIGURED) _state.value = ObdState(ObdStatus.DISCONNECTED)
    }

    /** Lee las averías guardadas (modo 03). */
    fun readTroubleCodes() {
        if (_state.value.status != ObdStatus.CONNECTED) return
        _state.update { it.copy(readingCodes = true) }
        pendingDtcRead = true
    }

    @Volatile private var pendingDtcRead = false

    private suspend fun poll(diesel: Boolean) {
        var lastSample = System.currentTimeMillis()
        try {
            while (scope.isActive && job?.isActive == true) {
                val reading = withContext(Dispatchers.IO) {
                    val codes = if (pendingDtcRead) ObdParser.troubleCodes(command("03")) else null
                    val rpm = ObdParser.rpm(command("010C"))
                    val speed = ObdParser.speedKmh(command("010D"))
                    val coolant = ObdParser.coolantC(command("0105"))
                    val voltage = ObdParser.voltage(command("ATRV"))
                    val fuel = ObdParser.fuelLevelPercent(command("012F"))
                    val rate = ObdParser.fuelRateLitersPerHour(command("015E"))
                        ?: ObdParser.mafGramsPerSecond(command("0110"))?.let { ObdParser.litersPerHourFromMaf(it, diesel) }
                    Reading(codes, rpm, speed, coolant, voltage, fuel, rate)
                }
                val now = System.currentTimeMillis()
                val hours = (now - lastSample) / 3_600_000.0
                lastSample = now
                _state.update { s ->
                    s.copy(
                        rpm = reading.rpm,
                        speedKmh = reading.speed,
                        coolantC = reading.coolant ?: s.coolantC,
                        voltage = reading.voltage ?: s.voltage,
                        fuelLevelPercent = reading.fuel ?: s.fuelLevelPercent,
                        litersPerHour = reading.rate,
                        litersTotal = s.litersTotal + (reading.rate ?: 0.0) * hours,
                        troubleCodes = reading.codes ?: s.troubleCodes,
                        readingCodes = if (reading.codes != null) false else s.readingCodes,
                    )
                }
                if (reading.codes != null) pendingDtcRead = false
                delay(POLL_MS)
            }
        } catch (_: IOException) {
            closeSocket()
            _state.value = ObdState(ObdStatus.FAILED)
        }
    }

    private data class Reading(
        val codes: List<String>?,
        val rpm: Int?,
        val speed: Int?,
        val coolant: Int?,
        val voltage: Double?,
        val fuel: Int?,
        val rate: Double?,
    )

    @SuppressLint("MissingPermission")
    private fun open(address: String): Boolean = runCatching {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        val device = adapter.getRemoteDevice(address)
        adapter.cancelDiscovery()
        val s = device.createRfcommSocketToServiceRecord(SPP_UUID)
        s.connect()
        socket = s
        // Inicialización estándar del ELM327: reinicio, sin eco, sin saltos de línea, protocolo automático
        listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0").forEach { command(it) }
        true
    }.getOrElse {
        closeSocket()
        false
    }

    /** Envía un comando y lee hasta el prompt '>' del ELM327 (máx. 4 s). */
    private fun command(cmd: String): String {
        val s = socket ?: throw IOException("Sin conexión")
        s.outputStream.write("$cmd\r".toByteArray())
        s.outputStream.flush()
        val input = s.inputStream
        val out = StringBuilder()
        val deadline = System.currentTimeMillis() + COMMAND_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            if (input.available() > 0) {
                val c = input.read()
                if (c < 0) throw IOException("Conexión cerrada")
                if (c.toChar() == '>') break
                out.append(c.toChar())
            } else {
                Thread.sleep(10)
            }
        }
        return out.toString()
    }

    private fun closeSocket() {
        runCatching { socket?.close() }
        socket = null
    }

    private companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        const val POLL_MS = 1_000L
        const val COMMAND_TIMEOUT_MS = 4_000L
    }
}
