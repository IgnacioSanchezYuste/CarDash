package com.cardash.data.driving

import com.cardash.core.time.SunCalculator
import com.cardash.domain.model.FuelType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DrivingDataTest {

    @Test
    fun `limites de velocidad de OpenStreetMap`() {
        assertEquals(50, SpeedLimitRepository.parseMaxspeed("50"))
        assertEquals(50, SpeedLimitRepository.parseMaxspeed("ES:urban"))
        assertEquals(120, SpeedLimitRepository.parseMaxspeed("ES:motorway"))
        assertEquals(48, SpeedLimitRepository.parseMaxspeed("30 mph"))
        assertNull(SpeedLimitRepository.parseMaxspeed("none"))
        assertNull(SpeedLimitRepository.parseMaxspeed("signals"))
        val json = """{"elements":[{"tags":{"maxspeed":"signals"}},{"tags":{"highway":"primary","maxspeed":"90"}}]}"""
        assertEquals(90, SpeedLimitRepository.parseResponse(json))
        assertNull(SpeedLimitRepository.parseResponse("{\"elements\":[]}"))
        assertNull(SpeedLimitRepository.parseResponse("no es json"))
    }

    @Test
    fun `tiempo de Open-Meteo`() {
        val w = WeatherRepository.parse("""{"current":{"temperature_2m":12.6,"weather_code":61,"is_day":0}}""")!!
        assertEquals(13, w.temperatureC)
        assertEquals(WeatherKind.RAIN, w.kind)
        assertFalse(w.isDay)
        assertEquals(WeatherKind.FOG, WeatherRepository.kindFor(45))
        assertNull(WeatherRepository.parse("{}"))
    }

    private fun station(lat: Double, lng: Double, price95: Double?, diesel: Double? = null) = FuelStation(
        brand = "B", address = "C/ X", town = "T", latitude = lat, longitude = lng,
        prices = buildMap {
            price95?.let { put(FuelType.GASOLINA_95, it) }
            diesel?.let { put(FuelType.GASOLEO_A, it) }
        },
    )

    @Test
    fun `gasolinera mas barata dentro del radio`() {
        val here = 40.0 to -3.0
        val stations = listOf(
            station(40.01, -3.0, 1.55),
            station(40.02, -3.0, 1.49),
            station(40.03, -3.0, 1.49),
            station(41.0, -3.0, 1.20), // a más de 10 km
            station(40.0, -3.0, null, diesel = 1.40), // no vende gasolina 95
        )
        val offers = FuelRepository.cheapestNear(stations, here.first, here.second, FuelType.GASOLINA_95)
        assertEquals(listOf(1.49, 1.49, 1.55), offers.map { it.price })
        // a igualdad de precio, la más cercana primero
        assertTrue(offers[0].distanceKm < offers[1].distanceKm)
    }

    @Test
    fun `precios y provincias del Ministerio`() {
        assertEquals(1.459, FuelRepository.parsePrice("1,459")!!, 0.0001)
        assertNull(FuelRepository.parsePrice(""))
        val provinces = mapOf("15" to "CORUÑA (A)", "07" to "BALEARS (ILLES)", "45" to "TOLEDO", "01" to "ARABA/ÁLAVA")
        assertEquals("15", FuelRepository.matchProvince("A Coruña", provinces))
        assertEquals("07", FuelRepository.matchProvince("Illes Balears", provinces))
        assertEquals("45", FuelRepository.matchProvince("Toledo", provinces))
        assertEquals("01", FuelRepository.matchProvince("Álava", provinces))
        assertNull(FuelRepository.matchProvince("Madrid", provinces))
    }

    @Test
    fun `orto y ocaso en Madrid`() {
        val zone = ZoneId.of("Europe/Madrid")
        val (sunrise, sunset) = SunCalculator.sunTimes(LocalDate.of(2026, 6, 21), 40.42, -3.70, zone)!!
        // Valores reales: ~06:45 y ~21:48
        assertEquals(6, sunrise.hour)
        assertEquals(21, sunset.hour)
        assertTrue(SunCalculator.isNight(ZonedDateTime.of(2026, 12, 21, 19, 0, 0, 0, zone), 40.42, -3.70))
        assertFalse(SunCalculator.isNight(ZonedDateTime.of(2026, 12, 21, 13, 0, 0, 0, zone), 40.42, -3.70))
        // Sin posición: de 20:00 a 8:00
        assertTrue(SunCalculator.isNight(ZonedDateTime.of(2026, 6, 21, 23, 0, 0, 0, zone), null, null))
    }
}
