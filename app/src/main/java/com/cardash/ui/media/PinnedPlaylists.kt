package com.cardash.ui.media

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardash.domain.model.BrowseItem
import com.cardash.domain.repository.SpotifyRepository
import com.cardash.ui.theme.CarColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PinnedPlaylistsViewModel @Inject constructor(private val spotify: SpotifyRepository) : ViewModel() {
    fun play(item: BrowseItem) {
        viewModelScope.launch { spotify.play(item) }
    }

    suspend fun image(uri: String): Bitmap? = spotify.image(uri)
}

/** Accesos rápidos a las playlists fijadas desde la biblioteca de Spotify: un toque las reproduce. */
@Composable
fun PinnedPlaylistsRow(items: List<BrowseItem>, modifier: Modifier = Modifier, viewModel: PinnedPlaylistsViewModel = hiltViewModel()) {
    if (items.isEmpty()) return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            Surface(
                onClick = { viewModel.play(item) },
                modifier = Modifier.weight(1f).heightIn(min = 72.dp),
                shape = RoundedCornerShape(16.dp),
                color = CarColors.Surface,
            ) {
                Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val bitmap by produceState<Bitmap?>(null, item.imageUri) { value = item.imageUri?.let { viewModel.image(it) } }
                    val current = bitmap
                    if (current != null) {
                        val image = remember(current) { current.asImageBitmap() }
                        Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.size(60.dp).clip(RoundedCornerShape(10.dp)))
                    } else {
                        Box(Modifier.size(60.dp).clip(RoundedCornerShape(10.dp)).background(CarColors.SurfaceHigh), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.MusicNote, null)
                        }
                    }
                    if (items.size <= 2) {
                        Spacer(Modifier.width(8.dp))
                        Text(item.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
