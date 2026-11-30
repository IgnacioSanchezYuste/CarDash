package com.cardash

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardash.core.car.CarModeManager
import com.cardash.core.location.LocationRepository
import com.cardash.ui.theme.ThemeViewModel
import kotlinx.coroutines.launch
import com.cardash.core.system.ExternalAppLauncher
import com.cardash.data.spotify.SpotifyAuthorization
import com.cardash.data.spotify.SpotifyWebApi
import com.cardash.data.calls.CallRepository
import com.cardash.domain.repository.SpotifyRepository
import com.cardash.ui.shell.CarDashShell
import com.cardash.ui.shell.ShellActions
import com.cardash.ui.shell.ShellViewModel
import com.cardash.ui.theme.CarDashTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val shellViewModel: ShellViewModel by viewModels()
    private val themeViewModel: ThemeViewModel by viewModels()

    @Inject lateinit var spotify: SpotifyRepository
    @Inject lateinit var carMode: CarModeManager
    @Inject lateinit var location: LocationRepository
    @Inject lateinit var spotifyWebApi: SpotifyWebApi
    @Inject lateinit var calls: CallRepository

    /** Se abrió al conectar el coche: al mostrarse, abre Maps al lado. */
    private var openMapsOnResume = false

    // Login de Spotify: se lanza desde aquí porque Android no deja que Spotify lo abra desde segundo plano
    private val spotifyLogin = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val token = SpotifyAuthorization.token(result.resultCode, result.data)
        token?.let { (value, expires) -> spotifyWebApi.setToken(value, expires) }
        spotify.onAuthorizationFinished(token != null)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideStatusBar()

        // Detecta cuando el usuario deshace la pantalla dividida (o cuando el sistema la crea)
        addOnMultiWindowModeChangedListener { info ->
            shellViewModel.onWindowModeChanged(info.isInMultiWindowMode)
        }

        val actions = ShellActions(
            openMapsAdjacent = {
                shellViewModel.onMapsLaunchResult(ExternalAppLauncher.launchMapsAdjacent(this))
            },
            openDialer = {
                if (!ExternalAppLauncher.openDialer(this)) shellViewModel.onExternalAppUnavailable()
            },
            openAssistant = {
                if (!ExternalAppLauncher.openVoiceAssistant(this)) shellViewModel.onExternalAppUnavailable()
            },
            openNotificationAccess = {
                if (!ExternalAppLauncher.openNotificationAccessSettings(this)) shellViewModel.onExternalAppUnavailable()
            },
            openAppInfo = {
                if (!ExternalAppLauncher.openAppDetails(this)) shellViewModel.onExternalAppUnavailable()
            },
            authorizeSpotify = { spotifyLogin.launch(SpotifyAuthorization.loginIntent(this)) },
        )

        openMapsOnResume = savedInstanceState == null && intent.getBooleanExtra(EXTRA_FROM_CAR, false)
        observeCarMode()

        setContent {
            val appearance by themeViewModel.state.collectAsStateWithLifecycle()
            CarDashTheme(night = appearance.night) {
                CarDashShell(viewModel = shellViewModel, actions = actions)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_FROM_CAR, false)) openMapsOnResume = true
    }

    private fun observeCarMode() {
        lifecycleScope.launch {
            // El coche se ha desconectado: CarDash se cierra (si así está en Ajustes)
            carMode.closeRequests.collect { finishAndRemoveTask() }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                themeViewModel.state.collect { appearance ->
                    if (appearance.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Conexión silenciosa con Spotify (si ya se autorizó antes, no muestra nada)
        spotify.connect()
        carMode.onAppVisible(true)
        carMode.refresh()
        location.start()
        // Por si se acaba de conceder el permiso de llamadas
        calls.start()
    }

    override fun onStop() {
        super.onStop()
        carMode.onAppVisible(false)
        location.stop()
    }

    override fun onResume() {
        super.onResume()
        // Algunas capas de fabricante vuelven a mostrar la barra al volver de otra app
        hideStatusBar()
        // Comprueba de nuevo el permiso (puede volver de Ajustes) y el modo de ventana
        shellViewModel.onResume(isInMultiWindowMode)
        // Recién abierta por el coche: Maps al lado (si no lo está ya)
        if (openMapsOnResume) {
            openMapsOnResume = false
            if (!isInMultiWindowMode) window.decorView.post { shellViewModel.onMapsLaunchResult(ExternalAppLauncher.launchMapsAdjacent(this)) }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideStatusBar()
    }

    /**
     * Oculta la barra de estado (hora, notificaciones): la cabecera de CarDash ya muestra hora y
     * batería. Se puede ver un momento deslizando desde el borde superior.
     */
    private fun hideStatusBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
        }
    }

    companion object {
        const val EXTRA_FROM_CAR = "com.cardash.FROM_CAR"
    }
}
