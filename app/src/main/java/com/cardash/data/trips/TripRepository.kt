package com.cardash.data.trips

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class Trip(
    val startMillis: Long,
    val endMillis: Long,
    val distanceMeters: Double,
    val maxSpeedKmh: Float,
    /** Litros consumidos según el OBD-II, si estaba conectado. */
    val fuelLiters: Double?,
) {
    val durationMillis: Long get() = (endMillis - startMillis).coerceAtLeast(0)
    val averageSpeedKmh: Double
        get() = if (durationMillis <= 0) 0.0 else distanceMeters / 1000.0 / (durationMillis / 3_600_000.0)
    val litersPer100Km: Double?
        get() = fuelLiters?.takeIf { distanceMeters > 1_000 }?.let { it / (distanceMeters / 100_000.0) }
}

/** Diario de viajes (los últimos [MAX_TRIPS]), guardado en DataStore. */
@Singleton
class TripRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val trips: Flow<List<Trip>> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { decode(it[KEY]) }

    suspend fun add(trip: Trip) {
        dataStore.edit { prefs -> prefs[KEY] = encode((listOf(trip) + decode(prefs[KEY])).take(MAX_TRIPS)) }
    }

    suspend fun clear() {
        dataStore.edit { it.remove(KEY) }
    }

    companion object {
        const val MAX_TRIPS = 100
        private val KEY = stringPreferencesKey("trips_json")

        fun encode(trips: List<Trip>): String = JSONArray(
            trips.map {
                JSONObject().put("s", it.startMillis).put("e", it.endMillis).put("d", it.distanceMeters)
                    .put("v", it.maxSpeedKmh.toDouble()).putOpt("f", it.fuelLiters)
            },
        ).toString()

        fun decode(raw: String?): List<Trip> {
            if (raw.isNullOrBlank()) return emptyList()
            val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                Trip(
                    startMillis = o.optLong("s"),
                    endMillis = o.optLong("e"),
                    distanceMeters = o.optDouble("d", 0.0),
                    maxSpeedKmh = o.optDouble("v", 0.0).toFloat(),
                    fuelLiters = if (o.has("f")) o.optDouble("f") else null,
                )
            }
        }
    }
}
