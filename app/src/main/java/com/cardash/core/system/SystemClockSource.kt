package com.cardash.core.system

import android.content.Context
import android.text.format.DateFormat
import com.cardash.domain.repository.ClockSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject

class SystemClockSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : ClockSource {

    override val ticks: Flow<LocalDateTime> = flow {
        while (true) {
            val now = LocalDateTime.now()
            emit(now)
            // Despertar justo al empezar el minuto siguiente (con un margen pequeño)
            val nextMinute = now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
            delay(ChronoUnit.MILLIS.between(now, nextMinute).coerceAtLeast(0) + 50)
        }
    }

    override fun is24HourFormat(): Boolean = DateFormat.is24HourFormat(context)
}
