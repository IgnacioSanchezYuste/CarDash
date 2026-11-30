package com.cardash.ui.car

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cardash.R
import com.cardash.core.system.ExternalAppLauncher
import com.cardash.data.obd.ObdRepository
import com.cardash.data.obd.ObdState
import com.cardash.data.obd.ObdStatus
import com.cardash.data.trips.Trip
import com.cardash.data.trips.TripRepository
import com.cardash.domain.model.CarSettings
import com.cardash.domain.model.MaintenanceItem
import com.cardash.domain.model.MaintenanceKind
import com.cardash.domain.repository.SettingsRepository
import com.cardash.ui.components.CarButton
import com.cardash.ui.components.CarCard
import com.cardash.ui.components.CarIconButton
import com.cardash.ui.driving.DrivingViewModel
import com.cardash.ui.driving.formatDistance
import com.cardash.ui.driving.formatPrice
import com.cardash.ui.driving.label
import com.cardash.ui.settings.SettingRow
import com.cardash.ui.theme.CarColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class CarViewModel @Inject constructor(
    private val obd: ObdRepository,
    private val trips: TripRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val obdState: StateFlow<ObdState> = obd.state
    val tripList: StateFlow<List<Trip>> = trips.trips.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val carSettings: StateFlow<CarSettings> = settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CarSettings())

    fun connectObd() = obd.connect()
    fun disconnectObd() = obd.disconnect()
    fun readCodes() = obd.readTroubleCodes()

    fun clearTrips() {
        viewModelScope.launch { trips.clear() }
    }

    fun setMaintenance(kind: MaintenanceKind, date: LocalDate?, km: Int?) {
        viewModelScope.launch {
            settings.update { s ->
                val others = s.maintenance.filterNot { it.kind == kind }
                s.copy(maintenance = if (date == null && km == null) others else others + MaintenanceItem(kind, date, km))
            }
        }
    }

    fun setOdometer(km: Int?) {
        viewModelScope.launch { settings.update { it.copy(odometerKm = km) } }
    }
}

// ---------- Estado (OBD-II) ----------

@Composable
fun ObdSection(viewModel: CarViewModel = hiltViewModel()) {
    val locale = LocalConfiguration.current.locales[0]
    val s by viewModel.obdState.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    when (s.status) {
                        ObdStatus.NOT_CONFIGURED -> R.string.obd_not_configured
                        ObdStatus.DISCONNECTED -> R.string.obd_disconnected
                        ObdStatus.CONNECTING -> R.string.obd_connecting
                        ObdStatus.CONNECTED -> R.string.obd_connected
                        ObdStatus.FAILED -> R.string.obd_failed
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            when (s.status) {
                ObdStatus.CONNECTED -> {
                    CarButton(Icons.Filled.ReportProblem, stringResource(R.string.obd_read_codes), viewModel::readCodes)
                    Spacer(Modifier.width(8.dp))
                    CarIconButton(Icons.Filled.BluetoothDisabled, stringResource(R.string.obd_disconnect), viewModel::disconnectObd, size = 64.dp)
                }
                ObdStatus.DISCONNECTED, ObdStatus.FAILED ->
                    CarButton(Icons.Filled.BluetoothConnected, stringResource(R.string.obd_connect), viewModel::connectObd, emphasized = true)
                else -> Unit
            }
        }
        Spacer(Modifier.height(8.dp))
        if (s.status != ObdStatus.CONNECTED) return@Column
        val gauges = listOf(
            stringResource(R.string.obd_rpm) to s.rpm?.toString(),
            stringResource(R.string.obd_speed) to s.speedKmh?.let { "$it km/h" },
            stringResource(R.string.obd_coolant) to s.coolantC?.let { "$it °C" },
            stringResource(R.string.obd_battery) to s.voltage?.let { String.format(locale, "%.1f V", it) },
            stringResource(R.string.obd_fuel_level) to s.fuelLevelPercent?.let { "$it %" },
            stringResource(R.string.obd_consumption) to (s.litersPer100Km?.let { String.format(locale, "%.1f L/100", it) }
                ?: s.litersPerHour?.let { String.format(locale, "%.1f L/h", it) }),
        )
        s.troubleCodes?.let { codes ->
            val systems = mapOf(
                'P' to stringResource(R.string.dtc_powertrain),
                'C' to stringResource(R.string.dtc_chassis),
                'B' to stringResource(R.string.dtc_body),
                'U' to stringResource(R.string.dtc_network),
            )
            CarCard(Modifier.fillMaxWidth(), color = if (codes.isEmpty()) CarColors.Surface else CarColors.Warning) {
                Text(
                    if (codes.isEmpty()) stringResource(R.string.obd_no_codes)
                    else stringResource(R.string.obd_codes, codes.joinToString(", ") { "$it (${systems[it.first()].orEmpty()})" }),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(gauges) { (label, value) ->
                CarCard(Modifier.heightIn(min = 96.dp)) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = CarColors.OnSurfaceMuted)
                    Text(value ?: "—", fontSize = 30.sp, style = MaterialTheme.typography.headlineMedium)
                }
            }
        }
    }
}

// ---------- Mantenimiento ----------

