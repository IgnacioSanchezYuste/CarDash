package com.cardash.data.driving

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract
import com.cardash.core.permissions.PermissionFeature
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class UpcomingEvent(val title: String, val location: String, val beginMillis: Long)

/** Próximo evento del calendario con dirección (para "Llévame"). Solo lectura. */
@Singleton
class CalendarRepository @Inject constructor(@ApplicationContext private val context: Context) {

    fun hasPermission(): Boolean = PermissionFeature.CALENDAR.isGranted(context)

    suspend fun nextEventWithLocation(withinMillis: Long = 12 * 3_600_000L): UpcomingEvent? = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext null
        // Incluye eventos que empezaron hace poco (llegas tarde: aún quieres ir)
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now - 30 * 60_000L)
            ContentUris.appendId(it, now + withinMillis)
        }.build()
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
                null, null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val location = c.getString(1)?.trim().orEmpty()
                    if (location.isEmpty() || c.getInt(3) == 1) continue
                    return@use UpcomingEvent(c.getString(0)?.trim().orEmpty(), location, c.getLong(2))
                }
                null
            }
        }.getOrNull()
    }
}
