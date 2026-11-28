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
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            runCatching { tts.language = I18n.locale }
        }
    }
    private val gate = Throttle()

    fun say(text: String?, now: Long = System.currentTimeMillis()) {
        if (!ready || text == null || !gate.allow(text, now)) return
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
        const val MIN_GAP_MS = 2500L
        const val REPEAT_MS = 7000L
        const val PREF = "voice_patient"
    }
}
