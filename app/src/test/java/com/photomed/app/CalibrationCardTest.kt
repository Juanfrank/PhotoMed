package com.photomed.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import com.photomed.app.align.CalibrationCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalibrationCardTest {
    /** Escena: piel con textura, la tarjeta a [pxPerMm] girada [deg] y un tinte cálido. */
    private fun scene(pxPerMm: Float, deg: Float, warm: Boolean): Pair<IntArray, Pair<Int, Int>> {
        val w = 900; val h = 1200
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        c.drawColor(android.graphics.Color.rgb(196, 150, 125))
        val p = Paint(); val rnd = java.util.Random(3)
        repeat(400) { p.color = android.graphics.Color.rgb(170 + rnd.nextInt(30), 120 + rnd.nextInt(30), 100 + rnd.nextInt(20)); c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, 3f + rnd.nextFloat() * 6, p) }
        // un lunar oscuro y redondo que no debe confundirse con un cuadrado
        p.color = android.graphics.Color.rgb(40, 25, 20); c.drawCircle(200f, 900f, 14f, p)
        val card = CalibrationCard.render(pxPerMm)
        c.drawBitmap(card, Matrix().apply { postRotate(deg, card.width / 2f, card.height / 2f); postTranslate(300f, 300f) }, Paint(Paint.FILTER_BITMAP_FLAG))
        val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        if (warm) for (i in px.indices) { val v = px[i]
            px[i] = android.graphics.Color.rgb(minOf(255, ((v shr 16 and 255) * 1.08).toInt()), v shr 8 and 255, ((v and 255) * 0.85).toInt()) }
        return px to (w to h)
    }

    @Test
    fun findsCardScaleAndGrayUnderRotationAndCast() {
        for ((ppm, deg) in listOf(4f to 0f, 3f to 12f, 5f to -25f)) {
            val (px, wh) = scene(ppm, deg, warm = true)
            val r = CalibrationCard.detect(px, wh.first, wh.second)
            assertNotNull("ppm=$ppm deg=$deg", r)
            assertEquals("escala ppm=$ppm deg=$deg", 1f / ppm, r!!.mmPerPx, 0.04f / ppm)
            // el tinte cálido se ve en el gris (más rojo que azul) y las ganancias lo corrigen
            assertTrue(r.castB > 3f); assertTrue(r.gains[2] > r.gains[0])
        }
    }

    @Test
    fun cardImageForDocs() {
        System.getenv("CARD_PNG")?.let { d -> java.io.File(d, "tarjeta_calibracion.png").outputStream().use { CalibrationCard.render(10f).compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test
    fun noCardNoResult() {
        val (px, wh) = scene(4f, 0f, warm = false)
        // tapar la tarjeta: solo piel
        val w = wh.first
        for (y in 280 until 600) for (x in 280 until 700) px[y * w + x] = android.graphics.Color.rgb(196, 150, 125)
        assertNull(CalibrationCard.detect(px, wh.first, wh.second))
    }
}
