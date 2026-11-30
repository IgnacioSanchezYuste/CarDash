package com.cardash.ui.car

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cardash.R
import com.cardash.ui.settings.SettingsScreen
import com.cardash.ui.theme.CarColors

enum class CarSection(val icon: ImageVector, val label: Int) {
    STATUS(Icons.Filled.Speed, R.string.car_status),
    MAINTENANCE(Icons.Filled.Build, R.string.car_maintenance),
    TRIPS(Icons.Filled.Route, R.string.car_trips),
    FUEL(Icons.Filled.LocalGasStation, R.string.car_fuel),
    SETTINGS(Icons.Filled.Settings, R.string.car_settings),
}

/** Pestaña Coche: estado (OBD-II), mantenimiento, viajes, gasolineras y ajustes de CarDash. */
@Composable
fun CarScreen(modifier: Modifier = Modifier) {
    var section by rememberSaveable { mutableStateOf(CarSection.STATUS) }
    Column(modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CarSection.entries.forEach { s ->
                val selected = s == section
                Surface(
                    onClick = { section = s },
                    modifier = Modifier.weight(1f).height(64.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) CarColors.SurfaceHigh else CarColors.Surface,
                    contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(s.icon, contentDescription = null, modifier = Modifier.size(24.dp))
                        Text(stringResource(s.label), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (section) {
                CarSection.STATUS -> ObdSection()
                CarSection.MAINTENANCE -> MaintenanceSection()
                CarSection.TRIPS -> TripsSection()
                CarSection.FUEL -> FuelSection()
                CarSection.SETTINGS -> SettingsScreen()
            }
        }
    }
}
