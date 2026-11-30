package com.cardash.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.Warning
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardash.R
import com.cardash.ui.components.CarButton
import com.cardash.ui.components.CarIconButton
import com.cardash.ui.header.Header
import com.cardash.ui.home.HomeScreen
import com.cardash.ui.home.WideLayoutMinWidth
import com.cardash.ui.media.MusicScreen
import com.cardash.ui.car.CarScreen
import com.cardash.ui.messages.callOverlay
import com.cardash.ui.messages.MessageBanner
import com.cardash.ui.phone.PhoneScreen
import com.cardash.ui.onboarding.OnboardingScreen
import com.cardash.ui.theme.CarColors

/** Acciones que necesitan la Activity (lanzar otras apps); las implementa MainActivity. */
data class ShellActions(
    val openMapsAdjacent: () -> Unit,
    val openDialer: () -> Unit,
    val openAssistant: () -> Unit,
    val openNotificationAccess: () -> Unit,
    val openAppInfo: () -> Unit,
    /** Abre el login de Spotify para autorizar a CarDash (App Remote). */
    val authorizeSpotify: () -> Unit,
)

@Composable
fun CarDashShell(viewModel: ShellViewModel, actions: ShellActions) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (state.showOnboarding) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Header()
                OnboardingScreen(
                    onOpenSettings = actions.openNotificationAccess,
                    onOpenAppInfo = actions.openAppInfo,
                    onLater = viewModel::dismissOnboarding,
                    modifier = Modifier.weight(1f),
                )
            }
            return@Surface
        }
        // La barra lateral pinta su fondo hasta el borde (también bajo el recorte de la cámara) y
        // aplica los insets por dentro; el contenido aplica los suyos.
        Row(Modifier.fillMaxSize()) {
            SideRail(
                selectedTab = state.selectedTab,
                onSelectTab = viewModel::selectTab,
                actions = actions,
                showStatus = !state.isInMultiWindow,
            )
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
                    .padding(top = 8.dp),
            ) {
                state.notice?.let { notice ->
                    NoticeBanner(
                        notice = notice,
                        onRestore = actions.openMapsAdjacent,
                        onDismiss = viewModel::dismissNotice,
                    )
                }
                MessageBanner()
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    // Una llamada entrante ocupa el panel; en curso, solo una franja arriba
                    if (callOverlay()) return@Box
                    when (state.selectedTab) {
                        Tab.HOME -> HomeScreen(
                            isInMultiWindow = state.isInMultiWindow,
                            onOpenMaps = actions.openMapsAdjacent,
                            onGrantAccess = actions.openNotificationAccess,
                        )
                        Tab.MUSIC -> MusicScreen(
                            onGrantAccess = actions.openNotificationAccess,
                            onAuthorizeSpotify = actions.authorizeSpotify,
                        )
                        Tab.PHONE -> PhoneScreen(onOpenDialer = actions.openDialer)
                        Tab.CAR -> CarScreen()
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeBanner(notice: ShellNotice, onRestore: () -> Unit, onDismiss: () -> Unit) {
    val text = when (notice) {
        ShellNotice.SPLIT_NOT_APPLIED -> R.string.notice_split_not_applied
        ShellNotice.SPLIT_CLOSED -> R.string.notice_split_closed
        ShellNotice.MAPS_NOT_INSTALLED -> R.string.notice_maps_not_installed
        ShellNotice.APP_UNAVAILABLE -> R.string.notice_app_unavailable
    }
    val canRestore = notice == ShellNotice.SPLIT_NOT_APPLIED || notice == ShellNotice.SPLIT_CLOSED
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        color = CarColors.Warning,
        contentColor = CarColors.OnWarning,
    ) {
        BoxWithConstraints {
            val message: @Composable (Modifier) -> Unit = { mod ->
                Row(mod, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.padding(start = 8.dp).size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            val buttons: @Composable () -> Unit = {
                if (canRestore) {
                    CarButton(Icons.Filled.ViewColumn, stringResource(R.string.restore_view), onRestore, emphasized = true)
                    Spacer(Modifier.width(8.dp))
                }
                CarIconButton(Icons.Filled.Close, stringResource(R.string.dismiss), onDismiss, size = 64.dp, containerColor = CarColors.Warning)
            }
            if (maxWidth < WideLayoutMinWidth) {
                // Panel estrecho (pantalla dividida): texto arriba y botones debajo
                Column(Modifier.padding(8.dp)) {
                    message(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { buttons() }
                }
            } else {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    message(Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    buttons()
                }
            }
        }
    }
}
