package com.cardash.data.spotify

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import com.cardash.domain.model.BrowseItem
import com.cardash.domain.model.BrowsePage
import com.cardash.domain.model.SpotifyConnection
import com.cardash.domain.model.SpotifyFailure
import com.cardash.domain.repository.SpotifyRepository
import com.spotify.android.appremote.api.ConnectionParams
import com.spotify.android.appremote.api.Connector
import com.spotify.android.appremote.api.ContentApi
import com.spotify.android.appremote.api.SpotifyAppRemote
import com.spotify.android.appremote.api.error.AuthenticationFailedException
import com.spotify.android.appremote.api.error.CouldNotFindSpotifyApp
import com.spotify.android.appremote.api.error.NotLoggedInException
import com.spotify.android.appremote.api.error.OfflineModeException
import com.spotify.android.appremote.api.error.SpotifyConnectionTerminatedException
import com.spotify.android.appremote.api.error.SpotifyDisconnectedException
import com.spotify.android.appremote.api.error.UnsupportedFeatureVersionException
import com.spotify.android.appremote.api.error.UserNotAuthorizedException
import com.spotify.protocol.client.CallResult
import com.spotify.protocol.types.Image
import com.spotify.protocol.types.ImageUri
import com.spotify.protocol.types.ListItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Implementación con el Spotify App Remote SDK: habla por IPC con la app de Spotify instalada,
 * que reproduce en segundo plano.
 *
 * Conecta siempre sin "auth view": en Android 15+ el sistema bloquea que Spotify abra su pantalla
 * de permiso desde segundo plano (probado en dispositivo), así que el permiso se pide desde
 * CarDash con [SpotifyAuthorization] y aquí solo se informa de que falta.
 */
@Singleton
class SpotifyAppRemoteRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : SpotifyRepository {

    private val _connection = MutableStateFlow<SpotifyConnection>(SpotifyConnection.Disconnected)
    override val connection: StateFlow<SpotifyConnection> = _connection.asStateFlow()

    // Solo se toca desde el hilo principal (callbacks del SDK y connect())
    private var remote: SpotifyAppRemote? = null
    private val images = LruCache<String, Bitmap>(IMAGE_CACHE_SIZE)

    override fun connect() {
        val current = _connection.value
        if (current == SpotifyConnection.Connected || current == SpotifyConnection.Connecting) return
        if (!SpotifyAppRemote.isSpotifyInstalled(context)) {
            _connection.value = SpotifyConnection.NotInstalled
            return
        }
        _connection.value = SpotifyConnection.Connecting
        val params = ConnectionParams.Builder(SpotifyConfig.CLIENT_ID)
            .setRedirectUri(SpotifyConfig.REDIRECT_URI)
            .showAuthView(false)
            .build()
        SpotifyAppRemote.connect(context, params, object : Connector.ConnectionListener {
            override fun onConnected(appRemote: SpotifyAppRemote) {
                remote = appRemote
                _connection.value = SpotifyConnection.Connected
            }

            // También se llama si una conexión ya establecida se corta
            override fun onFailure(error: Throwable) {
                remote = null
                _connection.value = error.toConnectionState()
            }
        })
    }

    override fun onAuthorizationFinished(granted: Boolean) {
        if (granted) {
            if (_connection.value == SpotifyConnection.NeedsAuthorization) _connection.value = SpotifyConnection.Disconnected
            connect()
        } else {
            _connection.value = SpotifyConnection.NeedsAuthorization
        }
    }

    override suspend fun sections(): List<BrowseItem>? = call { r ->
        r.contentApi.getRecommendedContentItems(ContentApi.ContentType.AUTOMOTIVE).awaitResult().items.map { it.toBrowseItem() }
    }

    override suspend fun children(parent: BrowseItem, offset: Int, limit: Int): BrowsePage? = call { r ->
        val page = r.contentApi.getChildrenOfItem(parent.toListItem(), limit, offset).awaitResult()
        BrowsePage(page.items.map { it.toBrowseItem() }, page.total)
    }

    override suspend fun play(item: BrowseItem): Boolean =
        call { r -> r.playerApi.play(item.uri).awaitResult() } != null

    override suspend fun playFromIndex(container: BrowseItem, index: Int): Boolean =
        call { r -> r.playerApi.skipToIndex(container.uri, index).awaitResult() } != null

    override suspend fun queue(item: BrowseItem): Boolean {
        if (!item.isTrack) return false
        return call { r -> r.playerApi.queue(item.uri).awaitResult() } != null
    }

    override suspend fun image(imageUri: String): Bitmap? {
        images.get(imageUri)?.let { return it }
        val bitmap = call { r -> r.imagesApi.getImage(ImageUri(imageUri), Image.Dimension.SMALL).awaitResult() }
        bitmap?.let { images.put(imageUri, it) }
        return bitmap
    }

    /** Ejecuta una llamada al SDK en el hilo principal; null si no hay conexión o falla. */
    private suspend fun <T> call(block: suspend (SpotifyAppRemote) -> T): T? = withContext(Dispatchers.Main) {
        val r = remote?.takeIf { it.isConnected } ?: return@withContext null
        try {
            block(r)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SpotifyDisconnectedException) {
            remote = null
            _connection.value = SpotifyConnection.Disconnected
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun Throwable.toConnectionState(): SpotifyConnection = when (this) {
        is UserNotAuthorizedException, is AuthenticationFailedException -> SpotifyConnection.NeedsAuthorization
        is CouldNotFindSpotifyApp -> SpotifyConnection.NotInstalled
        is NotLoggedInException -> SpotifyConnection.Failed(SpotifyFailure.NOT_LOGGED_IN)
        is OfflineModeException -> SpotifyConnection.Failed(SpotifyFailure.OFFLINE)
        is UnsupportedFeatureVersionException -> SpotifyConnection.Failed(SpotifyFailure.UNSUPPORTED_VERSION)
        is SpotifyConnectionTerminatedException, is SpotifyDisconnectedException -> SpotifyConnection.Disconnected
        else -> SpotifyConnection.Failed(SpotifyFailure.OTHER)
    }

    private companion object {
        const val IMAGE_CACHE_SIZE = 120
    }
}

private suspend fun <T> CallResult<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    setResultCallback { if (cont.isActive) cont.resume(it) }
    setErrorCallback { if (cont.isActive) cont.resumeWithException(it) }
    cont.invokeOnCancellation { cancel() }
}

private fun ListItem.toBrowseItem() = BrowseItem(
    id = id,
    uri = uri,
    title = title.orEmpty(),
    subtitle = subtitle.orEmpty(),
    imageUri = imageUri?.raw,
    playable = playable,
    hasChildren = hasChildren,
)

private fun BrowseItem.toListItem() =
    ListItem(id, uri, imageUri?.let(::ImageUri), title, subtitle, playable, hasChildren)
