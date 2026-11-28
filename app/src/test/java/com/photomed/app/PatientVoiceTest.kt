package com.photomed.app

import android.view.KeyEvent
import com.photomed.app.ui.camera.HintText
import com.photomed.app.ui.camera.PatientVoice
import com.photomed.app.ui.camera.ShutterKeys
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PatientVoiceTest {
    @After fun reset() { ShutterKeys.handler = null }

    @Test
    fun spokenFromPatientSideWithoutDegrees() {
        // cámara trasera: la izquierda de la imagen es la derecha del paciente
        assertEquals("Gire la cabeza un poco hacia su derecha", HintText.spoken("Cabeza: girar a la izquierda 7°", rearCamera = true))
        assertEquals("Gire la cabeza un poco hacia su izquierda", HintText.spoken("Cabeza: girar a la derecha 7°", rearCamera = true))
        // frontal: sin lado
        assertEquals("Gire la cabeza un poco, despacio", HintText.spoken("Cabeza: girar a la izquierda 7°", rearCamera = false))
        assertEquals("Baje un poco la barbilla", HintText.spoken("Barbilla: bajar 5° (Frankfort)", rearCamera = true))
        // indicaciones del operador: no se dicen
        assertNull(HintText.spoken("Acérquese", rearCamera = true))
        assertNull(HintText.spoken("Cámara: apuntar más abajo 4°", rearCamera = true))
        listOf("Cabeza: girar a la izquierda 7°", "Barbilla: subir 3°").forEach { assertFalse(HintText.spoken(it, true)!!.contains("°")) }
    }

    @Test
    fun throttleAvoidsRepeats() {
        val t = PatientVoice.Throttle()
        assertTrue(t.allow("a", 0)); assertFalse(t.allow("a", 1000)); assertFalse(t.allow("b", 1000))
        assertTrue(t.allow("b", 3000)); assertFalse(t.allow("b", 6000)); assertTrue(t.allow("b", 3000 + PatientVoice.REPEAT_MS))
    }

    @Test
    fun volumeAndRemoteKeysShoot() {
        var shots = 0
        assertFalse(ShutterKeys.dispatch(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_UP)))
        ShutterKeys.handler = { shots++ }
        assertTrue(ShutterKeys.dispatch(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)))
        assertTrue(ShutterKeys.dispatch(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_UP)))
        assertTrue(ShutterKeys.dispatch(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)))
        assertFalse(ShutterKeys.dispatch(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_A)))
        assertEquals(2, shots)
    }
}
