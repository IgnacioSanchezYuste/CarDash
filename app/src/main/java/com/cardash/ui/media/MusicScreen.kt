package com.cardash.ui.media

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.cardash.R
import com.cardash.ui.home.WideLayoutMinWidth
import com.cardash.ui.library.LibraryScreen
import com.cardash.ui.components.CarButton

/** Alto aproximado de la tarjeta "tall" sin la carátula: textos, progreso, controles y rellenos. */
private val TallCardChrome = 220.dp

/**
 * Pestaña Música: lo que suena + la biblioteca de Spotify, como en Android Auto.
 *  - ancha (pantalla completa): reproductor a la izquierda y biblioteca a la derecha;
 *  - estrecha (junto a Maps): reproductor con botón "Explorar Spotify", y la biblioteca a
 *    pantalla completa con un botón para volver al reproductor.
 */
@Composable
fun MusicScreen(
    onGrantAccess: () -> Unit,
    onAuthorizeSpotify: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
        if (maxWidth >= WideLayoutMinWidth) {
            val playerWidth = maxWidth * 0.38f
            val artSize = min(playerWidth - 24.dp, maxHeight - TallCardChrome).coerceIn(96.dp, 260.dp)
            Row(Modifier.fillMaxSize()) {
                MediaCard(
                    onGrantAccess = onGrantAccess,
                    tall = true,
                    largeArtSize = artSize,
                    modifier = Modifier.width(playerWidth),
                )
                Spacer(Modifier.width(12.dp))
                LibraryScreen(onAuthorize = onAuthorizeSpotify, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            var showLibrary by rememberSaveable { mutableStateOf(false) }
            if (showLibrary) {
                LibraryScreen(onAuthorize = onAuthorizeSpotify, onShowPlayer = { showLibrary = false })
            } else {
                Column {
                    MediaCard(onGrantAccess = onGrantAccess)
                    Spacer(Modifier.height(12.dp))
                    CarButton(
                        Icons.Filled.LibraryMusic,
                        stringResource(R.string.spotify_browse),
                        onClick = { showLibrary = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
