package com.cardash.data.settings

import com.cardash.data.spotify.SpotifyWebApi
import com.cardash.data.trips.Trip
import com.cardash.data.trips.TripRepository
import com.cardash.domain.model.BrowseItem
import com.cardash.domain.model.BtDevice
import com.cardash.domain.model.CarSettings
import com.cardash.domain.model.FavoriteContact
import com.cardash.domain.model.FuelType
import com.cardash.domain.model.MaintenanceItem
import com.cardash.domain.model.MaintenanceKind
import com.cardash.domain.model.NightMode
import com.cardash.domain.model.ParkingSpot
import com.cardash.ui.driving.DrivingViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PersistenceTest {

    @Test
    fun `los ajustes sobreviven a guardar y leer`() {
        val s = CarSettings(
            car = BtDevice("AA:BB:CC:DD:EE:FF", "Mi coche"),
            autoLaunch = false,
            nightMode = NightMode.ALWAYS,
            autoReply = true,
            autoReplyText = "Conduciendo",
            fuelType = FuelType.GASOLEO_A,
            obdDevice = BtDevice("11:22:33:44:55:66", "OBDII"),
            favorites = listOf(FavoriteContact("Ana", "+34600000000")),
            pinnedPlaylists = listOf(BrowseItem("p", "spotify:playlist:p", "Mix", "", "spotify:image:x", true, false)),
            maintenance = listOf(MaintenanceItem(MaintenanceKind.ITV, LocalDate.of(2027, 3, 1), null)),
            odometerKm = 123_456,
            parking = ParkingSpot(40.1, -3.2, 99),
        )
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
    }

    @Test
    fun `ajustes corruptos o vacios dan valores por defecto`() {
        assertEquals(CarSettings(), SettingsCodec.decode(null))
        assertEquals(CarSettings(), SettingsCodec.decode("{no es json"))
        assertEquals(NightMode.AUTO, SettingsCodec.decode("""{"nightMode":"RARO"}""").nightMode)
    }

    @Test
    fun `viajes se guardan y calculan medias`() {
        val trip = Trip(startMillis = 0, endMillis = 3_600_000, distanceMeters = 80_000.0, maxSpeedKmh = 120f, fuelLiters = 4.8)
        assertEquals(listOf(trip), TripRepository.decode(TripRepository.encode(listOf(trip))))
        assertEquals(80.0, trip.averageSpeedKmh, 0.001)
        assertEquals(6.0, trip.litersPer100Km!!, 0.001)
    }

    @Test
    fun `mantenimiento avisa con 30 dias o 1000 km`() {
        val today = LocalDate.of(2026, 11, 27)
        val s = CarSettings(
            odometerKm = 99_500,
            maintenance = listOf(
                MaintenanceItem(MaintenanceKind.ITV, today.plusDays(10), null),
                MaintenanceItem(MaintenanceKind.INSURANCE, today.plusDays(90), null),
                MaintenanceItem(MaintenanceKind.OIL, null, 100_000),
            ),
        )
        val due = DrivingViewModel.maintenanceDue(s, today)
        assertEquals(listOf(MaintenanceKind.ITV, MaintenanceKind.OIL), due.map { it.item.kind })
        assertEquals(500, due[1].kmLeft)
    }

    @Test
    fun `busqueda de la Web API de Spotify`() {
        val json = """
            {"tracks":{"items":[{"uri":"spotify:track:1","name":"Yellow","artists":[{"name":"Coldplay"}],
              "album":{"images":[{"url":"https://i.scdn.co/image/big"},{"url":"https://i.scdn.co/image/small"}]}}]},
             "playlists":{"items":[null,{"uri":"spotify:playlist:2","name":"Rock","owner":{"display_name":"Spotify"},"images":[]}]}}
        """.trimIndent()
        val items = SpotifyWebApi.parseSearch(json)
        assertEquals(listOf("spotify:track:1", "spotify:playlist:2"), items.map { it.uri })
        assertEquals("Coldplay", items[0].subtitle)
        assertEquals("spotify:image:small", items[0].imageUri)
    }
}
