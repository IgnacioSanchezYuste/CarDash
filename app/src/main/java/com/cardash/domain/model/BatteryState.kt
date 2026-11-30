package com.cardash.domain.model

data class BatteryState(
    /** Porcentaje 0..100, o null si el sistema aún no lo ha comunicado. */
    val percent: Int?,
    val isCharging: Boolean,
)
