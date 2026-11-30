package com.cardash.core.time

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Orto y ocaso (algoritmo del NOAA simplificado, error de ~1-2 minutos), para el modo noche
 * automático sin conexión.
 */
object SunCalculator {

    /** Hora local de salida y puesta del sol, o null en día/noche polar. */
    fun sunTimes(date: LocalDate, latitude: Double, longitude: Double, zone: ZoneId): Pair<ZonedDateTime, ZonedDateTime>? {
        val dayOfYear = date.dayOfYear
        val gamma = 2 * Math.PI / 365 * (dayOfYear - 1)
        val eqTime = 229.18 * (0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma) -
            0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma))
        val decl = 0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) - 0.006758 * cos(2 * gamma) +
            0.000907 * sin(2 * gamma) - 0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)
        val latRad = Math.toRadians(latitude)
        // 90.833º: refracción atmosférica + radio del disco solar
        val cosHa = cos(Math.toRadians(90.833)) / (cos(latRad) * cos(decl)) - tan(latRad) * tan(decl)
        if (cosHa < -1 || cosHa > 1) return null
        val ha = Math.toDegrees(acos(cosHa))
        val sunriseUtcMin = 720 - 4 * (longitude + ha) - eqTime
        val sunsetUtcMin = 720 - 4 * (longitude - ha) - eqTime
        val midnightUtc = date.atStartOfDay(ZoneId.of("UTC"))
        return midnightUtc.plusSeconds((sunriseUtcMin * 60).toLong()).withZoneSameInstant(zone) to
            midnightUtc.plusSeconds((sunsetUtcMin * 60).toLong()).withZoneSameInstant(zone)
    }

    /**
     * ¿Es de noche? Con posición usa orto/ocaso; sin ella, de 20:00 a 8:00. En día o noche polar
     * decide por la declinación (verano = día).
     */
    fun isNight(now: ZonedDateTime, latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return now.hour >= 20 || now.hour < 8
        val times = sunTimes(now.toLocalDate(), latitude, longitude, now.zone)
            ?: return isPolarNight(now.toLocalDate(), latitude)
        val (sunrise, sunset) = times
        return now.isBefore(sunrise) || !now.isBefore(sunset)
    }

    private fun isPolarNight(date: LocalDate, latitude: Double): Boolean {
        val northernSummer = date.monthValue in 4..9
        return if (latitude >= 0) !northernSummer else northernSummer
    }
}
