package com.cardash.domain.repository

import android.graphics.Bitmap
import com.cardash.domain.model.BatteryState
import com.cardash.domain.model.BrowseItem
import com.cardash.domain.model.BrowsePage
import com.cardash.domain.model.CarSettings
import com.cardash.domain.model.SpotifyConnection
import com.cardash.domain.model.MediaState
import com.cardash.domain.model.NavigationInstruction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDateTime

interface MediaRepository {
    val state: StateFlow<MediaState>

    /** Empieza a seguir las sesiones multimedia. Es idempotente; reintenta si antes faltaba el permiso. */
    fun start()

    fun play()
    fun pause()
    fun skipNext()
    fun skipPrevious()
}

/**
 * Control directo de la app de Spotify (App Remote): explorar, reproducir y encolar sin salir de
 * CarDash. Las operaciones devuelven null/false si no hay conexión o Spotify las rechaza.
 */
interface SpotifyRepository {
    val connection: StateFlow<SpotifyConnection>

    /** Conecta sin mostrar ninguna pantalla. Idempotente; si falta autorización pasa a NeedsAuthorization. */
    fun connect()

    /** Resultado del login de Spotify lanzado desde la Activity. */
    fun onAuthorizationFinished(granted: Boolean)

    /** Secciones de inicio (las mismas que muestra Spotify en el coche). */
    suspend fun sections(): List<BrowseItem>?
    suspend fun children(parent: BrowseItem, offset: Int, limit: Int): BrowsePage?
    suspend fun play(item: BrowseItem): Boolean

    /** Reproduce [container] (playlist o álbum) empezando en la pista [index]. */
    suspend fun playFromIndex(container: BrowseItem, index: Int): Boolean

    /** Añade una pista a la cola (Spotify solo admite pistas). */
    suspend fun queue(item: BrowseItem): Boolean
    suspend fun image(imageUri: String): Bitmap?
}

interface NavigationRepository {
    /** Próximo giro actual, o null si no hay navegación activa en Google Maps. */
    val instruction: StateFlow<NavigationInstruction?>
}

interface SettingsRepository {
    /** El usuario pulsó "Ahora no" en el onboarding de permisos. */
    val onboardingDismissed: Flow<Boolean>
    suspend fun setOnboardingDismissed(dismissed: Boolean)

    /** Ajustes de CarDash (coche, modo noche, mensajes, favoritos, mantenimiento...). */
    val settings: Flow<CarSettings>

    /** Cambia los ajustes de forma atómica. */
    suspend fun update(transform: (CarSettings) -> CarSettings)
}

interface NotificationAccessChecker {
    fun isGranted(): Boolean

    /** Pide al sistema que vuelva a enlazar nuestro listener (a veces se desconecta tras actualizar la app). */
    fun requestRebind()
}

interface ClockSource {
    /** Emite la hora actual al suscribirse y después en cada cambio de minuto. */
    val ticks: Flow<LocalDateTime>
    fun is24HourFormat(): Boolean
}

interface BatteryMonitor {
    val state: Flow<BatteryState>
}

/** Reloj monótono (SystemClock.elapsedRealtime), el mismo que usa PlaybackState. */
fun interface ElapsedClock {
    fun now(): Long
}
