package com.photomed.app.ui.camera

import android.content.Context
import android.speech.tts.TextToSpeech
import com.photomed.app.i18n.I18n

/**
 * Indicaciones habladas para el paciente (panel de expertos, recomendación 30): el paciente no ve la pantalla con la
 * cámara trasera; se le dice lo que tiene que hacer, sin repetir la misma frase seguida y con pausas.
 */
class PatientVoice(context: Context) {
    private var ready = false
    /** Idioma de las frases: el elegido en Ajustes (o el del sistema), no el de la voz por defecto del teléfono. */
    private val locale: java.util.Locale = appLocale(context)
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            useLocale()
        }
    }

    /** Fija el idioma y una voz de ese idioma (sin red si la hay): antes podía hablar en otro idioma o mezclar. */
    private fun useLocale() = runCatching {
        tts.language = locale
        tts.voices?.filter { it.locale.language == locale.language && !it.isNetworkConnectionRequired }
            ?.minByOrNull { if (it.locale.country == locale.country) 0 else 1 }?.let { tts.voice = it }
    }
    private val gate = Throttle()

    fun say(text: String?, now: Long = System.currentTimeMillis()) {
        if (!ready || text == null || !gate.allow(text, now)) return
        if (tts.voice?.locale?.language != locale.language) useLocale()
        runCatching { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "pm") }
    }

    fun close() { runCatching { tts.stop(); tts.shutdown() } }

    /** Cuándo hablar: frase distinta tras [MIN_GAP_MS]; la misma, solo si sigue pasados [REPEAT_MS]. */
    class Throttle {
        private var last: String? = null; private var at = Long.MIN_VALUE / 2
        fun allow(text: String, now: Long): Boolean {
            val ok = if (text == last) now - at >= REPEAT_MS else now - at >= MIN_GAP_MS
            if (ok) { last = text; at = now }
            return ok
        }
    }

    companion object {
        /** Idioma de la interfaz: el de Ajustes; «según el sistema», el del sistema (no el del proceso). */
        fun appLocale(context: Context): java.util.Locale =
            com.photomed.app.i18n.AppLanguage.current(context).tag?.let { java.util.Locale.forLanguageTag(it) }
                ?: if (android.os.Build.VERSION.SDK_INT >= 24) android.content.res.Resources.getSystem().configuration.locales[0]
                else @Suppress("DEPRECATION") android.content.res.Resources.getSystem().configuration.locale
        const val MIN_GAP_MS = 2500L
        const val REPEAT_MS = 7000L
        const val PREF = "voice_patient"
    }
}
