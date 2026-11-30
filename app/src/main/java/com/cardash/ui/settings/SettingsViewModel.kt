package com.cardash.ui.settings

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardash.core.permissions.PermissionFeature
import com.cardash.domain.model.BtDevice
import com.cardash.domain.model.CarSettings
import com.cardash.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SettingsRepository,
) : ViewModel() {

    val settings: StateFlow<CarSettings> =
        repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CarSettings())

    fun update(transform: (CarSettings) -> CarSettings) {
        viewModelScope.launch { repository.update(transform) }
    }

    /** Dispositivos Bluetooth emparejados (para elegir el adaptador OBD). Vacío sin permiso. */
    @SuppressLint("MissingPermission")
    fun bondedDevices(): List<BtDevice> {
        if (!PermissionFeature.BLUETOOTH.isGranted(context)) return emptyList()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return runCatching {
            adapter.bondedDevices.orEmpty().map { BtDevice(it.address, it.name ?: it.address) }.sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }
}
