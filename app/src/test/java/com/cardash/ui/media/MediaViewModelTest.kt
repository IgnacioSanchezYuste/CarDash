package com.cardash.ui.media

import com.cardash.domain.model.MediaState
import com.cardash.domain.model.PlaybackInfo
import com.cardash.domain.model.PlaybackStatus
import com.cardash.domain.model.TrackInfo
import com.cardash.testing.FakeMediaRepository
import com.cardash.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.cardash.testing.keepCollecting
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MediaViewModelTest {

    @get:Rule val mainRule = MainDispatcherRule()

    private fun active(
        status: PlaybackStatus = PlaybackStatus.PLAYING,
        positionMs: Long = 30_000,
        updatedAt: Long = CLOCK_OFFSET,
        durationMs: Long = 180_000,
        title: String = "Bohemian Rhapsody",
    ) = MediaState.Active(
        sourcePackage = "com.spotify.music",
        sourceAppName = "Spotify",
        track = TrackInfo(title = title, artist = "Queen", album = "A Night at the Opera", durationMs = durationMs, artwork = null),
        playback = PlaybackInfo(
            status = status,
            positionMs = positionMs,
            updatedAtElapsedMs = updatedAt,
            speed = 1f,
            canSkipNext = true,
            canSkipPrevious = false,
        ),
    )

    /** ViewModel cuyo reloj monótono es el tiempo virtual del test. */
    private fun TestScope.viewModel(repository: FakeMediaRepository): MediaViewModel {
        val vm = MediaViewModel(repository) { CLOCK_OFFSET + testScheduler.currentTime }
        keepCollecting(vm.uiState)
        return vm
    }

    @Test
    fun `sin permiso y sin sesion se reflejan tal cual`() = runTest {
        val repository = FakeMediaRepository(MediaState.NoPermission)
        val vm = viewModel(repository)
        assertEquals(MediaUiState.NoPermission, vm.uiState.value)

        repository.state.value = MediaState.NoSession
        assertEquals(MediaUiState.NoSession, vm.uiState.value)
    }

    @Test
    fun `mientras suena la posicion avanza cada segundo`() = runTest {
        val repository = FakeMediaRepository(active(positionMs = 30_000))
        val vm = viewModel(repository)

        val first = vm.uiState.value as MediaUiState.Active
        assertEquals("0:30", first.elapsedText)
        assertEquals("3:00", first.durationText)
        assertTrue(first.isPlaying)

        advanceTimeBy(5_001)
        val later = vm.uiState.value as MediaUiState.Active
        assertEquals("0:35", later.elapsedText)
        assertEquals(35_000f / 180_000f, later.progress!!, 0.001f)
    }

    @Test
    fun `en pausa la posicion no avanza`() = runTest {
        val repository = FakeMediaRepository(active(status = PlaybackStatus.PAUSED, positionMs = 60_000))
        val vm = viewModel(repository)

        advanceTimeBy(10_000)
        val state = vm.uiState.value as MediaUiState.Active
        assertEquals("1:00", state.elapsedText)
        assertEquals(false, state.isPlaying)
    }

    @Test
    fun `la posicion no supera la duracion`() = runTest {
        val repository = FakeMediaRepository(active(positionMs = 179_000, durationMs = 180_000))
        val vm = viewModel(repository)

        advanceTimeBy(60_000)
        val state = vm.uiState.value as MediaUiState.Active
        assertEquals("3:00", state.elapsedText)
        assertEquals(1f, state.progress!!, 0f)
    }

    @Test
    fun `sin duracion no hay barra de progreso`() = runTest {
        val vm = viewModel(FakeMediaRepository(active(durationMs = 0)))
        val state = vm.uiState.value as MediaUiState.Active
        assertNull(state.progress)
        assertNull(state.durationText)
    }

    @Test
    fun `sin titulo se muestra el nombre de la app`() = runTest {
        val vm = viewModel(FakeMediaRepository(active(title = "")))
        assertEquals("Spotify", (vm.uiState.value as MediaUiState.Active).title)
    }

    @Test
    fun `play pausa alterna segun el estado y los saltos se delegan`() = runTest {
        val repository = FakeMediaRepository(active(status = PlaybackStatus.PLAYING))
        val vm = viewModel(repository)

        vm.onPlayPause()
        repository.state.value = active(status = PlaybackStatus.PAUSED)
        vm.onPlayPause()
        vm.onSkipNext()
        vm.onSkipPrevious()

        assertEquals(listOf("pause", "play", "next", "previous"), repository.commands)
    }

    @Test
    fun `play pausa sin sesion no hace nada`() = runTest {
        val repository = FakeMediaRepository(MediaState.NoSession)
        viewModel(repository).onPlayPause()
        assertTrue(repository.commands.isEmpty())
    }

    @Test
    fun `formato de duracion`() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("0:00", formatDuration(-500))
        assertEquals("3:07", formatDuration(187_400))
        assertEquals("1:02:45", formatDuration(3_765_000))
    }
}

// elapsedRealtime nunca vale 0 en un dispositivo real; 0 significa "la app no publicó la marca de tiempo"
private const val CLOCK_OFFSET = 1_000_000L
