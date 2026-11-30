package com.cardash.ui.navigation

import com.cardash.domain.model.Maneuver
import com.cardash.domain.model.NavigationInstruction
import com.cardash.domain.model.ParsedNavigation
import com.cardash.testing.FakeNavigationRepository
import com.cardash.testing.MainDispatcherRule
import com.cardash.testing.keepCollecting
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavigationViewModelTest {

    @get:Rule val mainRule = MainDispatcherRule()

    @Test
    fun `oculta la tarjeta sin navegacion y la muestra cuando llega una instruccion`() = runTest {
        val repository = FakeNavigationRepository()
        val vm = NavigationViewModel(repository)
        keepCollecting(vm.uiState)

        assertEquals(NextTurnUiState.Hidden, vm.uiState.value)

        repository.instruction.value = NavigationInstruction(
            parsed = ParsedNavigation(
                distance = "300 m",
                instruction = "Gira a la derecha",
                detail = "Calle Mayor",
                eta = "10:42",
                maneuver = Maneuver.RIGHT,
            ),
            maneuverIcon = null,
        )
        assertEquals(
            NextTurnUiState.Visible(
                distance = "300 m",
                instruction = "Gira a la derecha",
                detail = "Calle Mayor",
                eta = "10:42",
                maneuver = Maneuver.RIGHT,
                maneuverIcon = null,
            ),
            vm.uiState.value,
        )

        repository.instruction.value = null
        assertEquals(NextTurnUiState.Hidden, vm.uiState.value)
    }
}
