package com.cardash.data.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationNavigationRepositoryTest {

    private val repository = NotificationNavigationRepository(MapsNotificationParser())

    private val navSnapshot = NotificationSnapshot(
        packageName = MapsNotificationParser.MAPS_PACKAGE,
        isOngoing = true,
        category = "navigation",
        title = "300 m",
        text = "Gira a la derecha",
        bigText = null,
        subText = null,
    )

    @Test
    fun `publica la instruccion y la borra al retirar la notificacion`() {
        repository.onNotificationPosted("k1", navSnapshot) { null }
        assertEquals("300 m", repository.instruction.value?.parsed?.distance)

        repository.onNotificationRemoved("otra-clave")
        assertNotNull(repository.instruction.value)

        repository.onNotificationRemoved("k1")
        assertNull(repository.instruction.value)
    }

    @Test
    fun `si la misma notificacion deja de parecer navegacion se oculta`() {
        repository.onNotificationPosted("k1", navSnapshot) { null }
        repository.onNotificationPosted("k1", navSnapshot.copy(title = "", text = "")) { null }
        assertNull(repository.instruction.value)
    }

    @Test
    fun `un fallo al cargar el icono no impide mostrar el texto`() {
        repository.onNotificationPosted("k1", navSnapshot) { throw IllegalStateException("icono roto") }
        val instruction = repository.instruction.value
        assertNotNull(instruction)
        assertNull(instruction!!.maneuverIcon)
    }

    @Test
    fun `notificaciones de otras apps se ignoran`() {
        repository.onNotificationPosted("k1", navSnapshot.copy(packageName = "com.spotify.music")) { null }
        assertNull(repository.instruction.value)
    }
}
