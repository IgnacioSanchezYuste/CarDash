package com.cardash.ui.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardash.core.system.MapsLaunchResult
import com.cardash.domain.repository.MediaRepository
import com.cardash.domain.repository.NotificationAccessChecker
import com.cardash.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Pestañas con pantalla propia. Asistente abre otra app; Maps se abre desde Inicio. */
enum class Tab { HOME, MUSIC, PHONE, CAR }

enum class ShellNotice {
    /** Pedimos pantalla dividida y el sistema abrió Maps a pantalla completa. */
    SPLIT_NOT_APPLIED,

    /** Estábamos en pantalla dividida y el usuario (o el sistema) la deshizo. */
    SPLIT_CLOSED,
    MAPS_NOT_INSTALLED,

    /** No hay app para la acción pedida (marcador, asistente...). */
    APP_UNAVAILABLE,
}

data class ShellUiState(
    val showOnboarding: Boolean = false,
    val notificationAccessGranted: Boolean = false,
    val selectedTab: Tab = Tab.HOME,
    val isInMultiWindow: Boolean = false,
    val notice: ShellNotice? = null,
)

/**
 * Estado de la "carcasa" de la app: onboarding, pestaña activa y la máquina de estados de la
 * pantalla dividida. La Activity le informa de onResume y de los cambios de modo multi-ventana.
 */
@HiltViewModel
class ShellViewModel @Inject constructor(
    private val accessChecker: NotificationAccessChecker,
    private val settings: SettingsRepository,
    private val mediaRepository: MediaRepository,
) : ViewModel() {

    private data class LocalState(
        val accessGranted: Boolean,
        val selectedTab: Tab = Tab.HOME,
        val isInMultiWindow: Boolean = false,
        val notice: ShellNotice? = null,
        /** Se pidió abrir Maps al lado y aún no hemos visto la ventana en pantalla dividida. */
        val splitRequested: Boolean = false,
        /** Hemos estado en pantalla dividida desde la última vez que se deshizo. */
        val wasInSplit: Boolean = false,
    )

    private val local = MutableStateFlow(LocalState(accessGranted = accessChecker.isGranted()))

    val uiState: StateFlow<ShellUiState> = combine(local, settings.onboardingDismissed) { state, dismissed ->
        ShellUiState(
            showOnboarding = !state.accessGranted && !dismissed,
            notificationAccessGranted = state.accessGranted,
            selectedTab = state.selectedTab,
            isInMultiWindow = state.isInMultiWindow,
            notice = state.notice,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        // Hasta que DataStore responda no mostramos el onboarding, para evitar un parpadeo
        ShellUiState(notificationAccessGranted = local.value.accessGranted),
    )

    /** Llamar en cada onResume: el usuario puede volver de Ajustes con el permiso concedido. */
    fun onResume(isInMultiWindow: Boolean) {
        val granted = accessChecker.isGranted()
        local.update { it.copy(accessGranted = granted) }
        if (granted) {
            mediaRepository.start()
            accessChecker.requestRebind()
        }
        onWindowModeChanged(isInMultiWindow)
    }

    fun onWindowModeChanged(isInMultiWindow: Boolean) {
        local.update { state ->
            if (isInMultiWindow) {
                val splitNotice = state.notice == ShellNotice.SPLIT_CLOSED || state.notice == ShellNotice.SPLIT_NOT_APPLIED
                state.copy(
                    isInMultiWindow = true,
                    wasInSplit = true,
                    splitRequested = false,
                    notice = if (splitNotice) null else state.notice,
                )
            } else {
                val notice = when {
                    state.wasInSplit -> ShellNotice.SPLIT_CLOSED
                    state.splitRequested -> ShellNotice.SPLIT_NOT_APPLIED
                    else -> state.notice
                }
                state.copy(isInMultiWindow = false, wasInSplit = false, splitRequested = false, notice = notice)
            }
        }
    }

    fun onMapsLaunchResult(result: MapsLaunchResult) {
        local.update { state ->
            when (result) {
                MapsLaunchResult.LAUNCHED -> state.copy(
                    // Si ya estamos en pantalla dividida, Maps simplemente ocupa el otro lado
                    splitRequested = !state.isInMultiWindow,
                    notice = null,
                )
                MapsLaunchResult.MAPS_NOT_INSTALLED -> state.copy(notice = ShellNotice.MAPS_NOT_INSTALLED)
            }
        }
    }

    fun onExternalAppUnavailable() {
        local.update { it.copy(notice = ShellNotice.APP_UNAVAILABLE) }
    }

    fun dismissNotice() {
        local.update { it.copy(notice = null) }
    }

    fun selectTab(tab: Tab) {
        local.update { it.copy(selectedTab = tab) }
    }

    fun dismissOnboarding() {
        viewModelScope.launch { settings.setOnboardingDismissed(true) }
    }
}
