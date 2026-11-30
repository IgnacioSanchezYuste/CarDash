package com.cardash.ui.shell

import com.cardash.core.system.MapsLaunchResult
import com.cardash.testing.FakeAccessChecker
import com.cardash.testing.FakeMediaRepository
import com.cardash.testing.FakeSettingsRepository
import com.cardash.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ShellViewModelTest {

    @get:Rule val mainRule = MainDispatcherRule()

    private val access = FakeAccessChecker(granted = false)
    private val settings = FakeSettingsRepository(dismissed = false)
    private val media = FakeMediaRepository()

    private fun viewModel() = ShellViewModel(access, settings, media)

    // --- Onboarding ---

    @Test
    fun `sin permiso se muestra el onboarding`() = runTest {
        val vm = viewModel()
        assertTrue(vm.uiState.value.showOnboarding)
        assertFalse(vm.uiState.value.notificationAccessGranted)
    }

    @Test
    fun `ahora no oculta el onboarding y se recuerda`() = runTest {
        val vm = viewModel()
        vm.dismissOnboarding()
        assertFalse(vm.uiState.value.showOnboarding)
        // Un ViewModel nuevo (p. ej. tras reiniciar la app) lee el valor guardado
        assertFalse(viewModel().uiState.value.showOnboarding)
    }

    @Test
    fun `al volver de ajustes con el permiso concedido arranca la musica`() = runTest {
        val vm = viewModel()
        vm.onResume(isInMultiWindow = false)
        assertEquals(0, media.startCalls)

        access.granted = true
        vm.onResume(isInMultiWindow = false)

        assertFalse(vm.uiState.value.showOnboarding)
        assertTrue(vm.uiState.value.notificationAccessGranted)
        assertEquals(1, media.startCalls)
        assertEquals(1, access.rebindCalls)
    }

    // --- Pantalla dividida ---

    @Test
    fun `si se pidio pantalla dividida y se vuelve a pantalla completa se avisa`() = runTest {
        val vm = viewModel()
        vm.onMapsLaunchResult(MapsLaunchResult.LAUNCHED)
        vm.onResume(isInMultiWindow = false)
        assertEquals(ShellNotice.SPLIT_NOT_APPLIED, vm.uiState.value.notice)
    }

    @Test
    fun `pantalla dividida correcta no muestra aviso`() = runTest {
        val vm = viewModel()
        vm.onMapsLaunchResult(MapsLaunchResult.LAUNCHED)
        vm.onWindowModeChanged(isInMultiWindow = true)
        vm.onResume(isInMultiWindow = true)
        assertNull(vm.uiState.value.notice)
        assertTrue(vm.uiState.value.isInMultiWindow)
    }

    @Test
    fun `deshacer la pantalla dividida muestra restaurar vista`() = runTest {
        val vm = viewModel()
        vm.onMapsLaunchResult(MapsLaunchResult.LAUNCHED)
        vm.onWindowModeChanged(isInMultiWindow = true)
        vm.onWindowModeChanged(isInMultiWindow = false)
        assertEquals(ShellNotice.SPLIT_CLOSED, vm.uiState.value.notice)
        assertFalse(vm.uiState.value.isInMultiWindow)
    }

    @Test
    fun `restaurar la vista quita el aviso`() = runTest {
        val vm = viewModel()
        vm.onWindowModeChanged(isInMultiWindow = true)
        vm.onWindowModeChanged(isInMultiWindow = false)
        assertEquals(ShellNotice.SPLIT_CLOSED, vm.uiState.value.notice)

        vm.onMapsLaunchResult(MapsLaunchResult.LAUNCHED)
        assertNull(vm.uiState.value.notice)
        vm.onWindowModeChanged(isInMultiWindow = true)
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun `abrir maps estando ya en pantalla dividida no genera aviso`() = runTest {
        val vm = viewModel()
        vm.onWindowModeChanged(isInMultiWindow = true)
        vm.onMapsLaunchResult(MapsLaunchResult.LAUNCHED)
        vm.onResume(isInMultiWindow = true)
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun `volver a la app sin haber pedido nada no muestra aviso`() = runTest {
        val vm = viewModel()
        vm.onResume(isInMultiWindow = false)
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun `maps no instalado y app no disponible se avisan y se pueden cerrar`() = runTest {
        val vm = viewModel()
        vm.onMapsLaunchResult(MapsLaunchResult.MAPS_NOT_INSTALLED)
        assertEquals(ShellNotice.MAPS_NOT_INSTALLED, vm.uiState.value.notice)

        vm.onExternalAppUnavailable()
        assertEquals(ShellNotice.APP_UNAVAILABLE, vm.uiState.value.notice)

        vm.dismissNotice()
        assertNull(vm.uiState.value.notice)
    }

    // --- Pestañas ---

    @Test
    fun `cambia de pestana`() = runTest {
        val vm = viewModel()
        assertEquals(Tab.HOME, vm.uiState.value.selectedTab)
        vm.selectTab(Tab.MUSIC)
        assertEquals(Tab.MUSIC, vm.uiState.value.selectedTab)
    }
}
