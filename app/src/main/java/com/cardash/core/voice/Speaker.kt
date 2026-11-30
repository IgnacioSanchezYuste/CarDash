package com.cardash.core.voice

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Voz del sistema (TextToSpeech) para leer mensajes. Usa el audio de "guía de navegación", con lo
 * que la música baja de volumen mientras habla en vez de pararse.
 */
@Singleton
class Speaker @Inject constructor(@ApplicationContext private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = mutableListOf<String>()
    private var counter = 0

    fun speak(text: String) {
        if (text.isBlank()) return
        val engine = tts ?: create()
        if (!ready) {
            pending += text
            return
        }
        engine.speak(text, TextToSpeech.QUEUE_ADD, Bundle(), "cardash-${counter++}")
    }

    fun stop() {
        pending.clear()
        tts?.stop()
    }

    private fun create(): TextToSpeech {
        val engine = TextToSpeech(context) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                tts?.language = Locale.getDefault()
                pending.toList().also { pending.clear() }.forEach(::speak)
            }
        }
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        tts = engine
        return engine
    }
}
