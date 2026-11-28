package com.photomed.app.ui.camera

import android.view.KeyEvent

/**
 * Disparo con los botones de volumen o con un mando Bluetooth de selfie (panel de expertos, recomendación 30): los
 * mandos envían volumen, Intro o la tecla de cámara. Con la cámara abierta y la opción activa, esas teclas disparan
 * (al soltarlas) en lugar de cambiar el volumen.
 */
object ShutterKeys {
    const val PREF = "shutter_keys"
    @Volatile var handler: (() -> Unit)? = null

    private val KEYS = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_CAMERA,
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)

    fun isShutter(keyCode: Int) = keyCode in KEYS

    /** true si la tecla se usó para disparar (la actividad no la pasa al sistema). */
    fun dispatch(e: KeyEvent): Boolean {
        val h = handler ?: return false
        if (!isShutter(e.keyCode)) return false
        if (e.action == KeyEvent.ACTION_UP && e.repeatCount == 0) h()
        return true
    }
}
