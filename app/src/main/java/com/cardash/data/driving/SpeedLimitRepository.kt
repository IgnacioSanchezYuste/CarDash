package com.cardash.data.driving

import com.cardash.core.net.Http
import org.json.JSONObject
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/** Límite de velocidad de la vía en la que estás, según OpenStreetMap (servidor Overpass). */
@Singleton
class SpeedLimitRepository @Inject constructor(private val http: Http) {

    suspend fun limitAt(latitude: Double, longitude: Double): Int? {
        val query = "[out:json][timeout:8];way(around:20,$latitude,$longitude)[highway][maxspeed];out tags 3;"
        val body = http.getText("$OVERPASS?data=" + URLEncoder.encode(query, "UTF-8"), timeoutMs = 8_000) ?: return null
        return parseResponse(body)
    }

    companion object {
        private const val OVERPASS = "https://overpass-api.de/api/interpreter"

        // Límites genéricos de España cuando OSM usa códigos en vez de números
        private val ZONE_LIMITS = mapOf(
            "es:urban" to 50, "es:zone30" to 30, "es:zone20" to 20, "es:rural" to 90,
            "es:trunk" to 100, "es:motorway" to 120, "es:living_street" to 20,
        )

        /** Interpreta un valor maxspeed de OSM: "50", "ES:urban", "30 mph"... null si no es un límite. */
        fun parseMaxspeed(raw: String?): Int? {
            val value = raw?.trim()?.lowercase() ?: return null
            ZONE_LIMITS[value]?.let { return it }
            val number = Regex("""^(\d{1,3})\s*(mph|km/h|kmh)?$""").find(value) ?: return null
            val n = number.groupValues[1].toInt()
            return if (number.groupValues[2] == "mph") Math.round(n * 1.609f) else n
        }

        /** El primer límite válido de la respuesta de Overpass (la vía más cercana suele ir primero). */
        fun parseResponse(json: String): Int? = runCatching {
            val elements = JSONObject(json).optJSONArray("elements") ?: return null
            (0 until elements.length()).firstNotNullOfOrNull { i ->
                parseMaxspeed(elements.optJSONObject(i)?.optJSONObject("tags")?.optString("maxspeed"))
            }
        }.getOrNull()
    }
}
