package com.cardash.data.driving

import com.cardash.core.net.Http
import org.json.JSONObject
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class WeatherKind { CLEAR, CLOUDY, FOG, RAIN, SNOW, STORM }

data class Weather(val temperatureC: Int, val kind: WeatherKind, val isDay: Boolean)

/** Tiempo actual con Open-Meteo (gratis, sin cuenta). La posición se redondea a ~1 km. */
@Singleton
class WeatherRepository @Inject constructor(private val http: Http) {

    suspend fun current(latitude: Double, longitude: Double): Weather? {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,weather_code,is_day",
            latitude, longitude,
        )
        return http.getText(url)?.let(::parse)
    }

    companion object {
        fun parse(json: String): Weather? = runCatching {
            val current = JSONObject(json).getJSONObject("current")
            Weather(
                temperatureC = Math.round(current.getDouble("temperature_2m")).toInt(),
                kind = kindFor(current.optInt("weather_code", 0)),
                isDay = current.optInt("is_day", 1) == 1,
            )
        }.getOrNull()

        /** Códigos WMO de Open-Meteo agrupados en lo que interesa al conducir. */
        fun kindFor(code: Int): WeatherKind = when (code) {
            0, 1 -> WeatherKind.CLEAR
            2, 3 -> WeatherKind.CLOUDY
            45, 48 -> WeatherKind.FOG
            in 51..67, in 80..82 -> WeatherKind.RAIN
            in 71..77, 85, 86 -> WeatherKind.SNOW
            in 95..99 -> WeatherKind.STORM
            else -> WeatherKind.CLOUDY
        }
    }
}
