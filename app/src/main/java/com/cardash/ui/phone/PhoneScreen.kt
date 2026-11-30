package com.cardash.ui.phone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.cardash.R
import com.cardash.core.system.ExternalAppLauncher
import com.cardash.domain.model.CarSettings
import com.cardash.domain.model.FavoriteContact
import com.cardash.domain.repository.SettingsRepository
import com.cardash.ui.components.CarButton
import com.cardash.ui.components.CarIconButton
import com.cardash.ui.messages.InitialAvatar
import com.cardash.ui.theme.CarColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PhoneViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {

    val favorites: StateFlow<List<FavoriteContact>> = settings.settings
        .map { it.favorites }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun add(contact: FavoriteContact) {
        viewModelScope.launch {
            settings.update { s ->
                if (s.favorites.any { it.number == contact.number }) s
                else s.copy(favorites = (s.favorites + contact).take(CarSettings.MAX_FAVORITES))
            }
        }
    }

    fun remove(contact: FavoriteContact) {
        viewModelScope.launch { settings.update { s -> s.copy(favorites = s.favorites - contact) } }
    }
}

/** Lee nombre y número del contacto elegido (el selector concede acceso temporal a esa fila). */
private fun readPickedContact(context: Context, uri: Uri): FavoriteContact? = runCatching {
    context.contentResolver.query(
        uri,
        arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
        null, null, null,
    )?.use { c ->
        if (!c.moveToFirst()) return@use null
        val number = c.getString(1)?.takeIf { it.isNotBlank() } ?: return@use null
        FavoriteContact(c.getString(0)?.takeIf { it.isNotBlank() } ?: number, number)
    }
}.getOrNull()

/** Teléfono: favoritos grandes (un toque llama), marcador y edición de la lista. */
@Composable
fun PhoneScreen(onOpenDialer: () -> Unit, modifier: Modifier = Modifier, viewModel: PhoneViewModel = hiltViewModel()) {
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var editing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.data?.let { uri -> readPickedContact(context, uri)?.let(viewModel::add) }
    }
    val pick = {
        runCatching { picker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
        Unit
    }

    Column(modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.phone_favorites), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (favorites.isNotEmpty()) {
                CarIconButton(
                    if (editing) Icons.Filled.Check else Icons.Filled.Edit,
                    stringResource(R.string.phone_edit),
                    { editing = !editing },
                    size = 64.dp,
                )
            }
            CarButton(Icons.Filled.Dialpad, stringResource(R.string.phone_dialer), onOpenDialer)
        }
        Spacer(Modifier.height(8.dp))
        if (favorites.isEmpty()) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.phone_empty), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                CarButton(Icons.Filled.PersonAdd, stringResource(R.string.phone_add), pick, emphasized = true)
            }
            return@Column
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(favorites, key = { it.number }) { contact ->
                FavoriteTile(
                    contact = contact,
                    editing = editing,
                    onClick = { if (editing) viewModel.remove(contact) else ExternalAppLauncher.call(context, contact.number) },
                )
            }
            if (favorites.size < CarSettings.MAX_FAVORITES) {
                item(key = "add") {
                    Surface(
                        onClick = pick,
                        modifier = Modifier.heightIn(min = 120.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = CarColors.Surface,
                    ) {
                        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            androidx.compose.material3.Icon(Icons.Filled.PersonAdd, contentDescription = null)
                            Text(stringResource(R.string.phone_add), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteTile(contact: FavoriteContact, editing: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 120.dp),
        shape = RoundedCornerShape(20.dp),
        color = CarColors.Surface,
    ) {
        Box {
            Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                InitialAvatar(contact.name, 64.dp)
                Spacer(Modifier.height(6.dp))
                Text(contact.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (editing) {
                androidx.compose.material3.Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(R.string.phone_remove),
                    tint = CarColors.Error,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                )
            }
        }
    }
}
