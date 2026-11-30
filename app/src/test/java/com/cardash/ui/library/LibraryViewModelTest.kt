package com.cardash.ui.library

import com.cardash.domain.model.SpotifyConnection
import com.cardash.testing.FakeSpotifyRepository
import com.cardash.testing.MainDispatcherRule
import com.cardash.testing.browseItem
import com.cardash.testing.keepCollecting
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    @get:Rule val mainRule = MainDispatcherRule()

    private val madeForYou = browseItem("spotify:section:made", "Hecho para ti", playable = false, hasChildren = true)
    private val empty = browseItem("spotify:section:empty", "Vacía", playable = false, hasChildren = true)
    private val mix = browseItem("spotify:playlist:mix1", "Mix diario 1")
    private val dj = browseItem("spotify:playlist:dj", "DJ")
    private val track1 = browseItem("spotify:track:1", "Uno")
    private val track2 = browseItem("spotify:track:2", "Dos")

    private fun repository() = FakeSpotifyRepository().apply {
        sections = listOf(madeForYou, empty)
        childrenByUri[madeForYou.uri] = listOf(mix, dj)
        childrenByUri[empty.uri] = emptyList()
        childrenByUri[mix.uri] = listOf(track1, track2)
    }

    private fun TestScope.viewModel(repository: FakeSpotifyRepository): LibraryViewModel {
        val vm = LibraryViewModel(repository, com.cardash.testing.FakeSettingsRepository(), com.cardash.data.spotify.SpotifyWebApi(com.cardash.core.net.Http()))
        keepCollecting(vm.uiState)
        return vm
    }

    private val LibraryViewModel.content get() = uiState.value.content

    @Test
    fun `al conectar carga el inicio con sus filas y descarta las secciones vacias`() = runTest {
        val vm = viewModel(repository())
        val home = vm.content as LibraryContent.Home
        assertEquals(listOf(madeForYou), home.sections.map { it.section })
        assertEquals(listOf(mix, dj), home.sections.single().items)
        assertFalse(vm.uiState.value.canGoBack)
    }

    @Test
    fun `sin conexion no carga y al mostrarse reintenta conectar`() = runTest {
        val repository = repository().apply { connection.value = SpotifyConnection.Disconnected }
        val vm = viewModel(repository)
        assertEquals(LibraryContent.Loading, vm.content)
        assertEquals(0, repository.sectionsCalls)

        vm.onShown()
        assertEquals(1, repository.connectCalls)

        repository.connection.value = SpotifyConnection.Connected
        assertTrue(vm.content is LibraryContent.Home)
    }

    @Test
    fun `si falta autorizacion no intenta reconectar solo`() = runTest {
        val repository = repository().apply { connection.value = SpotifyConnection.NeedsAuthorization }
        val vm = viewModel(repository)
        vm.onShown()
        assertEquals(0, repository.connectCalls)
        assertEquals(SpotifyConnection.NeedsAuthorization, vm.uiState.value.connection)
    }

    @Test
    fun `entrar en una playlist muestra sus pistas y atras vuelve al inicio sin recargar`() = runTest {
        val repository = repository()
        val vm = viewModel(repository)

        vm.onItemClick(mix)
        val detail = vm.content as LibraryContent.Detail
        assertEquals(mix, detail.parent)
        assertEquals(listOf(track1, track2), detail.items)
        assertTrue(vm.uiState.value.canGoBack)

        vm.back()
        assertTrue(vm.content is LibraryContent.Home)
        assertFalse(vm.uiState.value.canGoBack)
        assertEquals(1, repository.sectionsCalls)
    }

    @Test
    fun `tocar una pista reproduce la playlist desde esa posicion`() = runTest {
        val repository = repository()
        val vm = viewModel(repository)
        vm.onItemClick(mix)

        vm.playTrack(mix, 1, track2)
        assertEquals(listOf("playFromIndex:${mix.uri}:1"), repository.commands)
        assertEquals(LibraryMessage.PLAYING, vm.uiState.value.message)
    }

    @Test
    fun `una pista suelta sin contenido se reproduce al tocarla`() = runTest {
        val repository = repository()
        val vm = viewModel(repository)
        vm.onItemClick(track1)
        assertEquals(listOf("play:${track1.uri}"), repository.commands)
        assertTrue(vm.content is LibraryContent.Home)
    }

    @Test
    fun `encolar muestra confirmacion que desaparece sola`() = runTest {
        val repository = repository()
        val vm = viewModel(repository)

        vm.queue(track1)
        assertEquals(listOf("queue:${track1.uri}"), repository.commands)
        assertEquals(LibraryMessage.QUEUED, vm.uiState.value.message)

        advanceTimeBy(LibraryViewModel.MESSAGE_DURATION_MS + 1)
        assertNull(vm.uiState.value.message)
    }

    @Test
    fun `si Spotify rechaza la orden se avisa`() = runTest {
        val repository = repository().apply { acceptCommands = false }
        val vm = viewModel(repository)
        vm.play(dj)
        assertEquals(LibraryMessage.FAILED, vm.uiState.value.message)
    }

    @Test
    fun `cargar mas anade la siguiente pagina`() = runTest {
        val repository = repository()
        val many = (1..(LibraryViewModel.DETAIL_PAGE + 5)).map { browseItem("spotify:track:n$it") }
        repository.childrenByUri[dj.uri] = many
        val vm = viewModel(repository)

        vm.onItemClick(dj)
        val first = vm.content as LibraryContent.Detail
        assertEquals(LibraryViewModel.DETAIL_PAGE, first.items.size)
        assertTrue(first.hasMore)

        vm.loadMore()
        val second = vm.content as LibraryContent.Detail
        assertEquals(many, second.items)
        assertFalse(second.hasMore)
    }

    @Test
    fun `si falla la carga se puede reintentar`() = runTest {
        val repository = repository().apply { sections = null }
        val vm = viewModel(repository)
        assertEquals(LibraryContent.LoadFailed, vm.content)

        repository.sections = listOf(madeForYou)
        vm.retry()
        assertTrue(vm.content is LibraryContent.Home)
    }
}
