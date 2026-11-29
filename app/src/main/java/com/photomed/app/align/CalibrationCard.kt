package com.photomed.app.align

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Tarjeta de calibración de PhotoMed (panel de expertos, recomendaciones 31 y 42): del tamaño de una tarjeta de crédito
 * (85,6 × 54 mm), con cuatro cuadrados negros en las esquinas a distancia conocida (escala en mm en el plano de la
 * tarjeta), un parche blanco y uno gris neutro (balance de blancos y exposición de la sesión) y una barra de 50 mm para
 * comprobar que se imprimió al 100 %. Se coloca en el mismo plano que la zona, cerca de ella.
 */
object CalibrationCard {
    const val W_MM = 85.6f; const val H_MM = 54f
    /** Cuadrados de las esquinas: lado y centro (mm desde el borde). */
    const val SQ_MM = 8f; const val SQ_C = 7f
    /** Distancias entre centros de los cuadrados (horizontal y vertical). */
    const val DX_MM = W_MM - 2 * SQ_C; const val DY_MM = H_MM - 2 * SQ_C
    /** Parches: centro (mm) y lado. */
    const val PATCH_MM = 14f
    val WHITE_C = 28f to 27f; val GRAY_C = 57.6f to 27f
    /** Gris del parche (sRGB) y blanco. */
    const val GRAY_SRGB = 119; const val WHITE_SRGB = 243

    /** Dibujo de la tarjeta a [pxPerMm] (para imprimir y para las pruebas). */
    fun render(pxPerMm: Float): Bitmap {
        val w = (W_MM * pxPerMm).toInt(); val h = (H_MM * pxPerMm).toInt()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        c.drawColor(android.graphics.Color.rgb(WHITE_SRGB, WHITE_SRGB, WHITE_SRGB))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun sq(cx: Float, cy: Float, side: Float, col: Int) { p.color = col; val r = side / 2 * pxPerMm
            c.drawRect(cx * pxPerMm - r, cy * pxPerMm - r, cx * pxPerMm + r, cy * pxPerMm + r, p) }
        for (cx in listOf(SQ_C, W_MM - SQ_C)) for (cy in listOf(SQ_C, H_MM - SQ_C)) sq(cx, cy, SQ_MM, android.graphics.Color.BLACK)
        // parche blanco con borde fino (para verlo al recortar) y gris neutro
        p.style = Paint.Style.STROKE; p.strokeWidth = 0.2f * pxPerMm; p.color = android.graphics.Color.GRAY
        val r = PATCH_MM / 2 * pxPerMm
        c.drawRect(WHITE_C.first * pxPerMm - r, WHITE_C.second * pxPerMm - r, WHITE_C.first * pxPerMm + r, WHITE_C.second * pxPerMm + r, p)
        p.style = Paint.Style.FILL
        sq(GRAY_C.first, GRAY_C.second, PATCH_MM, android.graphics.Color.rgb(GRAY_SRGB, GRAY_SRGB, GRAY_SRGB))
        // barra de 50 mm (comprobación de la impresión) y nombre
        p.color = android.graphics.Color.BLACK
        c.drawRect(17.8f * pxPerMm, 43.5f * pxPerMm, 67.8f * pxPerMm, 44.5f * pxPerMm, p)
        p.textSize = 2.6f * pxPerMm
        c.drawText("PhotoMed · 50 mm", 17.8f * pxPerMm, 42.5f * pxPerMm, p)
        return b
    }

