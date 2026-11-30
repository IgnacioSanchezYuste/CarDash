package com.cardash.ui.settings

import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardash.R
import com.cardash.core.car.CompanionAssociation
import com.cardash.core.permissions.PermissionFeature
import com.cardash.domain.model.BtDevice
import com.cardash.domain.model.FuelType
import com.cardash.domain.model.NightMode
import com.cardash.ui.components.CarButton
import com.cardash.ui.theme.CarColors

/** Ajustes de CarDash. Se edita con el coche parado; todo son filas grandes y conmutadores. */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier, viewModel: SettingsViewModel = hiltViewModel()) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current

    // Los permisos y accesos especiales pueden cambiar en Ajustes del sistema: se recalculan al volver
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeTick++
        onPauseOrDispose { }
    }
    val dndGranted = remember(resumeTick) {
        context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
    }
    val permissionState = remember(resumeTick) { PermissionFeature.entries.associateWith { it.isGranted(context) } }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { resumeTick++ }
    val chooserLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        CompanionAssociation.deviceFromResult(context, result.data)?.let { device -> viewModel.update { it.copy(car = device) } }
    }

    var editingReply by remember { mutableStateOf(false) }
    var pickingObd by remember { mutableStateOf<List<BtDevice>?>(null) }
    var associationFailed by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsGroupTitle(stringResource(R.string.settings_group_car))
        SettingRow(
            title = s.car?.name ?: stringResource(R.string.settings_car_none),
            subtitle = stringResource(if (associationFailed) R.string.settings_car_failed else R.string.settings_car_hint),
        ) {
            CarButton(Icons.Filled.Bluetooth, stringResource(R.string.settings_car_choose), onClick = {
                // Hace falta BLUETOOTH_CONNECT para recibir la conexión del coche
                if (!permissionState.getValue(PermissionFeature.BLUETOOTH)) permissionLauncher.launch(PermissionFeature.BLUETOOTH.permissions)
                if (activity != null) {
                    associationFailed = false
                    CompanionAssociation.requestAssociation(
                        activity,
                        onChooser = { sender -> chooserLauncher.launch(IntentSenderRequest.Builder(sender).build()) },
                        onError = { associationFailed = true },
                    )
                }
            })
        }
        SettingSwitch(stringResource(R.string.settings_auto_launch), stringResource(R.string.settings_auto_launch_hint), s.autoLaunch) { v ->
            viewModel.update { it.copy(autoLaunch = v) }
        }
        SettingSwitch(stringResource(R.string.settings_close_on_disconnect), stringResource(R.string.settings_close_on_disconnect_hint), s.closeOnDisconnect) { v ->
            viewModel.update { it.copy(closeOnDisconnect = v) }
        }
        SettingSwitch(
            stringResource(R.string.settings_dnd),
            stringResource(if (dndGranted) R.string.settings_dnd_hint else R.string.settings_dnd_needs_access),
            s.dndWhileDriving && dndGranted,
        ) { v ->
            if (v && !dndGranted) {
                runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
            }
            viewModel.update { it.copy(dndWhileDriving = v) }
        }

        SettingsGroupTitle(stringResource(R.string.settings_group_screen))
        SettingSwitch(stringResource(R.string.settings_keep_screen_on), stringResource(R.string.settings_keep_screen_on_hint), s.keepScreenOn) { v ->
            viewModel.update { it.copy(keepScreenOn = v) }
        }
        SettingRow(stringResource(R.string.settings_night_mode), stringResource(R.string.settings_night_mode_hint))
        SegmentedChoice(
            options = listOf(
                NightMode.AUTO to stringResource(R.string.night_auto),
                NightMode.ALWAYS to stringResource(R.string.night_always),
                NightMode.NEVER to stringResource(R.string.night_never),
            ),
            selected = s.nightMode,
        ) { v -> viewModel.update { it.copy(nightMode = v) } }

        SettingsGroupTitle(stringResource(R.string.settings_group_messages))
        SettingSwitch(stringResource(R.string.settings_read_aloud), stringResource(R.string.settings_read_aloud_hint), s.readMessagesAloud) { v ->
            viewModel.update { it.copy(readMessagesAloud = v) }
        }
        SettingSwitch(stringResource(R.string.settings_auto_reply), s.autoReplyText, s.autoReply) { v ->
            viewModel.update { it.copy(autoReply = v) }
        }
        SettingRow(stringResource(R.string.settings_auto_reply_edit), onClick = { editingReply = true }) {
            Icon(Icons.Filled.Edit, contentDescription = null)
        }

        SettingsGroupTitle(stringResource(R.string.settings_group_driving))
        SettingSwitch(stringResource(R.string.settings_speed_limits), stringResource(R.string.settings_speed_limits_hint), s.speedLimits) { v ->
            viewModel.update { it.copy(speedLimits = v) }
        }
        SettingRow(stringResource(R.string.settings_fuel_type))
        SegmentedChoice(
            options = listOf(
                FuelType.GASOLINA_95 to stringResource(R.string.fuel_95),
                FuelType.GASOLINA_98 to stringResource(R.string.fuel_98),
                FuelType.GASOLEO_A to stringResource(R.string.fuel_diesel),
                FuelType.GLP to stringResource(R.string.fuel_glp),
            ),
            selected = s.fuelType,
        ) { v -> viewModel.update { it.copy(fuelType = v) } }
        SettingRow(
            title = stringResource(R.string.settings_obd),
            subtitle = s.obdDevice?.name ?: stringResource(R.string.settings_obd_none),
        ) {
            CarButton(Icons.Filled.Bluetooth, stringResource(R.string.settings_obd_choose), onClick = {
                if (!permissionState.getValue(PermissionFeature.BLUETOOTH)) permissionLauncher.launch(PermissionFeature.BLUETOOTH.permissions)
                else pickingObd = viewModel.bondedDevices()
            })
        }

        SettingsGroupTitle(stringResource(R.string.settings_group_permissions))
        PermissionFeature.entries.filter { it.permissions.isNotEmpty() }.forEach { feature ->
            val granted = permissionState.getValue(feature)
            SettingRow(stringResource(feature.title), stringResource(feature.reason)) {
                if (granted) {
                    Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.perm_granted), tint = CarColors.Accent)
                } else {
                    TextButton(onClick = { permissionLauncher.launch(feature.permissions) }, modifier = Modifier.heightIn(min = 64.dp)) {
                        Text(stringResource(R.string.perm_grant))
                    }
                }
            }
        }
    }

    if (editingReply) {
        var text by remember { mutableStateOf(s.autoReplyText) }
        AlertDialog(
            onDismissRequest = { editingReply = false },
            title = { Text(stringResource(R.string.settings_auto_reply_edit)) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.update { it.copy(autoReplyText = text.trim().ifBlank { com.cardash.domain.model.CarSettings.DEFAULT_AUTO_REPLY }) }
                    editingReply = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editingReply = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    pickingObd?.let { devices ->
        AlertDialog(
            onDismissRequest = { pickingObd = null },
            title = { Text(stringResource(R.string.settings_obd_choose)) },
            text = {
                if (devices.isEmpty()) {
                    Text(stringResource(R.string.settings_obd_no_paired))
                } else {
                    LazyColumn {
                        items(devices, key = { it.address }) { device ->
                            SettingRow(device.name, device.address, onClick = {
                                viewModel.update { it.copy(obdDevice = device) }
                                pickingObd = null
                            })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingObd = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