@Composable
fun MaintenanceSection(viewModel: CarViewModel = hiltViewModel()) {
    val s by viewModel.carSettings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<MaintenanceKind?>(null) }
    var editingOdometer by remember { mutableStateOf(false) }
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingRow(
            stringResource(R.string.maint_odometer),
            s.odometerKm?.let { stringResource(R.string.maint_odometer_value, it) } ?: stringResource(R.string.maint_odometer_none),
            onClick = { editingOdometer = true },
        )
        MaintenanceKind.entries.forEach { kind ->
            val item = s.maintenance.firstOrNull { it.kind == kind }
            val detail = listOfNotNull(
                item?.dueDate?.format(dateFormat),
                item?.dueKm?.let { stringResource(R.string.maint_odometer_value, it) },
            ).joinToString(" · ").ifBlank { stringResource(R.string.maint_not_set) }
            SettingRow(stringResource(kind.label()), detail, onClick = { editing = kind })
        }
        Text(stringResource(R.string.maint_hint), style = MaterialTheme.typography.bodyMedium, color = CarColors.OnSurfaceMuted, modifier = Modifier.padding(vertical = 8.dp))
    }

    editing?.let { kind ->
        MaintenanceDialog(
            kind = kind,
            current = s.maintenance.firstOrNull { it.kind == kind },
            onSave = { date, km ->
                viewModel.setMaintenance(kind, date, km)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
    if (editingOdometer) {
        NumberDialog(
            title = stringResource(R.string.maint_odometer),
            initial = s.odometerKm,
            onSave = {
                viewModel.setOdometer(it)
                editingOdometer = false
            },
            onDismiss = { editingOdometer = false },
        )
    }
}

@Composable
private fun MaintenanceDialog(kind: MaintenanceKind, current: MaintenanceItem?, onSave: (LocalDate?, Int?) -> Unit, onDismiss: () -> Unit) {
    var date by remember { mutableStateOf(current?.dueDate) }
    var kmText by remember { mutableStateOf(current?.dueKm?.toString().orEmpty()) }
    var pickingDate by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(kind.label())) },
        text = {
            Column {
                SettingRow(
                    stringResource(R.string.maint_due_date),
                    date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) ?: stringResource(R.string.maint_not_set),
                    onClick = { pickingDate = true },
                )
                OutlinedTextField(
                    value = kmText,
                    onValueChange = { kmText = it.filter(Char::isDigit).take(7) },
                    label = { Text(stringResource(R.string.maint_due_km)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(date, kmText.toIntOrNull()) }) { Text(stringResource(R.string.save)) } },
        dismissButton = {
            Row {
                TextButton(onClick = { onSave(null, null) }) { Text(stringResource(R.string.maint_clear)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
    if (pickingDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickingDate = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun NumberDialog(title: String, initial: Int?, onSave: (Int?) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial?.toString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(7) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                suffix = { Text("km") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text.toIntOrNull()) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---------- Viajes ----------

@Composable
fun TripsSection(viewModel: CarViewModel = hiltViewModel()) {
    val locale = LocalConfiguration.current.locales[0]
    val trips by viewModel.tripList.collectAsStateWithLifecycle()
    if (trips.isEmpty()) {
        Text(
            stringResource(R.string.trips_empty),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(24.dp),
        )
        return
    }
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale) }
    val monthStart = remember { LocalDate.now().withDayOfMonth(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val monthKm = trips.filter { it.startMillis >= monthStart }.sumOf { it.distanceMeters } / 1000
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.trips_month, String.format(locale, "%.0f", monthKm)),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                CarIconButton(Icons.Filled.DeleteSweep, stringResource(R.string.trips_clear), viewModel::clearTrips, size = 64.dp)
            }
        }
        items(trips, key = { it.startMillis }) { trip ->
            val minutes = trip.durationMillis / 60_000
            val details = listOfNotNull(
                formatDistance(trip.distanceMeters),
                stringResource(R.string.trips_duration, minutes / 60, minutes % 60),
                String.format(locale, "%.0f km/h", trip.averageSpeedKmh),
                trip.litersPer100Km?.let { String.format(locale, "%.1f L/100 km", it) },
            ).joinToString(" · ")
            SettingRow(dateFormat.format(Date(trip.startMillis)), details)
        }
    }
}

// ---------- Gasolineras ----------

@Composable
fun FuelSection(driving: DrivingViewModel = hiltViewModel()) {
    val d by driving.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.fuel_nearby), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            CarIconButton(Icons.Filled.Refresh, stringResource(R.string.retry), driving::refreshFuel, size = 64.dp)
        }
        when {
            !d.locationGranted -> Text(stringResource(R.string.fuel_needs_location), style = MaterialTheme.typography.bodyLarge)
            d.fuel.isEmpty() -> Text(
                stringResource(if (d.fuelLoaded) R.string.fuel_none else R.string.spotify_loading),
                style = MaterialTheme.typography.bodyLarge,
            )
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(d.fuel, key = { "${it.station.latitude},${it.station.longitude}" }) { offer ->
                    SettingRow(
                        "${formatPrice(offer.price)} · ${offer.station.brand.ifBlank { offer.station.town }}",
                        "${formatDistance(offer.distanceKm * 1000)} · ${offer.station.address}, ${offer.station.town}",
                    ) {
                        CarIconButton(Icons.Filled.Navigation, stringResource(R.string.event_go), {
                            activity?.let { ExternalAppLauncher.navigateTo(it, "${offer.station.latitude},${offer.station.longitude}") }
                        }, size = 64.dp)
                    }
                }
            }
        }
    }
}
