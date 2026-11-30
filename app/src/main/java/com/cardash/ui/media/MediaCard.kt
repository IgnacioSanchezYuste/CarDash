package com.cardash.ui.media

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardash.R
import com.cardash.ui.components.CarButton
import com.cardash.ui.components.CarCard
import com.cardash.ui.components.CarIconButton
import com.cardash.ui.theme.CarColors

/** Tarjeta multimedia conectada a su ViewModel. [large] se usa en la pestaña Música. */
@Composable
fun MediaCard(
    onGrantAccess: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    mini: Boolean = false,
    largeArtSize: Dp = 152.dp,
    tall: Boolean = false,
    viewModel: MediaViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MediaCardContent(
        state = state,
        large = large,
        mini = mini,
        largeArtSize = largeArtSize,
        tall = tall,
        onPlayPause = viewModel::onPlayPause,
        onSkipNext = viewModel::onSkipNext,
        onSkipPrevious = viewModel::onSkipPrevious,
        onGrantAccess = onGrantAccess,
        modifier = modifier,
    )
}

@Composable
fun MediaCardContent(
    state: MediaUiState,
    large: Boolean,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onGrantAccess: () -> Unit,
    modifier: Modifier = Modifier,
    mini: Boolean = false,
    largeArtSize: Dp = 152.dp,
    tall: Boolean = false,
) {
    if (mini && state is MediaUiState.Active) {
        MiniPlayer(state, onPlayPause, onSkipNext, modifier)
        return
    }
    // Relleno reducido en la tarjeta normal: debe caber en el panel junto a Maps (~230dp de alto útil)
    // Gestos en toda la tarjeta: deslizar = canción siguiente/anterior, doble toque = pausa/reproducir
    val gestures = if (state is MediaUiState.Active) Modifier.mediaGestures(onPlayPause, onSkipNext, onSkipPrevious) else Modifier
    CarCard(modifier = modifier.fillMaxWidth().then(gestures), contentPadding = PaddingValues(if (large) 16.dp else 12.dp)) {
        when (state) {
            MediaUiState.NoPermission -> EmptyMedia(
                icon = Icons.Filled.MusicOff,
                title = stringResource(R.string.media_no_permission_title),
                body = stringResource(R.string.media_no_permission_body),
                action = { CarButton(Icons.Filled.Settings, stringResource(R.string.grant_access), onGrantAccess, emphasized = true) },
            )
            MediaUiState.NoSession -> EmptyMedia(
                icon = Icons.Filled.MusicNote,
                title = stringResource(R.string.media_no_session_title),
                body = stringResource(R.string.media_no_session_body),
                action = null,
            )
            is MediaUiState.Active -> ActiveMedia(state, large, tall, largeArtSize, onPlayPause, onSkipNext, onSkipPrevious)
        }
    }
}

@Composable
private fun ActiveMedia(
    state: MediaUiState.Active,
    large: Boolean,
    tall: Boolean,
    largeArtSize: Dp,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
) {
    if (tall) {
        // Columna estrecha (Música junto a la biblioteca): carátula grande arriba y controles debajo
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Artwork(state.artwork, largeArtSize)
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth()) { TrackText(state, large = false) }
            Spacer(Modifier.height(8.dp))
            ProgressAndControls(state, compact = true, onPlayPause, onSkipNext, onSkipPrevious)
        }
    } else     if (large) {
        // Pestaña Música: carátula a la izquierda ajustada al alto disponible, controles a la derecha
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(state.artwork, largeArtSize)
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                TrackText(state, large = true)
                Spacer(Modifier.height(12.dp))
                ProgressAndControls(state, compact = false, onPlayPause, onSkipNext, onSkipPrevious)
            }
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(state.artwork, 64.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) { TrackText(state, large = false) }
        }
        Spacer(Modifier.height(8.dp))
        ProgressAndControls(state, compact = true, onPlayPause, onSkipNext, onSkipPrevious)
    }
}

