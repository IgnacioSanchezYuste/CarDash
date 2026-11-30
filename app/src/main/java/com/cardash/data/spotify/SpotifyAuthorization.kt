package com.cardash.data.spotify

import android.app.Activity
import android.content.Intent
import com.spotify.sdk.android.auth.AuthorizationClient
import com.spotify.sdk.android.auth.AuthorizationRequest
import com.spotify.sdk.android.auth.AuthorizationResponse

/** Datos de la app registrada en el Spotify Developer Dashboard (el Client ID no es secreto). */
object SpotifyConfig {
    const val CLIENT_ID = "68c2fc1c39874d67a38d3bf4fe4082b0"

    /** Debe coincidir con la del Dashboard y con los manifestPlaceholders de app/build.gradle.kts. */
    const val REDIRECT_URI = "cardash://spotify-callback"
}

/**
 * Permiso de CarDash en Spotify. Se pide desde nuestra Activity en primer plano: la librería abre
 * la pantalla de Spotify (o el navegador si Spotify no tiene sesión) y devuelve el resultado.
 * Solo nos interesa que el usuario acepte; App Remote no usa el token.
 */
object SpotifyAuthorization {
    private val SCOPES = arrayOf("app-remote-control")

    fun loginIntent(activity: Activity): Intent {
        val request = AuthorizationRequest.Builder(
            SpotifyConfig.CLIENT_ID,
            AuthorizationResponse.Type.TOKEN,
            SpotifyConfig.REDIRECT_URI,
        ).setScopes(SCOPES).build()
        return AuthorizationClient.createLoginActivityIntent(activity, request)
    }

    fun isGranted(resultCode: Int, data: Intent?): Boolean = token(resultCode, data) != null

    /** Token de acceso (y su duración en segundos) si el usuario aceptó; también sirve para la Web API. */
    fun token(resultCode: Int, data: Intent?): Pair<String, Int>? {
        val response = AuthorizationClient.getResponse(resultCode, data)
        if (response.type != AuthorizationResponse.Type.TOKEN) return null
        return response.accessToken?.let { it to response.expiresIn }
    }
}
