package com.cardash.ui.driving

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Dehaze
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardash.R
import com.cardash.core.system.ExternalAppLauncher
import com.cardash.data.driving.FuelOffer
import com.cardash.data.driving.UpcomingEvent
import com.cardash.data.driving.Weather
import com.cardash.data.driving.WeatherKind
import com.cardash.domain.model.MaintenanceKind
import com.cardash.ui.components.CarCard
import com.cardash.ui.components.CarIconButton
import com.cardash.ui.theme.CarColors
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Velocímetro (GPS) con la señal de límite de la vía; en rojo si lo superas. */
@Composable
fun SpeedCard(state: DrivingUiState, modifier: Modifier = Modifier) {
    val speed = state.speedKmh ?: return
    CarCard(
        modifier = modifier,
        color = if (state.overLimit) CarColors.Danger else CarColors.Surface,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$speed", fontSize = 44.sp, fontWeight = FontWeight.Bold, lineHeight = 46.sp)
            Spacer(Modifier.width(6.dp))
            Text("km/h", style = MaterialTheme.typography.bodyMedium, color = CarColors.OnSurfaceMuted)
            Spacer(Modifier.weight(1f))
            state.limitKmh?.let { LimitSign(it) }
        }
    }
}

@Composable
private fun LimitSign(limit: Int) {
    // Como la señal real: círculo con borde rojo y el número dentro
    Box(
        Modifier.size(60.dp).border(6.dp, androidx.compose.ui.graphics.Color(0xFFD32F2F), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("$limit", fontSize = if (limit >= 100) 18.sp else 22.sp, fontWeight = FontWeight.Bold)
    }
}

/** Tarjeta de una línea con icono, texto y acciones a la derecha. */
@Composable
private fun InfoCard(
    icon: ImageVector,
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
) {
    CarCard(modifier = modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = CarColors.Accent, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!body.isNullOrBlank()) {
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = CarColors.OnSurfaceMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { actions() }
        }
    }
}

@Composable
fun ParkingCard(info: ParkingInfo, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val activity = LocalActivity.current
    val time = DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(Date(info.spot.savedAtMillis))
    val distance = info.distanceMeters?.let { formatDistance(it) }
    InfoCard(
        icon = Icons.Filled.DirectionsCar,
        title = stringResource(R.string.parking_title),
        body = listOfNotNull(distance?.let { stringResource(R.string.parking_distance, it) }, stringResource(R.string.parking_since, time)).joinToString(" · "),
        modifier = modifier,
    ) {
        CarIconButton(Icons.AutoMirrored.Filled.DirectionsWalk, stringResource(R.string.parking_walk), {
            activity?.let { ExternalAppLauncher.navigateTo(it, "${info.spot.latitude},${info.spot.longitude}", walking = true) }
        }, size = 64.dp, emphasized = true)
        CarIconButton(Icons.Filled.Close, stringResource(R.string.dismiss), onDismiss, size = 64.dp)
    }
}

@Composable
fun EventCard(event: UpcomingEvent, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val activity = LocalActivity.current
    val time = DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(Date(event.beginMillis))
    InfoCard(Icons.Filled.Event, "$time · ${event.title}", event.location, modifier) {
        CarIconButton(Icons.Filled.Navigation, stringResource(R.string.event_go), {
            activity?.let { ExternalAppLauncher.navigateTo(it, event.location) }
        }, size = 64.dp, emphasized = true)
    }
}

@Composable
fun FuelCard(offer: FuelOffer, modifier: Modifier = Modifier) {
    val activity = LocalActivity.current
    InfoCard(
        Icons.Filled.LocalGasStation,
        stringResource(R.string.fuel_cheapest, formatPrice(offer.price), offer.station.brand.ifBlank { offer.station.town }),
        "${formatDistance(offer.distanceKm * 1000)} · ${offer.station.address}",
        modifier,
    ) {
        CarIconButton(Icons.Filled.Navigation, stringResource(R.string.event_go), {
            activity?.let { ExternalAppLauncher.navigateTo(it, "${offer.station.latitude},${offer.station.longitude}") }
        }, size = 64.dp)
    }
}

@Composable
fun MaintenanceCard(due: MaintenanceDue, modifier: Modifier = Modifier) {
    val name = stringResource(due.item.kind.label())
    val whenText = when {
        due.daysLeft != null && due.daysLeft < 0 -> stringResource(R.string.maint_overdue)
        due.daysLeft != null -> pluralStringResource(R.plurals.maint_in_days, due.daysLeft.toInt(), due.daysLeft.toInt())
        due.kmLeft != null && due.kmLeft < 0 -> stringResource(R.string.maint_overdue)
        due.kmLeft != null -> stringResource(R.string.maint_in_km, due.kmLeft)
        else -> null
    }
    InfoCard(Icons.Filled.Build, name, whenText, modifier) {}
}

/** Temperatura e icono del tiempo, compacto (barra lateral). */
@Composable
fun WeatherChip(weather: Weather) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(weather.icon(), contentDescription = null, modifier = Modifier.size(16.dp), tint = CarColors.OnSurfaceMuted)
        Spacer(Modifier.width(2.dp))
        Text("${weather.temperatureC}°", style = MaterialTheme.typography.labelMedium, color = CarColors.OnSurfaceMuted)
    }
}

private fun Weather.icon(): ImageVector = when (kind) {
    WeatherKind.CLEAR -> if (isDay) Icons.Filled.WbSunny else Icons.Filled.NightsStay
    WeatherKind.CLOUDY -> Icons.Filled.Cloud
    WeatherKind.FOG -> Icons.Filled.Dehaze
    WeatherKind.RAIN -> Icons.Filled.WaterDrop
    WeatherKind.SNOW -> Icons.Filled.AcUnit
    WeatherKind.STORM -> Icons.Filled.Thunderstorm
}

fun MaintenanceKind.label(): Int = when (this) {
    MaintenanceKind.ITV -> R.string.maint_itv
    MaintenanceKind.INSURANCE -> R.string.maint_insurance
    MaintenanceKind.OIL -> R.string.maint_oil
    MaintenanceKind.SERVICE -> R.string.maint_service
    MaintenanceKind.TIRES -> R.string.maint_tires
}

fun formatDistance(meters: Double): String =
    if (meters < 1_000) "${(Math.round(meters / 10) * 10)} m" else String.format(Locale.getDefault(), "%.1f km", meters / 1000)

fun formatPrice(price: Double): String = String.format(Locale.getDefault(), "%.3f €", price)
