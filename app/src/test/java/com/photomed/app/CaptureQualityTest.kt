package com.photomed.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.photomed.app.align.CaptureQuality
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaptureQualityTest {
    /** Textura con detalle a todas las escalas (como la piel y el pelo). */
    private fun textured(w: Int = 1440, h: Int = 1920): Bitmap {
        val rnd = java.util.Random(7); val px = IntArray(w * h)
        val coarse = FloatArray((w / 16 + 2) * (h / 16 + 2)) { rnd.nextFloat() }
        for (y in 0 until h) for (x in 0 until w) {
            val v = 90 + 80 * coarse[(y / 16) * (w / 16 + 2) + x / 16] + 60 * rnd.nextFloat()
            val c = v.toInt().coerceIn(0, 255); px[y * w + x] = android.graphics.Color.rgb(c, (c * 0.8).toInt(), (c * 0.7).toInt())
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Desenfoque: reducir y volver a ampliar (equivale a un desenfoque de ~[f] px). */
    private fun blurred(b: Bitmap, f: Int) = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(b, b.width / f, b.height / f, true), b.width, b.height, true)

    @Test
    fun sharpPassesBlurredIsFlagged() {
        val sharp = textured()
        val r0 = CaptureQuality.blurRatio(sharp)
        val r4 = CaptureQuality.blurRatio(blurred(sharp, 6))
        val r8 = CaptureQuality.blurRatio(blurred(sharp, 24))
        assertTrue("$r0 > $r4 > $r8", r0 > r4 && r4 > r8)
        assertTrue("nítida $r0", !CaptureQuality.blurry(r0))
        assertTrue("borrosa $r8", CaptureQuality.blurry(r8))
        assertTrue(r8 < r0)
    }
}
