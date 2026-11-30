package com.cardash.data.media

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.core.net.toUri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.cardash.data.notifications.CarDashNotificationListener
import com.cardash.domain.model.MediaState
import com.cardash.domain.model.PlaybackInfo
import com.cardash.domain.model.PlaybackStatus
import com.cardash.domain.model.TrackInfo
import com.cardash.domain.repository.MediaRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sigue las sesiones multimedia de todas las apps mediante MediaSessionManager.
 *
 * Funciona con cualquier reproductor que publique una MediaSession (Spotify, YouTube Music, podcasts...)
 * sin SDKs propietarios. Requiere que el usuario haya concedido acceso a notificaciones a
 * [CarDashNotificationListener]; sin él, getActiveSessions() lanza SecurityException.
 *
 * Todo el trabajo con MediaController se hace en el hilo principal (los callbacks llegan por [handler]).
 */
@Singleton
class MediaSessionRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaRepository {

    private val _state = MutableStateFlow<MediaState>(MediaState.NoPermission)
    override val state: StateFlow<MediaState> = _state.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())
    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(context, CarDashNotificationListener::class.java)

    private var started = false
    private var controllers: List<MediaController> = emptyList()
    private var activeController: MediaController? = null
    private val callbacks = mutableMapOf<MediaSession.Token, MediaController.Callback>()

    // Caché de la última carátula leída de URI, para no decodificarla en cada cambio de posición
    private var cachedArtworkKey: String? = null
    private var cachedArtwork: Bitmap? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        onSessionsChanged(list.orEmpty())
    }

    override fun start() {
        if (Looper.myLooper() == Looper.getMainLooper()) startOnMain() else handler.post { startOnMain() }
    }

    private fun startOnMain() {
        if (started) return
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, handler)
            started = true
            onSessionsChanged(sessionManager.getActiveSessions(listenerComponent))
        } catch (_: SecurityException) {
            // Sin acceso a notificaciones; se reintentará en el próximo start()
            started = false
            _state.value = MediaState.NoPermission
        }
    }

    private fun onSessionsChanged(newControllers: List<MediaController>) {
        val newTokens = newControllers.map { it.sessionToken }.toSet()

        // Quitar callbacks de sesiones que han desaparecido
        controllers.filter { it.sessionToken !in newTokens }.forEach { old ->
            callbacks.remove(old.sessionToken)?.let { old.unregisterCallback(it) }
        }
        // Registrar callbacks en las sesiones nuevas
        newControllers.filter { it.sessionToken !in callbacks }.forEach { controller ->
            val callback = ControllerCallback(controller.sessionToken)
            controller.registerCallback(callback, handler)
            callbacks[controller.sessionToken] = callback
        }

        controllers = newControllers
        selectActiveController()
    }

    /**
     * Prioridad: la sesión que esté sonando; si no, la que ya mostrábamos; si no, la más reciente
     * (getActiveSessions las devuelve ordenadas por actividad reciente).
     */
    private fun selectActiveController() {
        val current = activeController?.sessionToken
        activeController = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull { it.sessionToken == current }
            ?: controllers.firstOrNull()
        publish()
    }

    private fun publish() {
        val controller = activeController
        _state.value = if (controller == null) {
            MediaState.NoSession
        } else {
            try {
                controller.toMediaState()
            } catch (e: Exception) {
                // Una sesión mal formada no debe romper la tarjeta
                Log.w(TAG, "Sesión multimedia ilegible: ${controller.packageName}", e)
                MediaState.NoSession
            }
        }
    }

    private fun MediaController.toMediaState(): MediaState.Active {
        val metadata = metadata
        val playbackState = playbackState
        val actions = playbackState?.actions ?: 0L
        return MediaState.Active(
            sourcePackage = packageName,
            sourceAppName = appLabel(packageName),
            track = TrackInfo(
                title = metadata.text(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                    ?: metadata.text(MediaMetadata.METADATA_KEY_TITLE)
                    ?: "",
                artist = metadata.text(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: metadata.text(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                    ?: metadata.text(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                    ?: "",
                album = metadata.text(MediaMetadata.METADATA_KEY_ALBUM) ?: "",
                durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0) ?: 0,
                artwork = metadata?.let(::artworkOf),
            ),
            playback = PlaybackInfo(
                status = playbackState.toStatus(),
                positionMs = playbackState?.position ?: 0,
                updatedAtElapsedMs = playbackState?.lastPositionUpdateTime ?: 0,
                speed = playbackState?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
                // Si la app no declara acciones, mostramos los botones igualmente: muchas los aceptan
                canSkipNext = actions == 0L || actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
                canSkipPrevious = actions == 0L || actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
            ),
        )
    }

    private fun PlaybackState?.toStatus(): PlaybackStatus = when (this?.state) {
        PlaybackState.STATE_PLAYING -> PlaybackStatus.PLAYING
        PlaybackState.STATE_PAUSED -> PlaybackStatus.PAUSED
        PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_NEXT,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> PlaybackStatus.BUFFERING
        else -> PlaybackStatus.STOPPED
    }

    private fun MediaMetadata?.text(key: String): String? =
        this?.getText(key)?.toString()?.takeIf { it.isNotBlank() }

    private fun artworkOf(metadata: MediaMetadata): Bitmap? {
        metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)?.let { return it }
        metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)?.let { return it }
        metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)?.let { return it }

        // Algunas apps solo publican una URI local (content:// o android.resource://)
        val uri = listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
            MediaMetadata.METADATA_KEY_ART_URI,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
        ).firstNotNullOfOrNull { key -> metadata.getString(key)?.takeIf { it.isNotBlank() } } ?: return null

        if (uri == cachedArtworkKey) return cachedArtwork
        val bitmap = loadLocalBitmap(uri)
        cachedArtworkKey = uri
        cachedArtwork = bitmap
        return bitmap
    }

    private fun loadLocalBitmap(uriString: String): Bitmap? {
        val uri = uriString.toUri()
        // Sin permiso de INTERNET no descargamos carátulas remotas
        if (uri.scheme != "content" && uri.scheme != "android.resource" && uri.scheme != "file") return null
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeStream(stream, null, options)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun appLabel(packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }

    // --- Controles de transporte ---

    override fun play() = withController { transportControls.play() }
    override fun pause() = withController { transportControls.pause() }
    override fun skipNext() = withController { transportControls.skipToNext() }
    override fun skipPrevious() = withController { transportControls.skipToPrevious() }

    private fun withController(action: MediaController.() -> Unit) {
        handler.post {
            try {
                activeController?.action()
            } catch (e: Exception) {
                Log.w(TAG, "El reproductor rechazó el comando", e)
            }
        }
    }

    private inner class ControllerCallback(private val token: MediaSession.Token) : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = selectActiveController()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() {
            // El listener de sesiones activas también avisará, pero quitamos la sesión ya
            onSessionsChanged(controllers.filter { it.sessionToken != token })
        }
    }

    private companion object {
        const val TAG = "MediaSessionRepo"
    }
}
