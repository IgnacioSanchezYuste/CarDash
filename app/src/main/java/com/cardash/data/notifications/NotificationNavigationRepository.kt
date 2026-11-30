package com.cardash.data.notifications

import android.graphics.Bitmap
import com.cardash.domain.model.NavigationInstruction
import com.cardash.domain.repository.NavigationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lo alimenta [CarDashNotificationListener] y expone el próximo giro a la UI.
 * Recuerda la clave de la notificación de navegación para borrarla cuando Maps la retire.
 */
@Singleton
class NotificationNavigationRepository @Inject constructor(
    private val parser: MapsNotificationParser,
) : NavigationRepository {

    private val _instruction = MutableStateFlow<NavigationInstruction?>(null)
    override val instruction: StateFlow<NavigationInstruction?> = _instruction.asStateFlow()

    private var currentKey: String? = null

    /**
     * @param loadIcon carga perezosa del icono de maniobra; solo se invoca si el texto se ha
     *                 reconocido como navegación, y un fallo al cargarlo no invalida el texto.
     */
    @Synchronized
    fun onNotificationPosted(key: String, snapshot: NotificationSnapshot, loadIcon: () -> Bitmap?) {
        if (snapshot.packageName !in MapsNotificationParser.NAVIGATION_PACKAGES) return
        val parsed = parser.parse(snapshot)
        if (parsed == null) {
            // La misma notificación ya no parece navegación (p. ej. ruta terminada): la ocultamos
            if (key == currentKey) clear()
            return
        }
        currentKey = key
        val icon = try {
            loadIcon()
        } catch (_: Exception) {
            null
        }
        _instruction.value = NavigationInstruction(parsed, icon)
    }

    @Synchronized
    fun onNotificationRemoved(key: String) {
        if (key == currentKey) clear()
    }

    @Synchronized
    fun clear() {
        currentKey = null
        _instruction.value = null
    }
}
