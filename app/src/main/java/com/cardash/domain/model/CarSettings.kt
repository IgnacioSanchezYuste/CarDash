package com.cardash.domain.model

import java.time.LocalDate

enum class NightMode { AUTO, ALWAYS, NEVER }

/** Combustibles de la API de precios del Ministerio (el nombre del campo es el de su JSON). */
enum class FuelType(val apiField: String) {
    GASOLINA_95("Precio Gasolina 95 E5"),
    GASOLINA_98("Precio Gasolina 98 E5"),
    GASOLEO_A("Precio Gasoleo A"),
    GLP("Precio Gases licuados del petróleo"),
}

data class FavoriteContact(val name: String, val number: String)

/** Dispositivo Bluetooth elegido (coche o adaptador OBD). */
data class BtDevice(val address: String, val name: String)

data class ParkingSpot(val latitude: Double, val longitude: Double, val savedAtMillis: Long)

enum class MaintenanceKind { ITV, INSURANCE, OIL, SERVICE, TIRES }

/** Recordatorio de mantenimiento: vence por fecha, por kilómetros o por lo que llegue antes. */
data class MaintenanceItem(val kind: MaintenanceKind, val dueDate: LocalDate?, val dueKm: Int?)

data class CarSettings(
    val car: BtDevice? = null,
    val autoLaunch: Boolean = true,
    val closeOnDisconnect: Boolean = true,
    val keepScreenOn: Boolean = true,
    val nightMode: NightMode = NightMode.AUTO,
    val dndWhileDriving: Boolean = false,
    val readMessagesAloud: Boolean = true,
    val autoReply: Boolean = false,
    val autoReplyText: String = DEFAULT_AUTO_REPLY,
    val speedLimits: Boolean = true,
    val fuelType: FuelType = FuelType.GASOLINA_95,
    val obdDevice: BtDevice? = null,
    val favorites: List<FavoriteContact> = emptyList(),
    val pinnedPlaylists: List<BrowseItem> = emptyList(),
    val maintenance: List<MaintenanceItem> = emptyList(),
    val odometerKm: Int? = null,
    val parking: ParkingSpot? = null,
) {
    companion object {
        const val DEFAULT_AUTO_REPLY = "Voy conduciendo, te contesto en cuanto pueda."
        const val MAX_FAVORITES = 6
        const val MAX_PINNED = 4
    }
}
