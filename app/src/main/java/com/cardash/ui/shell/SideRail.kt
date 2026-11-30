package com.cardash.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardash.R
import com.cardash.ui.header.HeaderUiState
import com.cardash.ui.header.HeaderViewModel
import com.cardash.ui.driving.DrivingViewModel
import com.cardash.ui.driving.WeatherChip
import com.cardash.ui.theme.CarColors

val SideRailWidth = 92.dp

/**
 * Barra lateral al estilo Android Auto: en horizontal la altura es lo que escasea, así que la
 * navegación y el estado (hora, batería) van en una columna y el contenido usa todo el alto.
 * Cada botón mide 64dp de alto.
 */
@Composable
fun SideRail(
    selectedTab: Tab,
    onSelectTab: (Tab) -> Unit,
    actions: ShellActions,
    showStatus: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(modifier.fillMaxHeight(), color = CarColors.Surface) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                .width(SideRailWidth)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // En pantalla dividida Android muestra su barra de estado: no se repite aquí
            if (showStatus) RailStatus()
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                RailItem(Icons.Filled.Home, stringResource(R.string.tab_home), selectedTab == Tab.HOME) { onSelectTab(Tab.HOME) }
                RailItem(Icons.Filled.MusicNote, stringResource(R.string.tab_music), selectedTab == Tab.MUSIC) { onSelectTab(Tab.MUSIC) }
                RailItem(Icons.Filled.Phone, stringResource(R.string.tab_phone), selectedTab == Tab.PHONE) { onSelectTab(Tab.PHONE) }
                RailItem(Icons.Filled.DirectionsCar, stringResource(R.string.tab_car), selectedTab == Tab.CAR) { onSelectTab(Tab.CAR) }
                RailItem(Icons.Filled.Mic, stringResource(R.string.tab_assistant), selected = false, onClick = actions.openAssistant)
            }
        }
    }
}

@Composable
private fun ColumnScope.RailItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(64.dp),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) CarColors.SurfaceHigh else CarColors.Surface,
        contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RailStatus(viewModel: HeaderViewModel = hiltViewModel(), driving: DrivingViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d by driving.state.collectAsStateWithLifecycle()
    RailStatusContent(state)
    d.weather?.let { WeatherChip(it) }
}

@Composable
fun RailStatusContent(state: HeaderUiState) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(state.time, fontSize = 22.sp, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        val percent = state.batteryPercent
        val low = percent != null && percent <= 15 && !state.isCharging
        val tint = if (low) CarColors.Error else CarColors.OnSurfaceMuted
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when {
                    state.isCharging -> Icons.Filled.BatteryChargingFull
                    low -> Icons.Filled.BatteryAlert
                    else -> Icons.Filled.BatteryStd
                },
                contentDescription = stringResource(if (state.isCharging) R.string.battery_charging else R.string.battery_unknown),
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            if (percent != null) {
                Spacer(Modifier.width(2.dp))
                Text(stringResource(R.string.battery_percent, percent), style = MaterialTheme.typography.labelMedium, color = tint)
            }
        }
    }
}
