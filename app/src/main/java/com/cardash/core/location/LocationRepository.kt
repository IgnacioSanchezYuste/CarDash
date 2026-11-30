package com.cardash.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    /** Velocidad del GPS en km/h, o null si el proveedor no la da. */
    val speedKmh: Float?,
    val accuracyMeters: Float,
    val timeMillis: Long,
)

/**
 * Posición del móvil (GPS) mientras CarDash está en primer plano: velocímetro, límites, viaje,
 * dónde aparcaste, tiempo y gasolineras. No pide ubicación en segundo plano: al desconectar el
 * coche se usa la última posición conocida.
 */
@Singleton
class LocationRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val _fix = MutableStateFlow<LocationFix?>(null)
    val fix: StateFlow<LocationFix?> = _fix.asStateFlow()
    private var started = false

    private val listener = LocationListener { location -> _fix.value = location.toFix() }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Empieza a recibir posiciones (1 s). Idempotente; no hace nada sin permiso. */
    @SuppressLint("MissingPermission")
    fun start() {
        if (started || manager == null || !hasPermission()) return
        started = true
        if (_fix.value == null) _fix.value = lastKnown()
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            runCatching {
                if (manager.isProviderEnabled(provider)) {
                    manager.requestLocationUpdates(provider, UPDATE_MS, 0f, listener, Looper.getMainLooper())
                }
            }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { manager?.removeUpdates(listener) }
    }

    /** Mejor posición disponible sin esperar: la última recibida o la última que guarda el sistema. */
    @SuppressLint("MissingPermission")
    fun lastKnown(): LocationFix? {
        _fix.value?.let { return it }
        if (manager == null || !hasPermission()) return null
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.toFix()
    }

    private fun Location.toFix() = LocationFix(
        latitude = latitude,
        longitude = longitude,
        speedKmh = if (hasSpeed()) speed * MS_TO_KMH else null,
        accuracyMeters = if (hasAccuracy()) accuracy else Float.MAX_VALUE,
        timeMillis = time,
    )

    companion object {
        private const val UPDATE_MS = 1_000L
        private const val MS_TO_KMH = 3.6f

        /** Distancia en metros entre dos puntos (haversine). */
        fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
            val r = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLng = Math.toRadians(lng2 - lng1)
            val a = Math.sin(dLat / 2).let { it * it } +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2).let { it * it }
            return 2 * r * Math.asin(Math.sqrt(a))
        }
    }
}
