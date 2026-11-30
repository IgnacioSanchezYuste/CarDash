package com.cardash.domain.model

import android.graphics.Bitmap

/** Tipo de maniobra deducido del texto; sirve de icono de respaldo si Maps no manda el suyo. */
enum class Maneuver {
    STRAIGHT,
    SLIGHT_LEFT,
    LEFT,
    SLIGHT_RIGHT,
    RIGHT,
    U_TURN,
    ROUNDABOUT,
    EXIT,
    MERGE,
    ARRIVE,
    UNKNOWN,
}

/** Datos de la maniobra extraídos de la notificación de Google Maps, sin dependencias de Android. */
data class ParsedNavigation(
    /** Distancia hasta la maniobra tal como la muestra Maps ("300 m", "1,2 km"), si la hay. */
    val distance: String?,
    /** Texto de la maniobra ("Gira a la derecha hacia Calle Mayor"). */
    val instruction: String,
    /** Texto secundario cuando Maps reparte la información entre título y cuerpo (p. ej. la calle). */
    val detail: String?,
    /** Información de llegada/tiempo restante ("12 min · 4,5 km · 10:42"), si la hay. */
    val eta: String?,
    val maneuver: Maneuver,
)

/** Instrucción lista para mostrar: lo extraído más el icono de maniobra de Maps, si existe. */
data class NavigationInstruction(
    val parsed: ParsedNavigation,
    val maneuverIcon: Bitmap?,
)
