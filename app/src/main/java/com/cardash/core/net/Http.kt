package com.cardash.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cliente HTTP mínimo (HttpURLConnection, sin dependencias). Solo lo usan los servicios públicos
 * sin cuenta: OpenStreetMap (límites), Open-Meteo (tiempo) y el Ministerio (gasolineras).
 * Nunca lanza: devuelve null si no hay red o el servidor falla.
 */
@Singleton
class Http @Inject constructor() {

    suspend fun getText(url: String, timeoutMs: Int = 10_000): String? =
        withStream(url, timeoutMs) { it.bufferedReader(Charsets.UTF_8).readText() }

    suspend fun <T> withStream(url: String, timeoutMs: Int = 15_000, read: (InputStream) -> T): T? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs * 3
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                if (connection.responseCode !in 200..299) null else connection.inputStream.use(read)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    private companion object {
        const val USER_AGENT = "CarDash/0.2 (Android)"
    }
}
