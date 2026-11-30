package com.cardash.testing

import com.cardash.domain.model.BatteryState
import com.cardash.domain.model.BrowseItem
import com.cardash.domain.model.BrowsePage
import com.cardash.domain.model.SpotifyConnection
import com.cardash.domain.model.MediaState
import com.cardash.domain.model.NavigationInstruction
import com.cardash.domain.repository.BatteryMonitor
import com.cardash.domain.repository.ClockSource
import com.cardash.domain.repository.MediaRepository
import com.cardash.domain.repository.NavigationRepository
import com.cardash.domain.repository.NotificationAccessChecker
import com.cardash.domain.repository.SettingsRepository
import com.cardash.domain.repository.SpotifyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.time.LocalDateTime

/** Sustituye Dispatchers.Main (el de viewModelScope) por un dispatcher de test. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

class FakeMediaRepository(initial: MediaState = MediaState.NoSession) : MediaRepository {
    override val state = MutableStateFlow(initial)
    val commands = mutableListOf<String>()
    var startCalls = 0

    override fun start() { startCalls++ }
    override fun play() { commands += "play" }
    override fun pause() { commands += "pause" }
    override fun skipNext() { commands += "next" }
    override fun skipPrevious() { commands += "previous" }
}

class FakeNavigationRepository : NavigationRepository {
    override val instruction = MutableStateFlow<NavigationInstruction?>(null)
}

class FakeSettingsRepository(dismissed: Boolean = false) : SettingsRepository {
    private val dismissedFlow = MutableStateFlow(dismissed)
    override val onboardingDismissed: Flow<Boolean> = dismissedFlow
    override suspend fun setOnboardingDismissed(dismissed: Boolean) { dismissedFlow.value = dismissed }
    override val settings = MutableStateFlow(com.cardash.domain.model.CarSettings())
    override suspend fun update(transform: (com.cardash.domain.model.CarSettings) -> com.cardash.domain.model.CarSettings) {
        settings.value = transform(settings.value)
    }
}

class FakeAccessChecker(var granted: Boolean = false) : NotificationAccessChecker {
    var rebindCalls = 0
    override fun isGranted() = granted
    override fun requestRebind() { rebindCalls++ }
}

class FakeClockSource(start: LocalDateTime, var is24h: Boolean = true) : ClockSource {
    val current = MutableStateFlow(start)
    override val ticks: Flow<LocalDateTime> = current
    override fun is24HourFormat() = is24h
}

class FakeBatteryMonitor : BatteryMonitor {
    override val state = MutableStateFlow(BatteryState(percent = 80, isCharging = false))
}

/** Mantiene suscrito un StateFlow (activa WhileSubscribed) y procesa sus emisiones al instante. */
@OptIn(ExperimentalCoroutinesApi::class)
fun kotlinx.coroutines.test.TestScope.keepCollecting(flow: Flow<*>) {
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flow.collect {} }
}

class FakeSpotifyRepository(initial: SpotifyConnection = SpotifyConnection.Connected) : SpotifyRepository {
    override val connection = MutableStateFlow(initial)
    var sections: List<BrowseItem>? = emptyList()

    /** Hijos por URI del padre; si falta la clave, la llamada falla (null). */
    val childrenByUri = mutableMapOf<String, List<BrowseItem>>()
    var acceptCommands = true
    val commands = mutableListOf<String>()
    var connectCalls = 0
    var sectionsCalls = 0

    override fun connect() { connectCalls++ }
    override fun onAuthorizationFinished(granted: Boolean) { commands += "auth:$granted" }
    override suspend fun sections(): List<BrowseItem>? { sectionsCalls++; return sections }
    override suspend fun children(parent: BrowseItem, offset: Int, limit: Int): BrowsePage? {
        val all = childrenByUri[parent.uri] ?: return null
        return BrowsePage(all.drop(offset).take(limit), all.size)
    }
    override suspend fun play(item: BrowseItem): Boolean { commands += "play:${item.uri}"; return acceptCommands }
    override suspend fun playFromIndex(container: BrowseItem, index: Int): Boolean {
        commands += "playFromIndex:${container.uri}:$index"; return acceptCommands
    }
    override suspend fun queue(item: BrowseItem): Boolean { commands += "queue:${item.uri}"; return acceptCommands }
    override suspend fun image(imageUri: String): android.graphics.Bitmap? = null
}

fun browseItem(uri: String, title: String = uri, playable: Boolean = true, hasChildren: Boolean = false) =
    BrowseItem(id = uri, uri = uri, title = title, subtitle = "", imageUri = null, playable = playable, hasChildren = hasChildren)
