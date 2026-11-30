package com.cardash.ui.navigation

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.RampRight
import androidx.compose.material.icons.filled.RoundaboutRight
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardash.R
import com.cardash.domain.model.Maneuver
import com.cardash.ui.components.CarCard
import com.cardash.ui.theme.CarColors

/** Estado del próximo giro conectado a su ViewModel; la pantalla decide qué hacer si está oculto. */
@Composable
fun rememberNextTurnState(viewModel: NavigationViewModel = hiltViewModel()): NextTurnUiState {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    return state
}

@Composable
fun NextTurnCard(state: NextTurnUiState.Visible, modifier: Modifier = Modifier, compact: Boolean = false) {
    CarCard(
        modifier = modifier.fillMaxWidth(),
        color = CarColors.Navigation,
        contentColor = CarColors.OnNavigation,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ManeuverIcon(state.maneuverIcon, state.maneuver, if (compact) 64 else 88)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                if (state.distance != null) {
                    Text(
                        state.distance,
                        style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium,
                        maxLines = 1,
                    )
                }
                if (state.instruction.isNotEmpty()) {
                    Text(
                        state.instruction,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!compact && state.detail != null) {
                    Text(state.detail, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (state.eta != null) {
                    Text(
                        state.eta,
                        style = MaterialTheme.typography.labelMedium,
                        color = CarColors.OnNavigation.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ManeuverIcon(bitmap: Bitmap?, maneuver: Maneuver, sizeDp: Int) {
    val modifier = Modifier.size(sizeDp.dp)
    val description = stringResource(R.string.nav_maneuver)
    if (bitmap != null) {
        // El icono que publica Maps es más fiel que el deducido del texto
        val image = remember(bitmap) { bitmap.asImageBitmap() }
        Image(image, contentDescription = description, modifier = modifier, contentScale = ContentScale.Fit)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(maneuver.fallbackIcon(), contentDescription = description, modifier = Modifier.size((sizeDp * 0.85f).dp))
        }
    }
}

private fun Maneuver.fallbackIcon(): ImageVector = when (this) {
    Maneuver.STRAIGHT -> Icons.Filled.Straight
    Maneuver.SLIGHT_LEFT -> Icons.Filled.TurnSlightLeft
    Maneuver.LEFT -> Icons.Filled.TurnLeft
    Maneuver.SLIGHT_RIGHT -> Icons.Filled.TurnSlightRight
    Maneuver.RIGHT -> Icons.Filled.TurnRight
    Maneuver.U_TURN -> Icons.Filled.UTurnLeft
    Maneuver.ROUNDABOUT -> Icons.Filled.RoundaboutRight
    Maneuver.EXIT -> Icons.Filled.RampRight
    Maneuver.MERGE -> Icons.Filled.Merge
    Maneuver.ARRIVE -> Icons.Filled.Flag
    Maneuver.UNKNOWN -> Icons.Filled.Navigation
}
