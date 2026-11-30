package com.cardash.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PushPin
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.cardash.data.spotify.SpotifyAuthorization
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardash.R
import com.cardash.domain.model.BrowseItem
import com.cardash.domain.model.SpotifyConnection
import com.cardash.domain.model.SpotifyFailure
import com.cardash.ui.components.CarButton
import com.cardash.ui.components.CarIconButton
import com.cardash.ui.theme.CarColors

private val TileArtSize = 136.dp

/** Pestaña Spotify: explorar y reproducir sin salir de CarDash. */
@Composable
fun LibraryScreen(
    onAuthorize: () -> Unit,
    modifier: Modifier = Modifier,
    /** Si no es null, se muestra un botón para volver al reproductor (panel estrecho). */
    onShowPlayer: (() -> Unit)? = null,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onShown() }

    Column(modifier.fillMaxSize()) {
        if (onShowPlayer != null && state.connection != SpotifyConnection.Connected) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                CarIconButton(Icons.Filled.MusicNote, stringResource(R.string.spotify_now_playing), onShowPlayer, size = 64.dp)
            }
        }
        when (val connection = state.connection) {
            SpotifyConnection.Connected -> ConnectedLibrary(state, viewModel, onShowPlayer)
            SpotifyConnection.NeedsAuthorization -> StatusMessage(
                icon = Icons.Filled.Link,
                text = stringResource(R.string.spotify_needs_authorization),
                actionLabel = stringResource(R.string.spotify_authorize),
                onAction = onAuthorize,
            )
            SpotifyConnection.NotInstalled -> StatusMessage(Icons.Filled.LibraryMusic, stringResource(R.string.spotify_not_installed))
            SpotifyConnection.Connecting, SpotifyConnection.Disconnected -> StatusMessage(
                icon = Icons.Filled.LibraryMusic,
                text = stringResource(R.string.spotify_connecting),
                actionLabel = stringResource(R.string.retry),
                onAction = viewModel::retry,
            )
            is SpotifyConnection.Failed -> StatusMessage(
                icon = Icons.Filled.LibraryMusic,
                text = stringResource(connection.reason.message()),
                actionLabel = stringResource(R.string.retry),
                onAction = viewModel::retry,
            )
        }
    }
}

private fun SpotifyFailure.message(): Int = when (this) {
    SpotifyFailure.NOT_LOGGED_IN -> R.string.spotify_not_logged_in
    SpotifyFailure.OFFLINE -> R.string.spotify_offline
    SpotifyFailure.UNSUPPORTED_VERSION -> R.string.spotify_unsupported
    SpotifyFailure.OTHER -> R.string.spotify_failed
}

@Composable
private fun ConnectedLibrary(state: LibraryUiState, viewModel: LibraryViewModel, onShowPlayer: (() -> Unit)?) {
    val content = state.content
    val activity = LocalActivity.current
    // Búsqueda por voz: dictar → buscar. Si no hay token de la Web API, antes el login de Spotify
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(viewModel::search)
    }
    val dictate = {
        runCatching {
            speech.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),
            )
        }
        Unit
    }
    val login = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        SpotifyAuthorization.token(r.resultCode, r.data)?.let { (token, expires) ->
            viewModel.onSearchToken(token, expires)
            dictate()
        }
    }
    TopRow(
        title = when (content) {
            is LibraryContent.Detail -> content.parent.title
            is LibraryContent.Search -> "«${content.query}»"
            else -> stringResource(R.string.tab_library)
        },
        onSearch = {
            if (viewModel.canSearch()) dictate()
            else activity?.let { login.launch(SpotifyAuthorization.loginIntent(it)) }
        },
        canGoBack = state.canGoBack,
        message = state.message,
        onBack = viewModel::back,
        onShowPlayer = onShowPlayer,
    )
    when (content) {
        LibraryContent.Loading -> StatusMessage(Icons.Filled.LibraryMusic, stringResource(R.string.spotify_loading))
        LibraryContent.LoadFailed -> StatusMessage(
            icon = Icons.Filled.LibraryMusic,
            text = stringResource(R.string.spotify_load_failed),
            actionLabel = stringResource(R.string.retry),
            onAction = viewModel::retry,
        )
        is LibraryContent.Home -> HomeSections(content, viewModel)
        is LibraryContent.Detail -> DetailList(content, state.pinnedUris, viewModel)
        is LibraryContent.Search -> SearchList(content, viewModel)
        LibraryContent.SearchFailed -> StatusMessage(
            icon = Icons.Filled.Search,
            text = stringResource(R.string.spotify_search_failed),
            actionLabel = stringResource(R.string.back),
            onAction = viewModel::back,
        )
    }
}

