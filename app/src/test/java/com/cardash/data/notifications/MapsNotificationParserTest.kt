package com.cardash.data.notifications

import com.cardash.domain.model.Maneuver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MapsNotificationParserTest {

    private val parser = MapsNotificationParser()

    private fun maps(
        title: String? = null,
        text: String? = null,
        bigText: String? = null,
        subText: String? = null,
        ongoing: Boolean = true,
        category: String? = "navigation",
        packageName: String = MapsNotificationParser.MAPS_PACKAGE,
    ) = NotificationSnapshot(packageName, ongoing, category, title, text, bigText, subText)

    // --- Formatos habituales ---

    @Test
    fun `distancia en titulo e instruccion en cuerpo (espanol)`() {
        val result = parser.parse(
            maps(title = "300 m", text = "Gira a la derecha hacia Calle Mayor", subText = "12 min · 4,5 km · 10:42"),
        )!!
        assertEquals("300 m", result.distance)
        assertEquals("Gira a la derecha hacia Calle Mayor", result.instruction)
        assertNull(result.detail)
        assertEquals("12 min · 4,5 km · 10:42", result.eta)
        assertEquals(Maneuver.RIGHT, result.maneuver)
    }

    @Test
    fun `instruccion en titulo y distancia en cuerpo (ingles)`() {
        val result = parser.parse(maps(title = "Turn left onto Main St", text = "0.5 mi"))!!
        assertEquals("0.5 mi", result.distance)
        assertEquals("Turn left onto Main St", result.instruction)
        assertEquals(Maneuver.LEFT, result.maneuver)
    }

    @Test
    fun `distancia mezclada con la maniobra y calle en el otro campo`() {
        val result = parser.parse(maps(title = "Calle de Alcalá", text = "200 m · Toma la salida 12"))!!
        assertEquals("200 m", result.distance)
        assertEquals("Toma la salida 12", result.instruction)
        assertEquals("Calle de Alcalá", result.detail)
        assertEquals(Maneuver.EXIT, result.maneuver)
    }

    @Test
    fun `distancia y maniobra en el mismo titulo`() {
        val result = parser.parse(maps(title = "150 m - Gira a la izquierda", text = null))!!
        assertEquals("150 m", result.distance)
        assertEquals("Gira a la izquierda", result.instruction)
        assertEquals(Maneuver.LEFT, result.maneuver)
    }

    @Test
    fun `usa bigText si no hay texto`() {
        val result = parser.parse(maps(title = "1,2 km", text = null, bigText = "Continúa por A-6"))!!
        assertEquals("1,2 km", result.distance)
        assertEquals("Continúa por A-6", result.instruction)
        assertEquals(Maneuver.STRAIGHT, result.maneuver)
    }

    @Test
    fun `espacios no separables en la distancia se normalizan`() {
        val result = parser.parse(maps(title = "300 m", text = "Gira a la derecha"))!!
        assertEquals("300 m", result.distance)
    }

    // --- Distancias ---

    @Test
    fun `reconoce unidades largas`() {
        assertEquals("300 metros", parser.parse(maps(title = "300 metros", text = "Gira a la derecha"))!!.distance)
        assertEquals("2 miles", parser.parse(maps(title = "2 miles", text = "Keep right"))!!.distance)
        assertEquals("500 ft", parser.parse(maps(title = "500 ft", text = "Turn right"))!!.distance)
    }

    @Test
    fun `minutos no se confunden con metros`() {
        val result = parser.parse(maps(title = "12 min", text = "Continúa recto"))!!
        assertNull(result.distance)
        assertEquals(Maneuver.STRAIGHT, result.maneuver)
    }

    // --- Maniobras ---

    @Test
    fun `rotonda tiene prioridad sobre salida`() {
        val result = parser.parse(maps(title = "400 m", text = "En la rotonda, toma la segunda salida"))!!
        assertEquals(Maneuver.ROUNDABOUT, result.maneuver)
    }

    @Test
    fun `giro ligero tiene prioridad sobre giro normal`() {
        assertEquals(Maneuver.SLIGHT_RIGHT, parser.parse(maps(title = "100 m", text = "Gira ligeramente a la derecha"))!!.maneuver)
        assertEquals(Maneuver.SLIGHT_LEFT, parser.parse(maps(title = "100 m", text = "Keep left at the fork"))!!.maneuver)
    }

    @Test
    fun `cambio de sentido, incorporacion y llegada`() {
        assertEquals(Maneuver.U_TURN, parser.parse(maps(title = "50 m", text = "Cambio de sentido"))!!.maneuver)
        assertEquals(Maneuver.MERGE, parser.parse(maps(title = "800 m", text = "Incorpórate a M-30"))!!.maneuver)
        val arrive = parser.parse(maps(title = "Has llegado a tu destino", text = null))!!
        assertEquals(Maneuver.ARRIVE, arrive.maneuver)
        assertNull(arrive.distance)
    }

    @Test
    fun `maniobra desconocida con categoria de navegacion se muestra igual`() {
        val result = parser.parse(maps(title = "Buscando GPS…", text = null))!!
        assertEquals("Buscando GPS…", result.instruction)
        assertEquals(Maneuver.UNKNOWN, result.maneuver)
    }

    // --- Detección de navegación sin categoría (versiones de Maps que no la ponen) ---

    @Test
    fun `sin categoria pero persistente y con distancia se acepta`() {
        val result = parser.parse(maps(title = "250 m", text = "Gira a la derecha", category = null))
        assertNotNull(result)
    }

    @Test
    fun `sin categoria y sin pistas de navegacion se descarta`() {
        assertNull(parser.parse(maps(title = "Google Maps", text = "Toca para volver", category = null)))
    }

    // --- Lo que no es navegación ---

    @Test
    fun `otra app se ignora`() {
        assertNull(parser.parse(maps(title = "300 m", text = "Gira a la derecha", packageName = "com.example.other")))
    }

    @Test
    fun `Waze se interpreta con el mismo analisis`() {
        val parsed = parser.parse(maps(title = "300 m", text = "Gira a la derecha", packageName = MapsNotificationParser.WAZE_PACKAGE))
        assertEquals("300 m", parsed?.distance)
    }

    @Test
    fun `notificacion no persistente y sin categoria se ignora`() {
        assertNull(parser.parse(maps(title = "300 m", text = "Gira a la derecha", ongoing = false, category = null)))
    }

    @Test
    fun `compartir ubicacion y descargas no son navegacion`() {
        assertNull(parser.parse(maps(title = "Compartiendo ubicación en tiempo real", text = "Con Ana · 1 h restante", category = null)))
        assertNull(parser.parse(maps(title = "Descargando mapa sin conexión", text = "45 MB de 120 MB", category = null)))
    }

    @Test
    fun `titulo y texto vacios devuelven null`() {
        assertNull(parser.parse(maps(title = "  ", text = null)))
        assertNull(parser.parse(maps(title = null, text = null, bigText = null)))
    }

    // --- Robustez ---

    @Test
    fun `eta sin numeros se descarta`() {
        val result = parser.parse(maps(title = "300 m", text = "Gira a la derecha", subText = "Google Maps"))!!
        assertNull(result.eta)
    }

    @Test
    fun `entradas extranas no lanzan excepciones`() {
        val weird = listOf(
            maps(title = "·", text = "—"),
            maps(title = "m", text = "km"),
            maps(title = "999999999999999999999 km", text = "\u0000￿"),
            maps(title = "Gira ".repeat(5_000), text = "300 m".repeat(1_000)),
            maps(title = "(?:[regex", text = "\\Q\\E$1"),
        )
        weird.forEach { parser.parse(it) } // Solo comprobamos que no lanza
    }
}
