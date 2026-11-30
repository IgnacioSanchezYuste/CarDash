package com.cardash.ui.header

import com.cardash.domain.model.BatteryState
import com.cardash.testing.FakeBatteryMonitor
import com.cardash.testing.FakeClockSource
import com.cardash.testing.MainDispatcherRule
import com.cardash.testing.keepCollecting
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.util.Locale

class HeaderViewModelTest {

    @get:Rule val mainRule = MainDispatcherRule()

    @Test
    fun `combina hora y bateria y se actualiza`() = runTest {
        val clock = FakeClockSource(LocalDateTime.of(2026, 11, 27, 9, 5))
        val battery = FakeBatteryMonitor()
        val vm = HeaderViewModel(clock, battery)
        keepCollecting(vm.uiState)

        assertEquals("09:05", vm.uiState.value.time)
        assertEquals(80, vm.uiState.value.batteryPercent)

        clock.current.value = LocalDateTime.of(2026, 11, 27, 21, 30)
        battery.state.value = BatteryState(percent = 12, isCharging = true)

        assertEquals("21:30", vm.uiState.value.time)
        assertEquals(12, vm.uiState.value.batteryPercent)
        assertEquals(true, vm.uiState.value.isCharging)
    }

    @Test
    fun `formato de 12 horas`() {
        assertEquals("9:30", formatTime(LocalDateTime.of(2026, 11, 27, 21, 30), is24Hour = false))
        assertEquals("21:30", formatTime(LocalDateTime.of(2026, 11, 27, 21, 30), is24Hour = true))
    }

    @Test
    fun `fecha corta localizada`() {
        val date = formatDate(LocalDateTime.of(2026, 11, 27, 9, 0), Locale.forLanguageTag("es-ES"))
        assertEquals("vie 27 nov", date.replace(".", ""))
    }
}
