package com.cardash.data.spotify

import com.cardash.core.net.Http
import com.cardash.domain.model.BrowseItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Búsqueda con la Web API de Spotify (lo único que App Remote no ofrece). El token lo da el mismo
 * login de Spotify (dura 1 hora); al caducar se vuelve a pedir, normalmente sin pantalla.
 */
@Singleton
class SpotifyWebApi @Inject constructor(@Suppress("unused") private val http: Http) {

    private var token: String? = null
    private var expiresAtMillis = 0L

    fun hasValidToken(): Boolean = token != null && System.currentTimeMillis() < expiresAtMillis - 60_000

    fun setToken(accessToken: String, expiresInSeconds: Int) {
        token = accessToken
        expiresAtMillis = System.currentTimeMillis() + expiresInSeconds * 1000L
    }

    /** Canciones primero, luego playlists, álbumes y artistas. null si falla (sin red o token caducado). */
    suspend fun search(query: String): List<BrowseItem>? = withContext(Dispatchers.IO) {
        val bearer = token?.takeIf { hasValidToken() } ?: return@withContext null
        val url = "https://api.spotify.com/v1/search?type=track,playlist,album,artist&limit=$LIMIT&q=" +
            URLEncoder.encode(query, "UTF-8")
        runCatching {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $bearer")
            }
            try {
                when (connection.responseCode) {
                    200 -> parseSearch(connection.inputStream.bufferedReader().readText())
                    401 -> {
                        expiresAtMillis = 0
                        null
                    }
                    else -> null
                }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    companion object {
        private const val LIMIT = 10

        fun parseSearch(json: String): List<BrowseItem> {
            val root = JSONObject(json)
            val result = mutableListOf<BrowseItem>()
            for ((section, subtitleOf) in listOf<Pair<String, (JSONObject) -> String>>(
                "tracks" to { o -> o.names("artists") },
                "playlists" to { o -> o.optJSONObject("owner")?.optString("display_name").orEmpty() },
                "albums" to { o -> o.names("artists") },
                "artists" to { _ -> "" },
            )) {
                val items = root.optJSONObject(section)?.optJSONArray("items") ?: continue
                for (i in 0 until items.length()) {
                    // La API devuelve null en huecos de playlists borradas
                    val o = items.optJSONObject(i) ?: continue
                    val uri = o.optString("uri").takeIf { it.startsWith("spotify:") } ?: continue
                    val images = o.optJSONArray("images") ?: o.optJSONObject("album")?.optJSONArray("images")
                    result += BrowseItem(
                        id = uri,
                        uri = uri,
                        title = o.optString("name"),
                        subtitle = subtitleOf(o),
                        imageUri = images?.let { arr -> (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("url") }.lastOrNull() }
                            ?.let(::toAppRemoteImage),
                        playable = true,
                        hasChildren = false,
                    )
                }
            }
            return result
        }

        private fun JSONObject.names(key: String): String {
            val arr = optJSONArray(key) ?: return ""
            return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("name") }.joinToString(", ")
        }

        /** https://i.scdn.co/image/ab67… → spotify:image:ab67… (lo que entiende App Remote). */
        fun toAppRemoteImage(url: String): String? =
            url.substringAfterLast("/image/", "").takeIf { it.isNotBlank() }?.let { "spotify:image:$it" }
    }
}
