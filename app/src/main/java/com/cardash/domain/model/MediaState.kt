package com.cardash.domain.model

import android.graphics.Bitmap

/** Estado de la reproducción multimedia de la app que esté sonando (Spotify, YouTube Music...). */
sealed interface MediaState {
    /** Sin acceso a notificaciones: el sistema no nos deja ver las sesiones multimedia. */
    data object NoPermission : MediaState

    /** Con permiso, pero ninguna app tiene una sesión multimedia activa. */
    data object NoSession : MediaState

    data class Active(
        val sourcePackage: String,
        val sourceAppName: String,
        val track: TrackInfo,
        val playback: PlaybackInfo,
    ) : MediaState
}

data class TrackInfo(
    val title: String,
    val artist: String,
    val album: String,
    /** Duración en ms, o 0 si la app no la publica (radios, directos). */
    val durationMs: Long,
    val artwork: Bitmap?,
)

enum class PlaybackStatus { PLAYING, PAUSED, BUFFERING, STOPPED }

data class PlaybackInfo(
    val status: PlaybackStatus,
    /** Posición publicada por el reproductor en el instante [updatedAtElapsedMs]. */
    val positionMs: Long,
    /** Marca de tiempo (SystemClock.elapsedRealtime) de la última actualización de posición. */
    val updatedAtElapsedMs: Long,
    val speed: Float,
    val canSkipNext: Boolean,
    val canSkipPrevious: Boolean,
) {
    /**
     * Posición estimada en [nowElapsedMs]. MediaSession solo publica la posición cuando
     * cambia el estado, así que hay que extrapolarla mientras suena.
     */
    fun positionAt(nowElapsedMs: Long, durationMs: Long): Long {
        val base = positionMs.coerceAtLeast(0)
        val estimated = if (status == PlaybackStatus.PLAYING && updatedAtElapsedMs > 0) {
            val elapsed = (nowElapsedMs - updatedAtElapsedMs).coerceAtLeast(0)
            base + (elapsed * speed).toLong()
        } else {
            base
        }
        return if (durationMs > 0) estimated.coerceAtMost(durationMs) else estimated
    }
}
