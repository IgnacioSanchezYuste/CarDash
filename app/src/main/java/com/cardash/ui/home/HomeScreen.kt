package com.cardash.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardash.R
import com.cardash.ui.components.CarButton
import com.cardash.ui.components.CarCard
import com.cardash.ui.driving.DrivingUiState
import com.cardash.ui.driving.DrivingViewModel
import com.cardash.ui.driving.EventCard
import com.cardash.ui.driving.FuelCard
import com.cardash.ui.driving.MaintenanceCard
import com.cardash.ui.driving.ParkingCard
import com.cardash.ui.driving.SpeedCard
import com.cardash.ui.media.MediaCard
import com.cardash.ui.media.PinnedPlaylistsRow
import com.cardash.ui.navigation.NextTurnCard
import com.cardash.ui.navigation.NextTurnUiState
import com.cardash.ui.navigation.ShareEtaButton
import com.cardash.ui.navigation.rememberNextTurnState
import com.cardash.ui.theme.CarColors

/** Ancho a partir del cual la app no está "de lado" junto a Maps y caben dos columnas. */
val WideLayoutMinWidth = 600.dp

/**
 * Inicio. Izquierda: lo del camino (próximo giro, velocidad y tarjetas según el momento:
 * dónde aparcaste, próximo evento, mantenimiento, gasolinera más barata). Derecha: la música.
 * En pantalla dividida (panel estrecho) todo va en una columna.
 */
@Composable
fun HomeScreen(
    isInMultiWindow: Boolean,
    onOpenMaps: () -> Unit,
    onGrantAccess: () -> Unit,
    modifier: Modifier = Modifier,
    driving: DrivingViewModel = hiltViewModel(),
) {
    val nextTurn = rememberNextTurnState()
    val d by driving.state.collectAsStateWithLifecycle()
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth < WideLayoutMinWidth) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RoadSection(nextTurn, d, compact = true, onClearParking = driving::clearParking)
                MediaCard(onGrantAccess = onGrantAccess, mini = nextTurn is NextTurnUiState.Visible)
                // En pantalla dividida Maps ya está visible; el botón solo hace falta a pantalla completa
                if (!isInMultiWindow) {
                    CarButton(Icons.Filled.Map, stringResource(R.string.open_maps_split), onOpenMaps, Modifier.fillMaxWidth(), emphasized = true)
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RoadSection(nextTurn, d, compact = false, onClearParking = driving::clearParking)
                    }
                    Spacer(Modifier.height(10.dp))
                    CarButton(Icons.Filled.Map, stringResource(R.string.open_maps_split), onOpenMaps, Modifier.fillMaxWidth(), emphasized = true)
                }
                BoxWithConstraints(Modifier.weight(1.2f).fillMaxHeight()) {
                    val pinned = d.settings.pinnedPlaylists
                    // Si hay playlists fijadas, la fila de accesos ocupa ~84dp bajo la tarjeta
                    val reserved = if (pinned.isEmpty()) 228.dp else 320.dp
                    val artSize = min(maxWidth - 24.dp, maxHeight - reserved).coerceIn(64.dp, 240.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MediaCard(onGrantAccess = onGrantAccess, tall = true, largeArtSize = artSize)
                        PinnedPlaylistsRow(pinned)
                    }
                }
            }
        }
    }
}

/** Próximo giro (o aviso de sin navegación), compartir llegada, velocidad y tarjetas de contexto. */
@Composable
private fun ColumnScope.RoadSection(
    nextTurn: NextTurnUiState,
    d: DrivingUiState,
    compact: Boolean,
    onClearParking: () -> Unit,
) {
    if (nextTurn is NextTurnUiState.Visible) {
        NextTurnCard(nextTurn, compact = compact)
        nextTurn.eta?.let { ShareEtaButton(it, d.settings.favorites, Modifier.fillMaxWidth()) }
    } else if (!compact) {
        NavigationIdleCard()
    }
    SpeedCard(d, Modifier.fillMaxWidth())
    d.parking?.let { ParkingCard(it, onClearParking, Modifier.fillMaxWidth()) }
    d.event?.let { EventCard(it, Modifier.fillMaxWidth()) }
    d.maintenanceDue.firstOrNull()?.let { MaintenanceCard(it, Modifier.fillMaxWidth()) }
    d.fuel.firstOrNull()?.let { FuelCard(it, Modifier.fillMaxWidth()) }
}

@Composable
private fun NavigationIdleCard() {
    CarCard {
        Row {
            Icon(Icons.Filled.Navigation, contentDescription = null, tint = CarColors.OnSurfaceMuted)
            Column(Modifier.padding(start = 12.dp)) {
                Text(stringResource(R.string.nav_idle_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.nav_idle_body), style = MaterialTheme.typography.bodyMedium, color = CarColors.OnSurfaceMuted)
            }
        }
    }
}
