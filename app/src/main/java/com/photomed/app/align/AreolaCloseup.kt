package com.photomed.app.align

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Areolas en un primer plano de mamas (toma de frente, guía BREASTS): a esa distancia la areola es una mancha grande
 * (radio ≈ 2,5–7 % del ancho de la foto) **más oscura y más roja** que la piel de alrededor (en 26 fotos clínicas de
 * Wikimedia Commons, mediana −11 de L* y +6 de a* frente a la piel cercana). Por eso aquí se busca por color, no solo
 * por oscuridad como en el cuerpo entero ([TorsoMarks.frontMarks]):
 *
 * 1. Puntuación por píxel: (L* de la piel de referencia − L*) + [RED] × (a* − a* de referencia); la referencia es la
 *    media local de la piel (desenfoque normalizado amplio), así la luz desigual no cuenta.
 * 2. Manchas: media de la puntuación en un disco menos la del anillo que lo rodea, a cuatro radios; solo con piel
 *    alrededor (no en el borde de la foto ni de la silueta).
 * 3. Pareja: dos manchas a una altura parecida, separadas el 30–85 % del ancho de la piel a esa altura, centradas
 *    respecto de su línea media y de tamaño parecido; la de mayor puntuación mínima, si pasa [MIN].
 *
 * Devuelve el centro de cada areola (unidades del ancho; izquierda de la imagen primero) o null. Validado con las
 * fotos clínicas (prueba AreolaCloseupTest): 77 % de aciertos dentro de la areola, frente al 15 % del detector de
 * cuerpo entero en las mismas fotos.
 */
object AreolaCloseup {
    /** Ancho de trabajo (px). */
    private const val W = 360
    /** Peso del rojo frente a la oscuridad. */
    const val RED = 4f
    /** Puntuación mínima de cada areola de la pareja. */
    const val MIN = 15f
    private val RADII = floatArrayOf(0.025f, 0.035f, 0.05f, 0.07f)

    /** Fracción máxima de ropa en la franja del pecho de la pareja. */
    const val MAX_CLOTHES = 0.08f

    private fun clothesShare(c: ZoneCriteria.Classes, w: Int, h: Int, x0: Int, x1: Int, y0: Int, y1: Int): Float {
        var n = 0; var m = 0
        for (y in max(0, y0)..min(h - 1, y1)) for (x in max(0, x0)..min(w - 1, x1)) {
            n++; if (c.at(x * c.width / w, y * c.height / h) == FaceLabels.CLOTHES) m++ }
        return if (n == 0) 0f else m / n.toFloat()
    }

    private class Cand(val score: Float, val x: Int, val y: Int, val r: Int)

    fun find(c: ZoneCriteria.Classes, hi: ZoneCriteria.Hi?): Pair<Pt, Pt>? = scored(c, hi)?.takeIf { it.third >= MIN }?.let { it.first to it.second }

