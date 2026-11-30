package com.cardash.data.settings

import com.cardash.domain.model.BrowseItem
import com.cardash.domain.model.BtDevice
import com.cardash.domain.model.CarSettings
import com.cardash.domain.model.FavoriteContact
import com.cardash.domain.model.FuelType
import com.cardash.domain.model.MaintenanceItem
import com.cardash.domain.model.MaintenanceKind
import com.cardash.domain.model.NightMode
import com.cardash.domain.model.ParkingSpot
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Serializa los ajustes a JSON (se guardan en una sola clave de DataStore). Tolerante: un campo
 * ausente o corrupto toma su valor por defecto en vez de perder todos los ajustes.
 */
object SettingsCodec {

    fun encode(s: CarSettings): String = JSONObject().apply {
        s.car?.let { put("car", it.toJson()) }
        put("autoLaunch", s.autoLaunch)
        put("closeOnDisconnect", s.closeOnDisconnect)
        put("keepScreenOn", s.keepScreenOn)
        put("nightMode", s.nightMode.name)
        put("dnd", s.dndWhileDriving)
        put("readAloud", s.readMessagesAloud)
        put("autoReply", s.autoReply)
        put("autoReplyText", s.autoReplyText)
        put("speedLimits", s.speedLimits)
        put("fuelType", s.fuelType.name)
        s.obdDevice?.let { put("obd", it.toJson()) }
        put("favorites", JSONArray(s.favorites.map { JSONObject().put("name", it.name).put("number", it.number) }))
        put("pinned", JSONArray(s.pinnedPlaylists.map { it.toJson() }))
        put(
            "maintenance",
            JSONArray(
                s.maintenance.map { m ->
                    JSONObject().put("kind", m.kind.name)
                        .putOpt("date", m.dueDate?.toString())
                        .putOpt("km", m.dueKm)
                },
            ),
        )
        s.odometerKm?.let { put("odometer", it) }
        s.parking?.let {
            put("parking", JSONObject().put("lat", it.latitude).put("lng", it.longitude).put("at", it.savedAtMillis))
        }
    }.toString()

    fun decode(raw: String?): CarSettings {
        if (raw.isNullOrBlank()) return CarSettings()
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return CarSettings()
        val d = CarSettings()
        return CarSettings(
            car = o.optJSONObject("car")?.toBtDevice(),
            autoLaunch = o.optBoolean("autoLaunch", d.autoLaunch),
            closeOnDisconnect = o.optBoolean("closeOnDisconnect", d.closeOnDisconnect),
            keepScreenOn = o.optBoolean("keepScreenOn", d.keepScreenOn),
            nightMode = enumOr(o.optString("nightMode"), d.nightMode),
            dndWhileDriving = o.optBoolean("dnd", d.dndWhileDriving),
            readMessagesAloud = o.optBoolean("readAloud", d.readMessagesAloud),
            autoReply = o.optBoolean("autoReply", d.autoReply),
            autoReplyText = o.optString("autoReplyText").ifBlank { d.autoReplyText },
            speedLimits = o.optBoolean("speedLimits", d.speedLimits),
            fuelType = enumOr(o.optString("fuelType"), d.fuelType),
            obdDevice = o.optJSONObject("obd")?.toBtDevice(),
            favorites = o.optJSONArray("favorites").objects().mapNotNull { f ->
                val number = f.optString("number")
                if (number.isBlank()) null else FavoriteContact(f.optString("name").ifBlank { number }, number)
            },
            pinnedPlaylists = o.optJSONArray("pinned").objects().mapNotNull { it.toBrowseItem() },
            maintenance = o.optJSONArray("maintenance").objects().mapNotNull { m ->
                val kind = runCatching { MaintenanceKind.valueOf(m.optString("kind")) }.getOrNull() ?: return@mapNotNull null
                MaintenanceItem(
                    kind = kind,
                    dueDate = m.optString("date").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                    dueKm = if (m.has("km")) m.optInt("km") else null,
                )
            },
            odometerKm = if (o.has("odometer")) o.optInt("odometer") else null,
            parking = o.optJSONObject("parking")?.let {
                ParkingSpot(it.optDouble("lat"), it.optDouble("lng"), it.optLong("at"))
            }?.takeIf { !it.latitude.isNaN() && !it.longitude.isNaN() },
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        runCatching { enumValueOf<E>(name.orEmpty()) }.getOrDefault(default)

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun BtDevice.toJson() = JSONObject().put("address", address).put("name", name)

    private fun JSONObject.toBtDevice(): BtDevice? {
        val address = optString("address")
        return if (address.isBlank()) null else BtDevice(address, optString("name").ifBlank { address })
    }

    private fun BrowseItem.toJson() = JSONObject()
        .put("id", id).put("uri", uri).put("title", title).put("subtitle", subtitle)
        .putOpt("image", imageUri).put("playable", playable).put("children", hasChildren)

    private fun JSONObject.toBrowseItem(): BrowseItem? {
        val uri = optString("uri")
        if (uri.isBlank()) return null
        return BrowseItem(
            id = optString("id").ifBlank { uri },
            uri = uri,
            title = optString("title"),
            subtitle = optString("subtitle"),
            imageUri = optString("image").takeIf { it.isNotBlank() },
            playable = optBoolean("playable", true),
            hasChildren = optBoolean("children", false),
        )
    }
}
