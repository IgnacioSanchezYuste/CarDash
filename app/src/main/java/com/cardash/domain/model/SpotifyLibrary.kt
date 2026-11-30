package com.cardash.domain.model

/**
 * Elemento navegable de la biblioteca de Spotify (sección, playlist, álbum, pista, episodio...).
 * Es una copia de ListItem del SDK para que la UI y los tests no dependan de él.
 */
data class BrowseItem(
    val id: String,
    val uri: String,
    val title: String,
    val subtitle: String,
    /** Identificador de imagen de Spotify (se resuelve con SpotifyRepository.image). */
    val imageUri: String?,
    val playable: Boolean,
    val hasChildren: Boolean,
) {
    val isTrack: Boolean get() = uri.startsWith("spotify:track:")

    /**
     * Se puede entrar a ver su contenido. Spotify marca las playlists y álbumes como
     * hasChildren=false, pero sí devuelve sus pistas al pedirlas.
     */
    val canOpen: Boolean
        get() = hasChildren || CONTAINER_PREFIXES.any { uri.startsWith(it) }

    /** Contenedor cuya lista de pistas se puede reproducir desde una posición (skipToIndex). */
    val supportsPlayFromIndex: Boolean
        get() = uri.startsWith("spotify:playlist:") || uri.startsWith("spotify:album:")

    private companion object {
        val CONTAINER_PREFIXES = listOf("spotify:playlist:", "spotify:album:", "spotify:artist:", "spotify:show:")
    }
}

data class BrowsePage(val items: List<BrowseItem>, val total: Int)

sealed interface SpotifyConnection {
    /** Spotify no está instalado. */
    data object NotInstalled : SpotifyConnection

    data object Disconnected : SpotifyConnection
    data object Connecting : SpotifyConnection

    /** Falta que el usuario autorice a CarDash en Spotify (solo la primera vez). */
    data object NeedsAuthorization : SpotifyConnection
    data object Connected : SpotifyConnection
    data class Failed(val reason: SpotifyFailure) : SpotifyConnection
}

enum class SpotifyFailure {
    /** No hay sesión iniciada en la app de Spotify. */
    NOT_LOGGED_IN,

    /** Spotify está en modo sin conexión. */
    OFFLINE,

    /** La versión de Spotify instalada no admite el control remoto. */
    UNSUPPORTED_VERSION,
    OTHER,
}
