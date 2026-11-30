package com.cardash.ui.header

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardash.domain.model.BatteryState
import com.cardash.domain.repository.BatteryMonitor
import com.cardash.domain.repository.ClockSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

data class HeaderUiState(
    val time: String = "",
    val date: String = "",
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
)

@HiltViewModel
class HeaderViewModel @Inject constructor(
    private val clock: ClockSource,
    battery: BatteryMonitor,
) : ViewModel() {

    val uiState: StateFlow<HeaderUiState> = combine(
        clock.ticks,
        battery.state.onStart { emit(BatteryState(percent = null, isCharging = false)) },
    ) { now, batteryState ->
        HeaderUiState(
            time = formatTime(now, clock.is24HourFormat()),
            date = formatDate(now),
            batteryPercent = batteryState.percent,
            isCharging = batteryState.isCharging,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HeaderUiState())
}

internal fun formatTime(now: LocalDateTime, is24Hour: Boolean): String =
    now.format(DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm"))

internal fun formatDate(now: LocalDateTime, locale: Locale = Locale.getDefault()): String =
    now.format(DateTimeFormatter.ofPattern("EEE d MMM", locale))
