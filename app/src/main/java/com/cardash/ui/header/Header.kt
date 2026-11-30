package com.cardash.ui.header

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardash.R
import com.cardash.ui.theme.CarColors

@Composable
fun Header(modifier: Modifier = Modifier, viewModel: HeaderViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HeaderContent(state, modifier)
}

@Composable
fun HeaderContent(state: HeaderUiState, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(state.time, fontSize = 30.sp, style = MaterialTheme.typography.headlineMedium)
        Text(state.date, style = MaterialTheme.typography.bodyMedium, color = CarColors.OnSurfaceMuted, maxLines = 1)
        Spacer(Modifier.weight(1f))
        BatteryIndicator(state.batteryPercent, state.isCharging)
    }
}

@Composable
private fun BatteryIndicator(percent: Int?, charging: Boolean) {
    val low = percent != null && percent <= 15 && !charging
    val icon = when {
        charging -> Icons.Filled.BatteryChargingFull
        low -> Icons.Filled.BatteryAlert
        else -> Icons.Filled.BatteryStd
    }
    val tint = if (low) CarColors.Error else MaterialTheme.colorScheme.onSurface
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = if (charging) stringResource(R.string.battery_charging) else stringResource(R.string.battery_unknown),
            tint = tint,
            modifier = Modifier.size(28.dp),
        )
        if (percent != null) {
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.battery_percent, percent), style = MaterialTheme.typography.titleMedium, color = tint)
        }
    }
}