    /** La mejor pareja con su puntuación (la menor de las dos), sin el umbral. */
    fun scored(c: ZoneCriteria.Classes, hi: ZoneCriteria.Hi?): Triple<Pt, Pt, Float>? {
        val px: IntArray; val pw: Int; val ph: Int
        when {
            hi != null -> { px = hi.px; pw = hi.w; ph = hi.h }
            c.rgb != null -> { px = c.rgb; pw = c.width; ph = c.height }
            else -> return null
        }
        val w = min(W, pw); val h = max(1, (ph.toLong() * w / pw).toInt())
        // imagen de trabajo (promedio de cada celda) y piel de la segmentación
        val sub = IntArray(w * h)
        val sx = pw / w.toFloat(); val sy = ph / h.toFloat()
        for (y in 0 until h) for (x in 0 until w) {
            val x0 = (x * sx).toInt(); val y0 = (y * sy).toInt()
            val x1 = max(x0 + 1, ((x + 1) * sx).toInt().coerceAtMost(pw)); val y1 = max(y0 + 1, ((y + 1) * sy).toInt().coerceAtMost(ph))
            var r = 0; var g = 0; var b = 0; var n = 0
            var yy = y0; while (yy < y1) { var xx = x0; while (xx < x1) { val p = px[yy * pw + xx]; r += (p shr 16) and 255; g += (p shr 8) and 255; b += p and 255; n++; xx += 2 }; yy += 2 }
            sub[y * w + x] = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
        val skin = BooleanArray(w * h) { i ->
            c.at((i % w) * c.width / w, (i / w) * c.height / h) == FaceLabels.BODY_SKIN }
        if (skin.count { it } < 0.1f * w * h) return null
        // pecho tapado: ropa en el centro del tronco (entre el 15 y el 60 % de la altura de la piel y en su 60 % central)
        run {
            var sx0 = w; var sx1 = -1; var sy0 = h; var sy1 = -1
            for (i in skin.indices) if (skin[i]) { val x = i % w; val y = i / w; sx0 = min(sx0, x); sx1 = max(sx1, x); sy0 = min(sy0, y); sy1 = max(sy1, y) }
            val bw = sx1 - sx0; val bh = sy1 - sy0
            if (clothesShare(c, w, h, sx0 + (0.2f * bw).toInt(), sx1 - (0.2f * bw).toInt(), sy0 + (0.15f * bh).toInt(), sy0 + (0.6f * bh).toInt()) > MAX_CLOTHES) return null
        }
        val lab = LabImage.fromArgb(sub, w, h)
        val sg = 0.08f * w
        val refL = SkinLesions.blurNorm(lab.l, skin, w, h, sg); val refA = SkinLesions.blurNorm(lab.a, skin, w, h, sg)
        val all = BooleanArray(w * h) { true }
        val raw = FloatArray(w * h) { i -> (refL[i] - lab.l[i]) + RED * (lab.a[i] - refA[i]) }
        val sc = SkinLesions.blurNorm(raw, all, w, h, max(0.8f, 0.006f * w)).also { for (i in it.indices) if (!skin[i]) it[i] = 0f }
        val disks = Disks(sc, w, h); val skinD = Disks(FloatArray(w * h) { if (skin[it]) 1f else 0f }, w, h)
        val cands = ArrayList<Cand>()
        for (f in RADII) {
            val r = max(2, (f * w).toInt())
            val ri = (1.4f * r).roundToInt(); val ro = (2.2f * r).roundToInt(); val cov = (1.6f * r).roundToInt()
            val resp = FloatArray(w * h) { Float.NEGATIVE_INFINITY }
            Par.rows(h) { ya, yb -> for (y in ya until yb) for (x in 0 until w) {
                if (!skin[y * w + x]) continue
                // piel alrededor (fuera de la foto cuenta como no piel)
                if (skinD.sum(x, y, cov) / Disks.area(cov) < 0.9f) continue
                val (si, ni) = disks.sumCount(x, y, r)
                val (sm, nm) = disks.sumCount(x, y, ri); val (so, no) = disks.sumCount(x, y, ro)
                if (no - nm <= 0 || ni <= 0) continue
                resp[y * w + x] = si / ni - (so - sm) / (no - nm)
            } }
            // máximos locales en una ventana de 2r+1
            for (y in 0 until h) for (x in 0 until w) {
                val v = resp[y * w + x]; if (v <= 1f) continue
                var isMax = true
                var yy = max(0, y - r); while (isMax && yy <= min(h - 1, y + r)) {
                    var xx = max(0, x - r); while (xx <= min(w - 1, x + r)) { if (resp[yy * w + xx] > v) { isMax = false; break }; xx++ }; yy++ }
                if (isMax) cands += Cand(v, x, y, r)
            }
        }
        val keep = ArrayList<Cand>()
        for (cd in cands.sortedByDescending { it.score }) {
            if (keep.none { k -> kotlin.math.hypot((k.x - cd.x).toFloat(), (k.y - cd.y).toFloat()) <= max(k.r, cd.r) }) keep += cd
            if (keep.size >= 40) break
        }
        var best: Triple<Float, Cand, Cand>? = null
        for (i in keep.indices) for (j in i + 1 until keep.size) {
            val p = keep[i]; val q = keep[j]
            if (abs(p.y - q.y) > 0.12f * w) continue
            val y = (p.y + q.y) / 2
            var l = -1; var rr = -1; for (x in 0 until w) if (skin[y * w + x]) { if (l < 0) l = x; rr = x }
            if (l < 0 || rr - l < 10) continue
            val sw = (rr - l).toFloat(); val mid = (rr + l) / 2f; val dx = abs(p.x - q.x).toFloat()
            if (dx < 0.3f * sw || dx > 0.85f * sw) continue
            if (abs((p.x + q.x) / 2f - mid) > 0.12f * sw) continue
            if (max(p.r, q.r) / min(p.r, q.r).toFloat() > 2.1f) continue
            // con ropa (bikini, sujetador) en la franja del pecho entre las dos, las areolas están tapadas
            if (clothesShare(c, w, h, min(p.x, q.x) - p.r, max(p.x, q.x) + p.r, min(p.y, q.y) - 3 * p.r, max(p.y, q.y) + 3 * p.r) > MAX_CLOTHES) continue
            val s = min(p.score, q.score)
            if (best == null || s > best.first) best = Triple(s, p, q)
        }
        val (s, p, q) = best ?: return null
        val k = w.toFloat()
        val a = Pt((p.x + 0.5f) / k, (p.y + 0.5f) / k); val b = Pt((q.x + 0.5f) / k, (q.y + 0.5f) / k)
        return if (a.x <= b.x) Triple(a, b, s) else Triple(b, a, s)
    }

    /** Sumas en discos con prefijos por fila (un tramo por fila del disco). */
    private class Disks(v: FloatArray, private val w: Int, private val h: Int) {
        private val p = DoubleArray(h * (w + 1))
        init { for (y in 0 until h) { var a = 0.0; for (x in 0 until w) { a += v[y * w + x]; p[y * (w + 1) + x + 1] = a } } }
        /** Suma y número de píxeles del disco (solo dentro de la imagen). */
        fun sumCount(x: Int, y: Int, r: Int): Pair<Float, Int> {
            var s = 0.0; var n = 0
            for (dy in -r..r) {
                val yy = y + dy; if (yy < 0 || yy >= h) continue
                val hw = sqrt((r * r - dy * dy).toFloat()).toInt()
                val x0 = max(0, x - hw); val x1 = min(w - 1, x + hw); if (x1 < x0) continue
                s += p[yy * (w + 1) + x1 + 1] - p[yy * (w + 1) + x0]; n += x1 - x0 + 1
            }
            return s.toFloat() to n
        }
        fun sum(x: Int, y: Int, r: Int) = sumCount(x, y, r).first
        companion object {
            /** Píxeles de un disco completo de radio [r]. */
            fun area(r: Int): Float { var n = 0; for (dy in -r..r) n += 2 * sqrt((r * r - dy * dy).toFloat()).toInt() + 1; return n.toFloat() }
        }
    }
}
