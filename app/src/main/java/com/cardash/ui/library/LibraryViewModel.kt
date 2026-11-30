package com.cardash.ui.library

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardash.domain.model.BrowseItem
import com.cardash.domain.model.SpotifyConnection
import com.cardash.data.spotify.SpotifyWebApi
import com.cardash.domain.model.CarSettings
import com.cardash.domain.repository.SettingsRepository
import com.cardash.domain.repository.SpotifyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibrarySection(val section: BrowseItem, val items: List<BrowseItem>)

sealed interface LibraryContent {
    data object Loading : LibraryContent
    data object LoadFailed : LibraryContent
    data class Home(val sections: List<LibrarySection>) : LibraryContent
    /** Resultados de búsqueda (Web API): tocar reproduce; las canciones se pueden encolar. */
    data class Search(val query: String, val items: List<BrowseItem>) : LibraryContent
    data object SearchFailed : LibraryContent
    data class Detail(
        val parent: BrowseItem,
        val items: List<BrowseItem>,
        val total: Int,
        val loadingMore: Boolean = false,
    ) : LibraryContent {
        val hasMore: Boolean get() = items.size < total
    }
}

enum class LibraryMessage { PLAYING, QUEUED, FAILED }

data class LibraryUiState(
    val connection: SpotifyConnection = SpotifyConnection.Disconnected,
    val pinnedUris: Set<String> = emptySet(),
    val content: LibraryContent = LibraryContent.Loading,
    val canGoBack: Boolean = false,
    val message: LibraryMessage? = null,
)

