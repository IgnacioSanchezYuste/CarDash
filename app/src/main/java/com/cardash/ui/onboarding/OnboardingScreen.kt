package com.cardash.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cardash.R
import com.cardash.ui.components.CarButton
import com.cardash.ui.home.WideLayoutMinWidth
import com.cardash.ui.theme.CarColors

/**
 * Explica por qué hace falta el acceso a notificaciones y lleva al interruptor exacto en Ajustes.
 * Diseñada para caber sin desplazamiento en un móvil de 6" en horizontal (~360dp de alto útil).
 * Desaparece sola en cuanto el permiso está concedido (se comprueba en cada onResume).
 */
@Composable
fun OnboardingScreen(
    onOpenSettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp)) {
        if (maxWidth >= WideLayoutMinWidth) {
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Explanation() }
                Column(Modifier.weight(1f)) { Actions(onOpenSettings, onOpenAppInfo, onLater) }
            }
        } else {
            // Ventana estrecha (pantalla dividida): el desplazamiento solo es una red de seguridad
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Explanation()
                Spacer(Modifier.height(12.dp))
                Actions(onOpenSettings, onOpenAppInfo, onLater)
            }
        }
    }
}

@Composable
private fun Explanation() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.onboarding_title), style = MaterialTheme.typography.headlineMedium)
    }
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.onboarding_intro), style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(4.dp))
    Reason(Icons.Filled.MusicNote, stringResource(R.string.onboarding_reason_media))
    Reason(Icons.Filled.Navigation, stringResource(R.string.onboarding_reason_nav))
    Reason(Icons.Filled.Lock, stringResource(R.string.onboarding_reason_privacy))
}

@Composable
private fun Reason(icon: ImageVector, text: String) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = CarColors.OnSurfaceMuted, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Actions(onOpenSettings: () -> Unit, onOpenAppInfo: () -> Unit, onLater: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.onboarding_steps), style = MaterialTheme.typography.titleMedium)
        CarButton(
            Icons.Filled.Settings,
            stringResource(R.string.onboarding_open_settings),
            onOpenSettings,
            Modifier.fillMaxWidth(),
            emphasized = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CarButton(Icons.Filled.Info, stringResource(R.string.onboarding_app_info), onOpenAppInfo, Modifier.weight(1f))
            CarButton(Icons.Filled.Close, stringResource(R.string.onboarding_later), onLater, Modifier.weight(1f))
        }
        Text(stringResource(R.string.onboarding_restricted_hint), style = MaterialTheme.typography.labelMedium, color = CarColors.OnSurfaceMuted)
    }
}
