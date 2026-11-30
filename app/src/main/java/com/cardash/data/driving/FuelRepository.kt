package com.cardash.data.driving

import android.content.Context
import android.location.Geocoder
import android.util.JsonReader
import android.util.JsonToken
import com.cardash.core.location.LocationRepository
import com.cardash.core.net.Http
import com.cardash.domain.model.FuelType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.InputStreamReader
import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class FuelStation(
    val brand: String,
    val address: String,
    val town: String,
    val latitude: Double,
    val longitude: Double,
    val prices: Map<FuelType, Double>,
)

data class FuelOffer(val station: FuelStation, val price: Double, val distanceKm: Double)

/**
 * Precios de las gasolineras de España (datos abiertos del Ministerio para la Transición
 * Ecológica, se actualizan cada media hora). Se descarga solo la provincia en la que estás
 * (unos cientos de KB) y se guarda en memoria durante el día.
 */
@Singleton
class FuelRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: Http,
) {
    private var provinces: Map<String, String>? = null
    private var cacheKey: String? = null
    private var cache: List<FuelStation> = emptyList()

    suspend fun stationsNear(latitude: Double, longitude: Double): List<FuelStation> {
        val provinceId = provinceIdFor(latitude, longitude)
        val key = "${LocalDate.now()}-${provinceId ?: "ES"}"
        if (key == cacheKey && cache.isNotEmpty()) return cache
        val url = if (provinceId != null) "$BASE/EstacionesTerrestres/FiltroProvincia/$provinceId" else "$BASE/EstacionesTerrestres/"
        val stations = http.withStream(url, timeoutMs = 20_000) { parseStations(it) }.orEmpty()
        if (stations.isNotEmpty()) {
            cache = stations
            cacheKey = key
        }
        return stations
    }

    private suspend fun provinceIdFor(latitude: Double, longitude: Double): String? {
        val name = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale("es", "ES")).getFromLocation(latitude, longitude, 1)?.firstOrNull()?.subAdminArea
            }.getOrNull()
        } ?: return null
        val list = provinces ?: http.withStream("$BASE/Listados/Provincias/") { parseProvinces(it) }?.also { provinces = it } ?: return null
        return matchProvince(name, list)
    }

    companion object {
        private const val BASE = "https://sedeaplicaciones.minetur.gob.es/ServiciosRESTCarburantes/PreciosCarburantes"

        /** Las más baratas en [radiusKm] para [fuel], de menor a mayor precio (a igualdad, la más cercana). */
        fun cheapestNear(
            stations: List<FuelStation>,
            latitude: Double,
            longitude: Double,
            fuel: FuelType,
            radiusKm: Double = 10.0,
            limit: Int = 20,
        ): List<FuelOffer> = stations.mapNotNull { s ->
            val price = s.prices[fuel] ?: return@mapNotNull null
            val km = LocationRepository.distanceMeters(latitude, longitude, s.latitude, s.longitude) / 1000
            if (km > radiusKm) null else FuelOffer(s, price, km)
        }.sortedWith(compareBy({ it.price }, { it.distanceKm })).take(limit)

        /** "1,459" → 1.459 (la API usa coma decimal y cadena vacía si no vende ese combustible). */
        fun parsePrice(raw: String?): Double? = raw?.trim()?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 }

        fun normalize(name: String): String =
            Normalizer.normalize(name, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
                .uppercase(Locale.ROOT).replace(Regex("[^A-Z ]"), " ").replace(Regex("\\s+"), " ").trim()

        /**
         * Encuentra el ID de provincia a partir del nombre del geocodificador ("A Coruña",
         * "Valencia", "Illes Balears"...). La API usa "CORUÑA (A)", "BALEARS (ILLES)",
         * "ARABA/ÁLAVA"...: se comparan todas las palabras en cualquier orden.
         */
        fun matchProvince(geocoderName: String, provinces: Map<String, String>): String? {
            val wanted = normalize(geocoderName).split(' ').filter { it.length > 1 }.toSet()
            if (wanted.isEmpty()) return null
            return provinces.entries.firstOrNull { (_, apiName) ->
                val words = normalize(apiName).split(' ').filter { it.length > 1 }.toSet()
                words.isNotEmpty() && (wanted.containsAll(words) || words.containsAll(wanted))
            }?.key
        }

        /** Lista de provincias: ID → nombre. */
        fun parseProvinces(input: InputStream): Map<String, String> {
            val result = mutableMapOf<String, String>()
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                r.beginArray()
                while (r.hasNext()) {
                    var id: String? = null
                    var name: String? = null
                    r.beginObject()
                    while (r.hasNext()) {
                        when (r.nextName()) {
                            "IDPovincia", "IDProvincia" -> id = r.nextStringOrNull()
                            "Provincia" -> name = r.nextStringOrNull()
                            else -> r.skipValue()
                        }
                    }
                    r.endObject()
                    if (id != null && name != null) result[id] = name
                }
                r.endArray()
            }
            return result
        }

        /** Lee la lista de estaciones en streaming (el JSON nacional pesa ~10 MB). */
        fun parseStations(input: InputStream): List<FuelStation> {
            val stations = mutableListOf<FuelStation>()
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() != "ListaEESSPrecio") {
                        r.skipValue()
                        continue
                    }
                    r.beginArray()
                    while (r.hasNext()) readStation(r)?.let(stations::add)
                    r.endArray()
                }
                r.endObject()
            }
            return stations
        }

        private fun readStation(r: JsonReader): FuelStation? {
            val fields = mutableMapOf<String, String>()
            r.beginObject()
            while (r.hasNext()) {
                val name = r.nextName()
                fields[name] = r.nextStringOrNull() ?: ""
            }
            r.endObject()
            val lat = parsePrice(fields["Latitud"]) ?: fields["Latitud"]?.replace(',', '.')?.toDoubleOrNull() ?: return null
            val lng = fields["Longitud (WGS84)"]?.replace(',', '.')?.toDoubleOrNull() ?: return null
            val prices = FuelType.entries.mapNotNull { type -> parsePrice(fields[type.apiField])?.let { type to it } }.toMap()
            if (prices.isEmpty()) return null
            return FuelStation(
                brand = fields["Rótulo"].orEmpty().trim(),
                address = fields["Dirección"].orEmpty().trim(),
                town = fields["Localidad"].orEmpty().trim(),
                latitude = lat,
                longitude = lng,
                prices = prices,
            )
        }

        private fun JsonReader.nextStringOrNull(): String? =
            if (peek() == JsonToken.NULL) {
                nextNull()
                null
            } else {
                nextString()
            }
    }
}
