package com.cardash.ui.navigation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.cardash.R
import com.cardash.domain.model.FavoriteContact
import com.cardash.ui.components.CarButton
import com.cardash.ui.messages.InitialAvatar
import com.cardash.ui.settings.SettingRow

/**
 * Envía la hora de llegada de Maps a un favorito. Con permiso SMS se envía directamente (un
 * toque); si no, se abre la app de mensajes con el texto escrito.
 */
object EtaSharer {
    fun message(context: Context, eta: String) = context.getString(R.string.eta_message, eta)

    fun send(context: Context, contact: FavoriteContact, text: String): Boolean {
        val canSms = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        if (canSms) {
            val sms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) context.getSystemService(SmsManager::class.java)
            else @Suppress("DEPRECATION") SmsManager.getDefault()
            if (sms != null && runCatching { sms.sendTextMessage(contact.number, null, text, null, null) }.isSuccess) return true
        }
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", contact.number, null))
                    .putExtra("sms_body", text)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
    }
}

@Composable
fun ShareEtaButton(eta: String, favorites: List<FavoriteContact>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var choosing by remember { mutableStateOf(false) }
    var sentTo by remember { mutableStateOf<String?>(null) }
    if (favorites.isEmpty()) return
    CarButton(Icons.Filled.Share, stringResource(R.string.eta_share), { choosing = true }, modifier = modifier)
    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(stringResource(R.string.eta_share)) },
            text = {
                LazyColumn {
                    items(favorites, key = { it.number }) { contact ->
                        SettingRow(contact.name, contact.number, onClick = {
                            if (EtaSharer.send(context, contact, EtaSharer.message(context, eta))) sentTo = contact.name
                            choosing = false
                        }) { InitialAvatar(contact.name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    sentTo?.let { name ->
        AlertDialog(
            onDismissRequest = { sentTo = null },
            text = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                    InitialAvatar(name)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.eta_sent, name), style = MaterialTheme.typography.bodyLarge)
                }
            },
            confirmButton = { TextButton(onClick = { sentTo = null }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

