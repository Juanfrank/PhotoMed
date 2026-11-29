package com.photomed.app.align

import android.graphics.Bitmap

/**
 * Calidad de la toma (panel de expertos, recomendación 43): nitidez relativa, independiente del contenido. Se compara la
 * energía del laplaciano a 360 px de ancho con la de la misma foto a 180 px: una foto desenfocada o movida pierde sobre
 * todo el detalle fino. En 40 fotos nítidas el valor más bajo fue 0,16; con desenfoque gaussiano de 4 px (a 1440 px)
 * la mediana fue 0,14 y con 8 px, 0,12. Por debajo de [BLUR_MIN] se avisa (no se impide guardar).
 */
object CaptureQuality {
    const val BLUR_MIN = 0.15f

    private fun lapVar(px: IntArray, w: Int, h: Int): Double {
        val g = FloatArray(px.size) { val c = px[it]; ((c shr 16 and 255) * 0.299f + (c shr 8 and 255) * 0.587f + (c and 255) * 0.114f) }
        var s = 0.0; var s2 = 0.0; var n = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val l = (4 * g[i] - g[i - 1] - g[i + 1] - g[i - w] - g[i + w]).toDouble()
            s += l; s2 += l * l; n++
        }
        return if (n == 0) 0.0 else s2 / n - (s / n) * (s / n)
    }

    /** Nitidez relativa de [bmp] (≈ 0,1 muy borrosa … > 0,3 nítida). */
    fun blurRatio(bmp: Bitmap): Float {
        fun at(w: Int): Double {
            val h = (w * bmp.height / bmp.width.toFloat()).toInt().coerceAtLeast(3)
            val b = Bitmap.createScaledBitmap(bmp, w, h, true)
            val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
            if (b !== bmp) b.recycle()
            return lapVar(px, w, h)
        }
        val coarse = at(180)
        return if (coarse <= 1e-6) 0f else (at(360) / coarse).toFloat()
    }

    fun blurry(ratio: Float) = ratio < BLUR_MIN
}
