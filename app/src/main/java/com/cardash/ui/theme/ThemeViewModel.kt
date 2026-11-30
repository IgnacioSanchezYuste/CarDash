package com.cardash.ui.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardash.core.location.LocationRepository
import com.cardash.core.time.SunCalculator
import com.cardash.domain.model.NightMode
import com.cardash.domain.repository.ClockSource
import com.cardash.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.ZoneId
import javax.inject.Inject

data class AppearanceState(val night: Boolean = false, val keepScreenOn: Boolean = true)

/** Modo noche (automático por orto/ocaso) y pantalla siempre encendida. */
@HiltViewModel
class ThemeViewModel @Inject constructor(
    settings: SettingsRepository,
    clock: ClockSource,
    location: LocationRepository,
) : ViewModel() {

    val state: StateFlow<AppearanceState> = combine(
        settings.settings,
        clock.ticks,
        // Basta con una posición aproximada: se redondea para no recalcular con cada fix
        location.fix.map { fix -> fix?.let { Math.round(it.latitude * 10) / 10.0 to Math.round(it.longitude * 10) / 10.0 } },
    ) { s, now, coords ->
        val position = coords ?: location.lastKnown()?.let { it.latitude to it.longitude }
        val night = when (s.nightMode) {
            NightMode.ALWAYS -> true
            NightMode.NEVER -> false
            NightMode.AUTO -> SunCalculator.isNight(now.atZone(ZoneId.systemDefault()), position?.first, position?.second)
        }
        AppearanceState(night = night, keepScreenOn = s.keepScreenOn)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppearanceState())
}
