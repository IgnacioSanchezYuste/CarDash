package com.cardash.data.notifications

import com.cardash.domain.model.Maneuver
import com.cardash.domain.model.ParsedNavigation
import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject

/**
 * Extrae el próximo giro de la notificación de navegación de Google Maps.
 *
 * El formato de esa notificación no está documentado y Google lo cambia sin avisar, así que el
 * parser es deliberadamente tolerante:
 *  - busca la distancia y la maniobra en el título o en el cuerpo, sin suponer cuál es cuál;
 *  - si no reconoce nada que parezca navegación, devuelve null (la tarjeta se oculta);
 *  - nunca lanza excepciones: cualquier error inesperado también se traduce en null.
 */
class MapsNotificationParser @Inject constructor() {

    fun parse(snapshot: NotificationSnapshot): ParsedNavigation? =
        try {
            parseInternal(snapshot)
        } catch (_: Exception) {
            null
        }

    private fun parseInternal(snapshot: NotificationSnapshot): ParsedNavigation? {
        if (snapshot.packageName !in NAVIGATION_PACKAGES) return null

        val title = snapshot.title.clean()
        val body = snapshot.text.clean().ifEmpty { snapshot.bigText.clean() }
        if (title.isEmpty() && body.isEmpty()) return null

        val isNavigationCategory = snapshot.category == CATEGORY_NAVIGATION
        // La notificación de navegación es persistente (servicio en primer plano)
        if (!isNavigationCategory && !snapshot.isOngoing) return null

        val normalizedAll = normalize("$title $body")
        if (!isNavigationCategory && EXCLUDED_PHRASES.any { normalizedAll.contains(it) }) return null

        val distanceMatch = DISTANCE_REGEX.find(title) ?: DISTANCE_REGEX.find(body)
        val maneuver = detectManeuver(normalizedAll)
        if (!isNavigationCategory && distanceMatch == null && maneuver == Maneuver.UNKNOWN) return null

        val distance = distanceMatch?.value?.trim()
        val titleRest = stripDistance(title, distance)
        val bodyRest = stripDistance(body, distance)

        // La instrucción es el campo que contiene la maniobra; el otro pasa a ser el detalle
        val (instruction, detail) = when {
            titleRest.isEmpty() -> bodyRest to null
            bodyRest.isEmpty() -> titleRest to null
            titleRest == bodyRest -> titleRest to null
            detectManeuver(normalize(bodyRest)) != Maneuver.UNKNOWN &&
                detectManeuver(normalize(titleRest)) == Maneuver.UNKNOWN -> bodyRest to titleRest
            else -> titleRest to bodyRest
        }

        if (instruction.isEmpty() && distance == null) return null

        val eta = snapshot.subText.clean()
            .takeIf { it.isNotEmpty() && it.any(Char::isDigit) && it != title && it != body }

        return ParsedNavigation(
            distance = distance,
            instruction = instruction,
            detail = detail,
            eta = eta,
            maneuver = maneuver,
        )
    }

    private fun stripDistance(value: String, distance: String?): String {
        if (value.isEmpty()) return value
        val withoutDistance = if (distance != null) value.replaceFirst(distance, " ") else value
        return withoutDistance
            .replace(MULTI_SPACE, " ")
            .trim { it.isWhitespace() || it in SEPARATORS }
    }

    private fun detectManeuver(normalizedText: String): Maneuver =
        MANEUVER_RULES.firstOrNull { (_, regex) -> regex.containsMatchIn(normalizedText) }?.first
            ?: Maneuver.UNKNOWN

    private fun String?.clean(): String =
        this.orEmpty()
            .replace(' ', ' ')
            .replace(' ', ' ')
            .replace(MULTI_SPACE, " ")
            .trim()

    /** Minúsculas y sin tildes, para comparar palabras clave en español e inglés. */
    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(DIACRITICS, "")

    companion object {
        const val MAPS_PACKAGE = "com.google.android.apps.maps"
        const val WAZE_PACKAGE = "com.waze"

        /** Apps de navegación cuya notificación se interpreta (Waze: mismo análisis, mejor esfuerzo). */
        val NAVIGATION_PACKAGES = setOf(MAPS_PACKAGE, WAZE_PACKAGE)

        // Valor de Notification.CATEGORY_NAVIGATION; copiado para no depender de Android en la JVM
        private const val CATEGORY_NAVIGATION = "navigation"

        private const val SEPARATORS = "·•|-–—,:;"
        private val MULTI_SPACE = Regex("\\s+")
        private val DIACRITICS = Regex("\\p{Mn}+")

        // Unidades largas antes que las cortas para que la alternancia no corte "metros" en "m"
        private val DISTANCE_REGEX = Regex(
            "(?<![\\w.,])\\d+(?:[.,]\\d+)?\\s?" +
                "(?:kilómetros|kilometros|kilometers|kilometres|metros|meters|metres|" +
                "millas|miles|feet|pies|yardas|yards|km|mi|ft|yd|m)(?![\\p{L}\\d])",
            RegexOption.IGNORE_CASE,
        )

        // Notificaciones persistentes de Maps que no son navegación
        private val EXCLUDED_PHRASES = listOf(
            "compartiendo ubicacion",
            "compartiendo tu ubicacion",
            "sharing location",
            "sharing your location",
            "descargando",
            "downloading",
            "mapas sin conexion",
            "offline maps",
        )

        // Orden importante: las reglas específicas van antes que "izquierda"/"derecha"/"recto"
        private val MANEUVER_RULES: List<Pair<Maneuver, Regex>> = listOf(
            Maneuver.U_TURN to Regex("cambio de sentido|cambia de sentido|media vuelta|da la vuelta|u-turn|\\bu turn|make a u"),
            Maneuver.ROUNDABOUT to Regex("rotonda|glorieta|roundabout|traffic circle"),
            Maneuver.ARRIVE to Regex("has llegado|llegaras a|tu destino|el destino esta|\\barrive|your destination|destination (is|will be)"),
            Maneuver.EXIT to Regex("toma la salida|coge la salida|\\bsal por|\\bsalida \\d|take (the )?exit|\\bexit \\d|take the ramp|toma el ramal"),
            Maneuver.MERGE to Regex("incorporate|\\bmerge"),
            Maneuver.SLIGHT_LEFT to Regex("ligeramente a la izquierda|suavemente a la izquierda|mantente a la izquierda|carril izquierdo|slight left|keep left|bear left"),
            Maneuver.SLIGHT_RIGHT to Regex("ligeramente a la derecha|suavemente a la derecha|mantente a la derecha|carril derecho|slight right|keep right|bear right"),
            Maneuver.LEFT to Regex("\\bizquierda\\b|\\bleft\\b"),
            Maneuver.RIGHT to Regex("\\bderecha\\b|\\bright\\b"),
            Maneuver.STRAIGHT to Regex("\\bcontinua\\b|\\bsigue\\b|\\brecto\\b|\\bdirigete\\b|\\bstraight\\b|\\bcontinue\\b|\\bhead\\b"),
        )
    }
}