/**
 * Navegación por la biblioteca de Spotify al estilo Android Auto: inicio con secciones en fila y
 * una pila de niveles (playlist, álbum...). Los niveles visitados se guardan para que "Atrás" sea
 * instantáneo.
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val spotify: SpotifyRepository,
    private val settings: SettingsRepository,
    private val webApi: SpotifyWebApi,
) : ViewModel() {

    private var home: LibraryContent.Home? = null
    private val levels = mutableListOf<LibraryContent>()
    private val content = MutableStateFlow<LibraryContent>(LibraryContent.Loading)
    private val depth = MutableStateFlow(0)
    private val message = MutableStateFlow<LibraryMessage?>(null)
    private var loadJob: Job? = null
    private var messageJob: Job? = null

    val uiState: StateFlow<LibraryUiState> =
        combine(spotify.connection, content, depth, message, settings.settings) { connection, content, depth, message, s ->
            LibraryUiState(
                connection = connection,
                pinnedUris = s.pinnedPlaylists.map { it.uri }.toSet(),
                content = content,
                canGoBack = depth > 0,
                message = message,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    init {
        // Al (re)conectar se carga el nivel actual; si ya estaba cargado no se repite
        viewModelScope.launch {
            spotify.connection.collect { if (it == SpotifyConnection.Connected) reloadIfNeeded() }
        }
    }

    /** La pantalla se ha mostrado: reintenta la conexión si estaba caída. */
    fun onShown() {
        when (spotify.connection.value) {
            SpotifyConnection.Disconnected, is SpotifyConnection.Failed -> spotify.connect()
            else -> Unit
        }
    }

    fun retry() {
        if (spotify.connection.value == SpotifyConnection.Connected) reload() else spotify.connect()
    }

    /** Toque en una portada: entra si tiene contenido; si no, la reproduce. */
    fun onItemClick(item: BrowseItem) {
        when {
            item.canOpen -> open(item)
            item.playable -> play(item)
        }
    }

    fun back() {
        if (levels.isEmpty()) return
        loadJob?.cancel()
        levels.removeAt(levels.lastIndex)
        depth.value = levels.size
        val previous = levels.lastOrNull() ?: home
        if (previous == null || previous is LibraryContent.Loading || previous is LibraryContent.LoadFailed) reload()
        else content.value = previous
    }

    fun loadMore() {
        val detail = content.value as? LibraryContent.Detail ?: return
        if (!detail.hasMore || detail.loadingMore) return
        setLevel(detail.copy(loadingMore = true))
        loadJob = viewModelScope.launch {
            val page = spotify.children(detail.parent, offset = detail.items.size, limit = DETAIL_PAGE)
            setLevel(
                if (page == null) detail.copy(loadingMore = false)
                else detail.copy(items = detail.items + page.items, total = page.total, loadingMore = false),
            )
        }
    }

    fun play(item: BrowseItem) {
        viewModelScope.launch { show(if (spotify.play(item)) LibraryMessage.PLAYING else LibraryMessage.FAILED) }
    }

    /** Toque en una pista de la lista: reproduce el contenedor desde ella (mantiene el resto como siguiente). */
    fun playTrack(parent: BrowseItem, index: Int, track: BrowseItem) {
        viewModelScope.launch {
            val ok = if (parent.supportsPlayFromIndex) spotify.playFromIndex(parent, index) else spotify.play(track)
            show(if (ok) LibraryMessage.PLAYING else LibraryMessage.FAILED)
        }
    }

    fun queue(track: BrowseItem) {
        viewModelScope.launch { show(if (spotify.queue(track)) LibraryMessage.QUEUED else LibraryMessage.FAILED) }
    }

    suspend fun image(imageUri: String): Bitmap? = spotify.image(imageUri)

    /** Fija o quita una playlist/álbum de los accesos rápidos de Inicio. */
    fun togglePin(item: BrowseItem) {
        viewModelScope.launch {
            settings.update { s ->
                val pinned = s.pinnedPlaylists
                if (pinned.any { it.uri == item.uri }) s.copy(pinnedPlaylists = pinned.filterNot { it.uri == item.uri })
                else s.copy(pinnedPlaylists = (pinned + item).takeLast(CarSettings.MAX_PINNED))
            }
        }
    }

    /** ¿Hay token para buscar? Si no, la pantalla pide el login de Spotify antes de dictar. */
    fun canSearch(): Boolean = webApi.hasValidToken()

    fun onSearchToken(token: String, expiresInSeconds: Int) = webApi.setToken(token, expiresInSeconds)

    /** Busca y muestra los resultados como un nivel más (Atrás vuelve donde estabas). */
    fun search(query: String) {
        if (query.isBlank()) return
        loadJob?.cancel()
        levels.add(LibraryContent.Loading)
        depth.value = levels.size
        content.value = LibraryContent.Loading
        loadJob = viewModelScope.launch {
            val items = webApi.search(query.trim())
            setLevel(if (items == null) LibraryContent.SearchFailed else LibraryContent.Search(query.trim(), items))
        }
    }

    private fun open(item: BrowseItem) {
        loadJob?.cancel()
        levels.add(LibraryContent.Loading)
        depth.value = levels.size
        content.value = LibraryContent.Loading
        loadJob = viewModelScope.launch { setLevel(loadDetail(item)) }
    }

    private fun reloadIfNeeded() {
        val current = content.value
        if (current is LibraryContent.Loading || current is LibraryContent.LoadFailed) reload()
    }

    private fun reload() {
        loadJob?.cancel()
        content.value = LibraryContent.Loading
        val parent = (levels.lastOrNull() as? LibraryContent.Detail)?.parent
        loadJob = viewModelScope.launch {
            when {
                levels.isEmpty() -> {
                    val loaded = loadHome()
                    home = loaded as? LibraryContent.Home
                    content.value = loaded
                }
                parent != null -> setLevel(loadDetail(parent))
                // Un nivel que nunca llegó a cargar: no sabemos qué era, se vuelve al inicio
                else -> {
                    levels.clear()
                    depth.value = 0
                    reload()
                }
            }
        }
    }

    private fun setLevel(level: LibraryContent) {
        if (levels.isEmpty()) return
        levels[levels.lastIndex] = level
        content.value = level
    }

    private suspend fun loadHome(): LibraryContent {
        val sections = spotify.sections() ?: return LibraryContent.LoadFailed
        val loaded = sections.map { section ->
            viewModelScope.async {
                if (!section.hasChildren) null
                else spotify.children(section, offset = 0, limit = SECTION_PAGE)
                    ?.items?.takeIf { it.isNotEmpty() }
                    ?.let { LibrarySection(section, it) }
            }
        }.awaitAll().filterNotNull()
        return if (loaded.isEmpty()) LibraryContent.LoadFailed else LibraryContent.Home(loaded)
    }

    private suspend fun loadDetail(parent: BrowseItem): LibraryContent {
        val page = spotify.children(parent, offset = 0, limit = DETAIL_PAGE) ?: return LibraryContent.LoadFailed
        return LibraryContent.Detail(parent, page.items, page.total)
    }

    private fun show(value: LibraryMessage) {
        messageJob?.cancel()
        message.value = value
        messageJob = viewModelScope.launch {
            delay(MESSAGE_DURATION_MS)
            message.value = null
        }
    }

    companion object {
        const val SECTION_PAGE = 12
        const val DETAIL_PAGE = 50
        const val MESSAGE_DURATION_MS = 2_500L
    }
}
