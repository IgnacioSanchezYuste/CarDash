package com.cardash.ui.driving

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardash.core.car.CarModeManager
import com.cardash.core.location.LocationFix
import com.cardash.core.location.LocationRepository
import com.cardash.data.driving.CalendarRepository
import com.cardash.data.driving.FuelOffer
import com.cardash.data.driving.FuelRepository
import com.cardash.data.driving.SpeedLimitRepository
import com.cardash.data.driving.UpcomingEvent
import com.cardash.data.driving.Weather
import com.cardash.data.driving.WeatherRepository
import com.cardash.domain.model.CarSettings
import com.cardash.domain.model.MaintenanceItem
import com.cardash.domain.model.ParkingSpot
import com.cardash.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class ParkingInfo(val spot: ParkingSpot, val distanceMeters: Double?)

data class MaintenanceDue(val item: MaintenanceItem, val daysLeft: Long?, val kmLeft: Int?)

data class DrivingUiState(
    val locationGranted: Boolean = false,
    val speedKmh: Int? = null,
    val limitKmh: Int? = null,
    val weather: Weather? = null,
    val parking: ParkingInfo? = null,
    val event: UpcomingEvent? = null,
    val fuel: List<FuelOffer> = emptyList(),
    val fuelLoaded: Boolean = false,
    val maintenanceDue: List<MaintenanceDue> = emptyList(),
    val settings: CarSettings = CarSettings(),
) {
    /** Por encima del límite (con 3 km/h de margen por el error del GPS). */
    val overLimit: Boolean get() = speedKmh != null && limitKmh != null && speedKmh > limitKmh + 3
}

/**
 * Datos de conducción para Inicio, la barra lateral y la pestaña Coche: velocidad y límite, tiempo,
 * dónde aparcaste, próximo evento, gasolineras y mantenimiento pendiente. Las consultas de red se
 * hacen solo cuando cambia algo relevante (posición, hora) para no gastar datos.
 */
