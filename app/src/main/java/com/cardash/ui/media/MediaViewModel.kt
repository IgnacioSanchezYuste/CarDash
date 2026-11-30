package com.cardash.ui.media

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardash.domain.model.MediaState
import com.cardash.domain.model.PlaybackStatus
import com.cardash.domain.repository.ElapsedClock
import com.cardash.domain.repository.MediaRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface MediaUiState {
    data object NoPermission : MediaUiState
    data object NoSession : MediaUiState

    data class Active(
        val title: String,
        val artist: String,
        val sourceAppName: String,
        val artwork: Bitmap?,
        val isPlaying: Boolean,
        /** 0..1, o null si la duración es desconocida (directos, radio). */
        val progress: Float?,
        val elapsedText: String,
        val durationText: String?,
        val canSkipNext: Boolean,
        val canSkipPrevious: Boolean,
    ) : MediaUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MediaViewModel @Inject constructor(
    private val repository: MediaRepository,
    private val clock: ElapsedClock,
) : ViewModel() {

    /** Mientras suena, recalcula la posición cada [TICK_MS]; en pausa emite una sola vez. */
    val uiState: StateFlow<MediaUiState> = repository.state
        .flatMapLatest { state ->
            if (state is MediaState.Active && state.playback.status == PlaybackStatus.PLAYING) {
                flow {
                    while (true) {
                        emit(state.toUi(clock.now()))
                        delay(TICK_MS)
                    }
                }
            } else {
                flowOf(state.toUi(clock.now()))
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = repository.state.value.toUi(clock.now()),
        )

    fun onPlayPause() {
        val state = repository.state.value as? MediaState.Active ?: return
        if (state.playback.status.isPlayingLike()) repository.pause() else repository.play()
    }

    fun onSkipNext() = repository.skipNext()

    fun onSkipPrevious() = repository.skipPrevious()

    companion object {
        const val TICK_MS = 1_000L
    }
}

private fun PlaybackStatus.isPlayingLike() = this == PlaybackStatus.PLAYING || this == PlaybackStatus.BUFFERING

internal fun MediaState.toUi(nowElapsedMs: Long): MediaUiState = when (this) {
    MediaState.NoPermission -> MediaUiState.NoPermission
    MediaState.NoSession -> MediaUiState.NoSession
    is MediaState.Active -> {
        val duration = track.durationMs
        val position = playback.positionAt(nowElapsedMs, duration)
        MediaUiState.Active(
            title = track.title.ifBlank { sourceAppName },
            artist = track.artist,
            sourceAppName = sourceAppName,
            artwork = track.artwork,
            isPlaying = playback.status.isPlayingLike(),
            progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else null,
            elapsedText = formatDuration(position),
            durationText = if (duration > 0) formatDuration(duration) else null,
            canSkipNext = playback.canSkipNext,
            canSkipPrevious = playback.canSkipPrevious,
        )
    }
}

/** "3:07" o "1:02:45". */
internal fun formatDuration(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0) / 1000)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
