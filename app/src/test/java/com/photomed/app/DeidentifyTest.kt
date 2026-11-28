package com.photomed.app

import android.graphics.Bitmap
import com.photomed.app.align.Deidentify
import com.photomed.app.align.Pt
import com.photomed.app.data.Zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class DeidentifyTest {
    private fun eye(prefix: String, cx: Float, cy: Float, w: Float = 40f) = (0 until 8).associate { i ->
        val a = i * Math.PI / 4
        "$prefix$i" to Pt(cx + (w / 2 * Math.cos(a)).toFloat(), cy + (w / 5 * Math.sin(a)).toFloat())
    }

    @Test
    fun identifiableZones() {
        assertTrue(Deidentify.identifiable(Zone.FACE_FRONTAL)); assertTrue(Deidentify.identifiable(Zone.FACE_PROFILE_L))
        assertFalse(Deidentify.identifiable(Zone.LEGS)); assertFalse(Deidentify.identifiable(Zone.SCALP_VERTEX))
    }

    @Test
    fun bandCoversBothEyesAndFollowsTilt() {
        assertNull(Deidentify.eyeBand(emptyMap()))
        val band = Deidentify.eyeBand(eye("eye_r_", 100f, 200f) + eye("eye_l_", 200f, 200f))!!
        assertEquals(4, band.size)
        val xs = band.map { it.x }; val ys = band.map { it.y }
        assertTrue(xs.min() < 80f - 10f && xs.max() > 220f + 10f)
        assertTrue(ys.min() < 195f && ys.max() > 205f && ys.max() - ys.min() < 60f)
        // inclinada 45°: la banda gira con los ojos
        val tilted = Deidentify.eyeBand(eye("eye_r_", 100f, 100f) + eye("eye_l_", 200f, 200f))!!
        val dx = tilted[1].x - tilted[0].x; val dy = tilted[1].y - tilted[0].y
        assertTrue(abs(dx - dy) < 1f)
    }

    @Test
    fun drawBandBlackensEyes() {
        val bmp = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
        val out = Deidentify.drawBand(bmp, Deidentify.eyeBand(eye("eye_r_", 100f, 150f) + eye("eye_l_", 200f, 150f))!!)
        assertEquals(android.graphics.Color.BLACK, out.getPixel(150, 150))
        assertEquals(android.graphics.Color.WHITE, out.getPixel(150, 260))
    }
}