@HiltViewModel
class DrivingViewModel @Inject constructor(
    private val location: LocationRepository,
    private val settings: SettingsRepository,
    private val carMode: CarModeManager,
    private val speedLimits: SpeedLimitRepository,
    private val weatherRepo: WeatherRepository,
    private val fuelRepo: FuelRepository,
    private val calendar: CalendarRepository,
) : ViewModel() {

    private val remote = MutableStateFlow(RemoteData())

    private data class RemoteData(
        val limit: Int? = null,
        val weather: Weather? = null,
        val event: UpcomingEvent? = null,
        val fuel: List<FuelOffer> = emptyList(),
        val fuelLoaded: Boolean = false,
    )

    val state: StateFlow<DrivingUiState> = combine(location.fix, settings.settings, carMode.carConnected, remote) { fix, s, carConnected, r ->
        DrivingUiState(
            locationGranted = location.hasPermission(),
            speedKmh = fix?.speedKmh?.let { Math.round(it) }?.takeIf { fix.isFresh() },
            limitKmh = r.limit.takeIf { s.speedLimits },
            weather = r.weather,
            // Con el coche conectado no tiene sentido "ir andando al coche"
            parking = s.parking?.takeIf { !carConnected }?.let { spot ->
                ParkingInfo(spot, fix?.let { LocationRepository.distanceMeters(it.latitude, it.longitude, spot.latitude, spot.longitude) })
            },
            event = r.event,
            fuel = r.fuel,
            fuelLoaded = r.fuelLoaded,
            maintenanceDue = maintenanceDue(s),
            settings = s,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DrivingUiState())

    private var limitQueryAt: LocationFix? = null
    private var limitQueryRunning = false
    private var weatherAt: LocationFix? = null
    private var weatherTime = 0L
    private var fuelAt: LocationFix? = null
    private var fuelTime = 0L
    private var fuelType = CarSettings().fuelType

    init {
        viewModelScope.launch { location.fix.collect { fix -> if (fix != null) onFix(fix) } }
        viewModelScope.launch {
            while (true) {
                remote.update { it.copy(event = calendar.nextEventWithLocation()) }
                delay(CALENDAR_REFRESH_MS)
            }
        }
        viewModelScope.launch {
            settings.settings.collect { s ->
                if (s.fuelType != fuelType) {
                    fuelType = s.fuelType
                    fuelAt = null
                    location.fix.value?.let { refreshFuel(it, force = true) }
                }
            }
        }
    }

    fun clearParking() {
        viewModelScope.launch { settings.update { it.copy(parking = null) } }
    }

    fun refreshFuel() {
        location.fix.value?.let { refreshFuel(it, force = true) }
    }

    private suspend fun onFix(fix: LocationFix) {
        val s = settings.settings.first()
        if (s.speedLimits) refreshLimit(fix)
        if (weatherAt.movedMoreThan(fix, 5_000.0) || System.currentTimeMillis() - weatherTime > WEATHER_REFRESH_MS) {
            weatherAt = fix
            weatherTime = System.currentTimeMillis()
            viewModelScope.launch {
                weatherRepo.current(fix.latitude, fix.longitude)?.let { w -> remote.update { it.copy(weather = w) } }
            }
        }
        refreshFuel(fix, force = false)
    }

    private fun refreshLimit(fix: LocationFix) {
        val last = limitQueryAt
        // Si nos alejamos mucho del último punto consultado, el límite ya no vale
        if (last != null && last.movedMoreThan(fix, 600.0)) remote.update { it.copy(limit = null) }
        if (limitQueryRunning) return
        val due = last == null || last.movedMoreThan(fix, 120.0) ||
            (fix.timeMillis - last.timeMillis > 45_000 && last.movedMoreThan(fix, 25.0))
        if (!due) return
        limitQueryRunning = true
        limitQueryAt = fix
        viewModelScope.launch {
            try {
                val limit = speedLimits.limitAt(fix.latitude, fix.longitude)
                remote.update { it.copy(limit = limit) }
            } finally {
                limitQueryRunning = false
            }
        }
    }

    private fun refreshFuel(fix: LocationFix, force: Boolean) {
        val due = force || fuelAt.movedMoreThan(fix, 3_000.0) || System.currentTimeMillis() - fuelTime > FUEL_REFRESH_MS
        if (!due) return
        fuelAt = fix
        fuelTime = System.currentTimeMillis()
        viewModelScope.launch {
            val stations = fuelRepo.stationsNear(fix.latitude, fix.longitude)
            val offers = FuelRepository.cheapestNear(stations, fix.latitude, fix.longitude, fuelType)
            remote.update { it.copy(fuel = offers, fuelLoaded = true) }
        }
    }

    private fun LocationFix?.movedMoreThan(other: LocationFix, meters: Double): Boolean =
        this == null || LocationRepository.distanceMeters(latitude, longitude, other.latitude, other.longitude) > meters

    private fun LocationFix.isFresh() = System.currentTimeMillis() - timeMillis < 10_000

    companion object {
        private const val CALENDAR_REFRESH_MS = 5 * 60_000L
        private const val WEATHER_REFRESH_MS = 30 * 60_000L
        private const val FUEL_REFRESH_MS = 60 * 60_000L

        /** Avisa con 30 días o 1.000 km de antelación. */
        fun maintenanceDue(s: CarSettings, today: LocalDate = LocalDate.now()): List<MaintenanceDue> =
            s.maintenance.mapNotNull { item ->
                val days = item.dueDate?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it) }
                val km = if (item.dueKm != null && s.odometerKm != null) item.dueKm - s.odometerKm else null
                if ((days != null && days <= 30) || (km != null && km <= 1_000)) MaintenanceDue(item, days, km) else null
            }.sortedBy { it.daysLeft ?: Long.MAX_VALUE }
    }
}
