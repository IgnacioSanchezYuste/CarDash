package com.cardash.core.system

import android.os.SystemClock
import com.cardash.domain.repository.ElapsedClock
import javax.inject.Inject

class SystemElapsedClock @Inject constructor() : ElapsedClock {
    override fun now(): Long = SystemClock.elapsedRealtime()
}