    /**
     * PDF A4 con cuatro tarjetas a tamaño real (imprimir al 100 %, sin «ajustar a la página») e instrucciones. Se
     * recomienda papel mate y plastificarla mate (el brillo falsea el blanco).
     */
    fun pdf(out: java.io.OutputStream, lines: List<String>) {
        val pt = 72f / 25.4f
        val doc = android.graphics.pdf.PdfDocument()
        val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val c = page.canvas
        val card = render(12f)
        for (i in 0 until 4) {
            val x = 20f * pt + (i % 2) * (W_MM + 10f) * pt; val y = 20f * pt + (i / 2) * (H_MM + 10f) * pt
            c.drawBitmap(card, null, android.graphics.RectF(x, y, x + W_MM * pt, y + H_MM * pt), Paint(Paint.FILTER_BITMAP_FLAG))
            c.drawRect(x, y, x + W_MM * pt, y + H_MM * pt, Paint().apply { style = Paint.Style.STROKE; strokeWidth = 0.3f; color = android.graphics.Color.LTGRAY })
        }
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f }
        var y = 20f * pt + 2 * (H_MM + 10f) * pt + 14f
        lines.forEach { l -> c.drawText(l, 20f * pt, y, tp); y += 15f }
        doc.finishPage(page); doc.writeTo(out); doc.close()
    }

    class Result(
        /** Centros de los cuadrados: arriba-izq., arriba-der., abajo-der., abajo-izq. (px). */
        val corners: List<Pt>,
        /** Milímetros por píxel en el plano de la tarjeta (media de los cuatro lados). */
        val mmPerPx: Float,
        /** Color medio (sRGB) del parche blanco y del gris. */
        val white: IntArray, val gray: IntArray,
    ) {
        /** Ganancias R, G, B que dejan el gris neutro y a su valor impreso (balance de blancos y exposición). */
        val gains: FloatArray get() = FloatArray(3) { i -> lin(GRAY_SRGB) / lin(gray[i]).coerceAtLeast(1e-4f) }
        /** Diferencia del parche gris con un gris neutro (b* aprox.: + amarillo, − azul), para avisar. */
        val castB: Float get() = ((gray[0] + gray[1]) / 2f - gray[2]) / 255f * 100f
        /** Contorno de la tarjeta (px), del orden de [corners], ampliado al borde de la tarjeta. */
        fun outline(): List<Pt> {
            val (a, b, c, d) = corners
            fun at(u: Float, v: Float): Pt { // u, v en mm desde el centro del cuadrado arriba-izq.
                val s = u / DX_MM; val t = v / DY_MM
                val top = Pt(a.x + (b.x - a.x) * s, a.y + (b.y - a.y) * s); val bot = Pt(d.x + (c.x - d.x) * s, d.y + (c.y - d.y) * s)
                return Pt(top.x + (bot.x - top.x) * t, top.y + (bot.y - top.y) * t)
            }
            return listOf(at(-SQ_C, -SQ_C), at(W_MM - SQ_C, -SQ_C), at(W_MM - SQ_C, H_MM - SQ_C), at(-SQ_C, H_MM - SQ_C))
        }
    }

    private fun lin(v: Int): Float { val c = v / 255f; return if (c <= 0.04045f) c / 12.92f else Math.pow(((c + 0.055f) / 1.055f).toDouble(), 2.4).toFloat() }

    private class Blob(val cx: Float, val cy: Float, val area: Int, val side: Float)

    /**
     * Busca la tarjeta en una imagen ARGB: cuadrados oscuros, compactos y de tamaño parecido, cuatro de ellos formando
     * un rectángulo de proporción 71,6 : 40; después lee los parches. null si no está (o no se ve entera).
     */
    fun detect(px: IntArray, w: Int, h: Int): Result? {
        val lum = IntArray(px.size) { val c = px[it]; ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000 }
        val thr = run { val hist = IntArray(256); lum.forEach { hist[it]++ }; var acc = 0; var p10 = 0
            for (i in 0..255) { acc += hist[i]; if (acc >= px.size * 0.10) { p10 = i; break } }
            min(90, max(40, p10)) }
        val label = IntArray(px.size) { -1 }
        val blobs = ArrayList<Blob>()
        val stack = IntArray(px.size)
        for (i in px.indices) {
            if (label[i] >= 0 || lum[i] >= thr) continue
            var sp = 0; stack[sp++] = i; label[i] = blobs.size
            var n = 0; var sx = 0L; var sy = 0L; var x0 = w; var x1 = 0; var y0 = h; var y1 = 0
            while (sp > 0) {
                val k = stack[--sp]; val x = k % w; val y = k / w
                n++; sx += x; sy += y; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
                for ((dx, dy) in arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val xx = x + dx; val yy = y + dy
                    if (xx < 0 || yy < 0 || xx >= w || yy >= h) continue
                    val kk = yy * w + xx
                    if (label[kk] < 0 && lum[kk] < thr) { label[kk] = blobs.size; stack[sp++] = kk }
                }
            }
            val bw = x1 - x0 + 1; val bh = y1 - y0 + 1
            val fill = n.toFloat() / (bw * bh)
            // cuadrado: lleno (también girado hasta ~45°: llena ≥ 0,5 de su recuadro) y proporción ~1
            if (n >= 25 && fill > 0.5f && bw.toFloat() / bh in 0.6f..1.65f) blobs += Blob(sx.toFloat() / n, sy.toFloat() / n, n, kotlin.math.sqrt(n.toFloat()))
            else blobs += Blob(-1f, -1f, 0, 0f)
        }
        val cands = blobs.filter { it.area > 0 }.sortedByDescending { it.area }.take(24)
        var best: Pair<Float, List<Blob>>? = null
        for (i in cands.indices) for (j in i + 1 until cands.size) for (k in j + 1 until cands.size) for (l in k + 1 until cands.size) {
            val q = listOf(cands[i], cands[j], cands[k], cands[l])
            val amax = q.maxOf { it.area }; val amin = q.minOf { it.area }
            if (amin < amax * 0.45f) continue
            val o = order(q) ?: continue
            val top = d(o[0], o[1]); val bot = d(o[3], o[2]); val left = d(o[0], o[3]); val right = d(o[1], o[2])
            val longS = (top + bot) / 2; val shortS = (left + right) / 2
            val ratio = longS / shortS
            if (abs(ratio - DX_MM / DY_MM) > 0.35f) continue
            if (abs(top - bot) / longS > 0.3f || abs(left - right) / shortS > 0.3f) continue
            // tamaño de los cuadrados coherente con la distancia entre ellos (lado 8 mm frente a 71,6 mm)
            val expSide = longS * SQ_MM / DX_MM
            val side = q.map { it.side }.average().toFloat()
            if (side !in expSide * 0.6f..expSide * 1.5f) continue
            val err = abs(ratio - DX_MM / DY_MM) + abs(side / expSide - 1f)
            if (best == null || err < best.first) best = err to o
        }
        val o = best?.second ?: return null
        val corners = o.map { Pt(it.cx, it.cy) }
        val mm = (DX_MM / d(o[0], o[1]) + DX_MM / d(o[3], o[2]) + DY_MM / d(o[0], o[3]) + DY_MM / d(o[1], o[2])) / 4f
        fun sample(c: Pair<Float, Float>): IntArray? {
            val (a, b, cc, dd) = corners
            val s = (c.first - SQ_C) / DX_MM; val t = (c.second - SQ_C) / DY_MM
            val half = PATCH_MM * 0.3f / mm
            val top = Pt(a.x + (b.x - a.x) * s, a.y + (b.y - a.y) * s); val bot = Pt(dd.x + (cc.x - dd.x) * s, dd.y + (cc.y - dd.y) * s)
            val p = Pt(top.x + (bot.x - top.x) * t, top.y + (bot.y - top.y) * t)
            var r = 0L; var g = 0L; var bl = 0L; var n = 0
            for (y in (p.y - half).toInt()..(p.y + half).toInt()) for (x in (p.x - half).toInt()..(p.x + half).toInt()) {
                if (x < 0 || y < 0 || x >= w || y >= h) return null
                val v = px[y * w + x]; r += v shr 16 and 255; g += v shr 8 and 255; bl += v and 255; n++
            }
            return if (n == 0) null else intArrayOf((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
        }
        val white = sample(WHITE_C) ?: return null; val gray = sample(GRAY_C) ?: return null
        // el gris debe ser más oscuro que el blanco (si no, no es la tarjeta)
        if (gray.sum() >= white.sum() * 0.9f) return null
        return Result(corners, mm, white, gray)
    }

    private fun d(a: Blob, b: Blob) = hypot(a.cx - b.cx, a.cy - b.cy)

    /** Ordena cuatro centros como arriba-izq., arriba-der., abajo-der., abajo-izq.; el lado largo, arriba. null si no es convexo. */
    private fun order(q: List<Blob>): List<Blob>? {
        val cx = q.map { it.cx }.average().toFloat(); val cy = q.map { it.cy }.average().toFloat()
        val s = q.sortedBy { kotlin.math.atan2(it.cy - cy, it.cx - cx) } // en sentido horario en imagen (y hacia abajo)
        // empezar por el de arriba a la izquierda (menor x + y)
        val start = s.indices.minBy { s[it].cx + s[it].cy }
        var o = List(4) { s[(start + it) % 4] }
        // el lado largo (o[0]→o[1]) debe ser el mayor
        if (d(o[0], o[1]) < d(o[1], o[2])) o = listOf(o[3], o[0], o[1], o[2])
        // convexidad: productos cruzados del mismo signo
        val cr = (0 until 4).map { i -> val a = o[i]; val b = o[(i + 1) % 4]; val c = o[(i + 2) % 4]
            (b.cx - a.cx) * (c.cy - b.cy) - (b.cy - a.cy) * (c.cx - b.cx) }
        return if (cr.all { it > 0 } || cr.all { it < 0 }) o else null
    }
}