@Composable
private fun TrackText(state: MediaUiState.Active, large: Boolean) {
    Text(
        state.title,
        style = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    if (state.artist.isNotBlank()) {
        Text(
            state.artist,
            style = MaterialTheme.typography.bodyLarge,
            color = CarColors.OnSurfaceMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    // Si la app no publica título, el título ya es el nombre de la app: no repetirlo
    if (state.sourceAppName != state.title) {
        Text(
            state.sourceAppName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProgressAndControls(
    state: MediaUiState.Active,
    compact: Boolean,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
) {
    val sideSize = if (compact) 64.dp else 72.dp
    val mainSize = if (compact) 76.dp else 84.dp
    val progress = state.progress
    if (progress != null) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
    Row(Modifier.fillMaxWidth()) {
        Text(state.elapsedText, style = MaterialTheme.typography.labelMedium, color = CarColors.OnSurfaceMuted)
        Spacer(Modifier.weight(1f))
        Text(
            state.durationText ?: stringResource(R.string.media_live),
            style = MaterialTheme.typography.labelMedium,
            color = CarColors.OnSurfaceMuted,
        )
    }
    Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CarIconButton(
            Icons.Filled.SkipPrevious,
            stringResource(R.string.media_previous),
            onSkipPrevious,
            size = sideSize,
            enabled = state.canSkipPrevious,
        )
        CarIconButton(
            if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            stringResource(if (state.isPlaying) R.string.media_pause else R.string.media_play),
            onPlayPause,
            size = mainSize,
            emphasized = true,
        )
        CarIconButton(
            Icons.Filled.SkipNext,
            stringResource(R.string.media_next),
            onSkipNext,
            size = sideSize,
            enabled = state.canSkipNext,
        )
    }
}

/**
 * Versión de una sola fila para el panel estrecho con navegación activa: deja sitio al próximo
 * giro sin obligar a desplazar la pantalla mientras se conduce.
 */
@Composable
private fun MiniPlayer(
    state: MediaUiState.Active,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CarCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(state.artwork, 56.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(state.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (state.artist.isNotBlank()) {
                    Text(
                        state.artist,
                        style = MaterialTheme.typography.labelMedium,
                        color = CarColors.OnSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            CarIconButton(
                if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                stringResource(if (state.isPlaying) R.string.media_pause else R.string.media_play),
                onPlayPause,
                size = 64.dp,
                emphasized = true,
            )
            Spacer(Modifier.width(8.dp))
            CarIconButton(Icons.Filled.SkipNext, stringResource(R.string.media_next), onSkipNext, size = 64.dp, enabled = state.canSkipNext)
        }
        val progress = state.progress
        if (progress != null) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
    }
}

@Composable
private fun Artwork(bitmap: Bitmap?, size: Dp) {
    val shape = RoundedCornerShape(16.dp)
    if (bitmap != null) {
        val image = remember(bitmap) { bitmap.asImageBitmap() }
        Image(
            bitmap = image,
            contentDescription = stringResource(R.string.media_artwork),
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape),
        )
    } else {
        Box(
            modifier = Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(size * 0.5f))
        }
    }
}

@Composable
private fun EmptyMedia(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    action: (@Composable () -> Unit)?,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = CarColors.OnSurfaceMuted)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = CarColors.OnSurfaceMuted)
        }
    }
    if (action != null) {
        Spacer(Modifier.height(12.dp))
        action()
    }
}

/**
 * Deslizar en horizontal más de [SWIPE_THRESHOLD] cambia de canción; doble toque pausa o
 * reanuda. No interfiere con los botones (los toques simples siguen llegando a ellos).
 */
private fun Modifier.mediaGestures(onPlayPause: () -> Unit, onNext: () -> Unit, onPrevious: () -> Unit): Modifier =
    this
        .pointerInput(onNext, onPrevious) {
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = { total = 0f },
                onDragEnd = {
                    val threshold = SWIPE_THRESHOLD.toPx()
                    when {
                        total < -threshold -> onNext()
                        total > threshold -> onPrevious()
                    }
                },
            ) { change, dragAmount ->
                change.consume()
                total += dragAmount
            }
        }
        .pointerInput(onPlayPause) { detectTapGestures(onDoubleTap = { onPlayPause() }) }

private val SWIPE_THRESHOLD = 72.dp