@Composable
private fun TopRow(
    title: String,
    onSearch: () -> Unit,
    canGoBack: Boolean,
    message: LibraryMessage?,
    onBack: () -> Unit,
    onShowPlayer: (() -> Unit)?,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        if (canGoBack) {
            CarIconButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onBack, size = 64.dp)
            Spacer(Modifier.width(12.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (message != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (message == LibraryMessage.FAILED) CarColors.Warning else CarColors.Accent,
                contentColor = if (message == LibraryMessage.FAILED) CarColors.OnWarning else CarColors.OnAccent,
            ) {
                Text(
                    stringResource(
                        when (message) {
                            LibraryMessage.PLAYING -> R.string.spotify_msg_playing
                            LibraryMessage.QUEUED -> R.string.spotify_msg_queued
                            LibraryMessage.FAILED -> R.string.spotify_msg_failed
                        },
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        CarIconButton(Icons.Filled.Search, stringResource(R.string.spotify_search), onSearch, size = 64.dp)
        if (onShowPlayer != null) {
            Spacer(Modifier.width(8.dp))
            CarIconButton(Icons.Filled.MusicNote, stringResource(R.string.spotify_now_playing), onShowPlayer, size = 64.dp)
        }
    }
}

@Composable
private fun HomeSections(content: LibraryContent.Home, viewModel: LibraryViewModel) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 8.dp),
    ) {
        items(content.sections, key = { it.section.id }) { section ->
            Column {
                Text(
                    section.section.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = CarColors.OnSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(section.items, key = { it.id }) { item ->
                        Tile(item, viewModel::image, onClick = { viewModel.onItemClick(item) }, onPlay = { viewModel.play(item) })
                    }
                }
            }
        }
    }
}

/** Portada: tocar entra (o reproduce si no tiene contenido); el botón de play reproduce directamente. */
@Composable
private fun Tile(
    item: BrowseItem,
    loadImage: suspend (String) -> Bitmap?,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    Column(Modifier.width(TileArtSize).clickable(onClick = onClick)) {
        Box {
            SpotifyArtwork(item.imageUri, TileArtSize, loadImage)
            if (item.playable && item.canOpen) {
                CarIconButton(
                    Icons.Filled.PlayArrow,
                    stringResource(R.string.media_play),
                    onPlay,
                    size = 64.dp,
                    emphasized = true,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DetailList(content: LibraryContent.Detail, pinnedUris: Set<String>, viewModel: LibraryViewModel) {
    val parent = content.parent
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(bottom = 8.dp),
    ) {
        if (parent.playable) {
            item(key = "header") {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpotifyArtwork(parent.imageUri, 72.dp, viewModel::image)
                    Spacer(Modifier.width(16.dp))
                    Text(
                        parent.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CarColors.OnSurfaceMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    val pinned = parent.uri in pinnedUris
                    CarIconButton(
                        if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        stringResource(if (pinned) R.string.spotify_unpin else R.string.spotify_pin),
                        { viewModel.togglePin(parent) },
                        size = 64.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    CarButton(Icons.Filled.PlayArrow, stringResource(R.string.spotify_play_all), { viewModel.play(parent) }, emphasized = true)
                }
            }
        }
        itemsIndexed(content.items, key = { index, item -> "$index-${item.id}" }) { index, item ->
            ItemRow(
                item = item,
                loadImage = viewModel::image,
                onClick = { if (item.canOpen) viewModel.onItemClick(item) else viewModel.playTrack(parent, index, item) },
                onQueue = if (item.isTrack) ({ viewModel.queue(item) }) else null,
            )
        }
        if (content.hasMore) {
            item(key = "more") {
                CarButton(
                    Icons.Filled.ExpandMore,
                    stringResource(if (content.loadingMore) R.string.spotify_loading else R.string.spotify_load_more),
                    viewModel::loadMore,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Resultados de búsqueda: tocar reproduce; las canciones tienen además "añadir a la cola". */
@Composable
private fun SearchList(content: LibraryContent.Search, viewModel: LibraryViewModel) {
    if (content.items.isEmpty()) {
        StatusMessage(Icons.Filled.Search, stringResource(R.string.spotify_search_empty))
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(bottom = 8.dp),
    ) {
        items(content.items, key = { it.uri }) { item ->
            ItemRow(
                item = item,
                loadImage = viewModel::image,
                onClick = { viewModel.play(item) },
                onQueue = if (item.isTrack) ({ viewModel.queue(item) }) else null,
            )
        }
    }
}

@Composable
private fun ItemRow(
    item: BrowseItem,
    loadImage: suspend (String) -> Bitmap?,
    onClick: () -> Unit,
    onQueue: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpotifyArtwork(item.imageUri, 56.dp, loadImage)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.subtitle.isNotBlank()) {
                Text(
                    item.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CarColors.OnSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onQueue != null) {
            Spacer(Modifier.width(8.dp))
            CarIconButton(Icons.AutoMirrored.Filled.PlaylistAdd, stringResource(R.string.spotify_add_to_queue), onQueue, size = 64.dp)
        }
    }
}

@Composable
private fun SpotifyArtwork(imageUri: String?, size: Dp, loadImage: suspend (String) -> Bitmap?) {
    val bitmap by produceState<Bitmap?>(null, imageUri) { value = imageUri?.let { loadImage(it) } }
    val shape = RoundedCornerShape(12.dp)
    val current = bitmap
    if (current != null) {
        val image = remember(current) { current.asImageBitmap() }
        Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(shape))
    } else {
        Box(
            Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(size * 0.4f))
        }
    }
}

@Composable
private fun StatusMessage(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(40.dp), tint = CarColors.OnSurfaceMuted)
        Spacer(Modifier.height(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            CarButton(Icons.Filled.Refresh.takeIf { icon != Icons.Filled.Link } ?: Icons.Filled.Link, actionLabel, onAction, emphasized = true)
        }
    }
}
