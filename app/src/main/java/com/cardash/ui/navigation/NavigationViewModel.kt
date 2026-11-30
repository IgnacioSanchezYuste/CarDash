package com.cardash.ui.navigation

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardash.domain.model.Maneuver
import com.cardash.domain.model.NavigationInstruction
import com.cardash.domain.repository.NavigationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface NextTurnUiState {
    /** Sin navegación activa: la tarjeta no se muestra. */
    data object Hidden : NextTurnUiState

    data class Visible(
        val distance: String?,
        val instruction: String,
        val detail: String?,
        val eta: String?,
        val maneuver: Maneuver,
        val maneuverIcon: Bitmap?,
    ) : NextTurnUiState
}

@HiltViewModel
class NavigationViewModel @Inject constructor(
    repository: NavigationRepository,
) : ViewModel() {

    val uiState: StateFlow<NextTurnUiState> = repository.instruction
        .map { it.toUi() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = repository.instruction.value.toUi(),
        )
}

internal fun NavigationInstruction?.toUi(): NextTurnUiState {
    if (this == null) return NextTurnUiState.Hidden
    return NextTurnUiState.Visible(
        distance = parsed.distance,
        instruction = parsed.instruction,
        detail = parsed.detail,
        eta = parsed.eta,
        maneuver = parsed.maneuver,
        maneuverIcon = maneuverIcon,
    )
}
