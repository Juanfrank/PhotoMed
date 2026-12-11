package com.photomed.app.align

import com.photomed.app.i18n.trn
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Planos y líneas de referencia de la cara en la foto (tejidos blandos; aproximaciones fotográficas de las referencias
 * cefalométricas, no medidas radiológicas):
 *
 * - **Plano de Frankfurt** (horizontal de Frankfurt): del tragion (borde superior del conducto auditivo; aquí, el contorno
 *   de la cara junto al trago) al orbitale (punto más bajo del reborde orbitario; aquí, la piel bajo el ojo). Es la
 *   referencia para orientar la cabeza: en una toma estandarizada queda paralelo al suelo. De frente se ve de canto (una
 *   recta por los dos orbitales) y la altura del tragion frente al orbitale estima el cabeceo.
 * - **Línea bipupilar** y **línea media facial** (perpendicular a la bipupilar por el punto medio de los cantos internos):
 *   simetría; desviación de la punta nasal, del labio y del mentón.
 * - De perfil (silueta): **meridiano cero** de González-Ulloa (perpendicular a Frankfurt por el nasion; el mentón —
 *   pogonion— debería quedar sobre ella o justo detrás), **línea E** de Ricketts (punta nasal → pogonion; en el adulto,
 *   labio superior ≈ 4 mm y labio inferior ≈ 2 mm por detrás), **línea S** de Steiner (columela → pogonion; con un perfil
 *   equilibrado los labios la tocan), **ángulo nasolabial** (90–110°), **ángulo nasofrontal** (ideal ≈ 130°, aceptable
 *   127–142°) y **línea de Camper** (ala nasal → tragion; ≈ 10° con Frankfurt).
 *
 * Coordenadas en unidades del ancho de la foto; [sc]: mm por unidad (null: sin mm, solo ángulos y proporciones).
 */
object ReferencePlanes {
    /** Malla de MediaPipe: orbitale (piel sobre el reborde orbitario inferior) y tragion (contorno junto al trago). */
    val ORBITALE_R = 119; val ORBITALE_L = 348
    val TRAGION_R = intArrayOf(234, 93); val TRAGION_L = intArrayOf(454, 323)
    /** Línea media de la malla, de la frente al mentón. */
    private val MIDLINE = intArrayOf(10, 151, 9, 8, 168, 6, 197, 195, 5, 4, 1, 2, 164, 0, 13, 14, 17, 18, 200, 199, 175, 152)
    /** Desplazamiento de la punta nasal (en interpupilares) a partir del cual la cara se trata como oblicua. */
    const val OBLIQUE_YAW = 0.15f

    /**
     * Tragion y orbitale (lado izquierdo del paciente, x > 0) en el modelo 3D canónico de la malla ([HeadModel], cm; y arriba,
     * z hacia la cámara). El tragion no está en la malla: queda ≈ 1 cm por detrás del contorno de la cara junto a la oreja
     * (malla 454, `oval_8`, a (7,66; 0,67; −2,44)) y a ≈ 8 cm del orbitale. El orbitale, ≈ 1,5 cm bajo la pupila y por
     * detrás del párpado. La altura del tragion inclina la recta orbitale–tragion del modelo lo mismo que el modelo se aparta
     * del plano de Frankfurt (ver [Standardization.PITCH_ZERO] y la calibración de [HeadPose]), así que con la cabeza en
     * Frankfurt la recta proyectada queda horizontal de perfil.
     */
    private val ORBITALE_3D = floatArrayOf(3.2f, 1.1f, 3.1f)
    private val TRAGION_3D: FloatArray = run {
        // cabeceo crudo del modelo con la cabeza en Frankfurt: 0,85·4 + 2,44 ≈ 5,8° (mirando abajo)
        val sp = kotlin.math.sin(Math.toRadians(0.85 * Standardization.PITCH_ZERO + 2.44)).toFloat()
        val dz = -3.5f - ORBITALE_3D[2]
        floatArrayOf(7.6f, ORBITALE_3D[1] + sp * dz, -3.5f)
    }
    private fun mirror(p: FloatArray) = floatArrayOf(-p[0], p[1], p[2])

    /** Pose de la cabeza por el ajuste de la malla al modelo 3D (null si el ajuste es malo). */
    fun poseOf(mesh: List<Pt>): HeadPose.Fit? =
        runCatching { HeadPose.fit(FaceAnnotations.keysFromMesh(mesh)) }.getOrNull()?.takeIf { it.rms < 1.0f }

    /** Tragion derecho e izquierdo del paciente proyectados desde el modelo 3D con la pose de [fit]. */
    fun tragions(fit: HeadPose.Fit): Pair<Pt, Pt> = fit.project(mirror(TRAGION_3D)) to fit.project(TRAGION_3D)

    /** Cabeceo respecto de Frankfurt (+ barbilla arriba), por la pose de la malla calibrada (ver [Standardization]). */
    fun frankfurtPitch(fit: HeadPose.Fit): Float = fit.pitch + Standardization.PITCH_ZERO

    private fun d(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)
    private fun mid(a: Pt, b: Pt) = Pt((a.x + b.x) / 2, (a.y + b.y) / 2)
    private fun deg(r: Double) = Math.toDegrees(r).toFloat()
    /** Recta por [a] y [b] prolongada [k] veces su longitud por cada lado. */
    private fun extend(a: Pt, b: Pt, k: Float): List<Pt> {
        val vx = b.x - a.x; val vy = b.y - a.y
        return listOf(Pt(a.x - vx * k, a.y - vy * k), Pt(b.x + vx * k, b.y + vy * k))
    }
    /** Ángulo (°, 0–180) en [v] entre [a] y [b]. */
    fun angle(a: Pt, v: Pt, b: Pt): Float? {
        val ax = a.x - v.x; val ay = a.y - v.y; val bx = b.x - v.x; val by = b.y - v.y
        val n = hypot(ax, ay) * hypot(bx, by); if (n < 1e-9f) return null
        return deg(acos(((ax * bx + ay * by) / n).coerceIn(-1f, 1f).toDouble()))
    }
    /** Inclinación (°) de la recta a→b respecto de la horizontal de la foto (−90..90). */
    fun tilt(a: Pt, b: Pt): Float { var t = deg(atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())); if (t > 90f) t -= 180f; if (t < -90f) t += 180f; return t }
    /** Distancia con signo de [p] a la recta a→b (positiva a la izquierda del sentido a→b, en la imagen). */
    private fun signedDist(p: Pt, a: Pt, b: Pt): Float { val l = d(a, b).coerceAtLeast(1e-9f); return ((b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)) / l }

    private fun metrics(name: String, f: List<Pair<String, Float>>, sc: Pair<Float, String>?) =
        LineMetrics(name, scale = sc?.second ?: "relativa", features = f)

    /**
     * De frente u oblicua, con la malla: Frankfurt (y, de frente, la bipupilar y la línea media). [oblique]: solo el lado
     * visible (el del contorno más alejado de la nariz).
     */
    fun fromMesh(mesh: List<Pt>, sc: Pair<Float, String>?): List<AnnotLine> {
        if (mesh.size < 468) return emptyList()
        val out = ArrayList<AnnotLine>()
        val pr = if (mesh.size > 473) mesh[468] else mid(mesh[33], mesh[133]); val pl = if (mesh.size > 473) mesh[473] else mid(mesh[263], mesh[362])
        val ipd = d(pr, pl).coerceAtLeast(1e-5f)
        val ex = Pt((pl.x - pr.x) / ipd, (pl.y - pr.y) / ipd)
        var up = Pt(ex.y, -ex.x); if (up.y > 0) up = Pt(-up.x, -up.y)
        val mm = sc?.first
        // pose de la cabeza: el tragion real (detrás del contorno) y el cabeceo respecto de Frankfurt salen del modelo 3D
        val fit = poseOf(mesh)
        fun contour(idx: IntArray) = mid(mesh[idx[0]], mesh[idx[1]])
        val (tR, tL) = fit?.let { tragions(it) } ?: (contour(TRAGION_R) to contour(TRAGION_L))
        val oR = mesh[ORBITALE_R]; val oL = mesh[ORBITALE_L]
        val pitch = fit?.let { trn("Cabeceo respecto de Frankfurt (+ barbilla arriba), °") to frankfurtPitch(it) }
        // giro: la nariz se aparta del punto medio de los cantos internos
        val canthi = mid(mesh[133], mesh[362])
        val yaw = ((mesh[1].x - canthi.x) * ex.x + (mesh[1].y - canthi.y) * ex.y) / ipd
        val oblique = abs(yaw) > OBLIQUE_YAW
        if (!oblique) {
            // Frankfurt de canto: recta por los dos orbitales, prolongada hasta los tragiones
            val fh = listOf(projectOn(tR, oR, oL), projectOn(tL, oR, oL))
            val f = listOfNotNull(
                trn("Plano de Frankfurt respecto de la horizontal de la foto, °") to tilt(oR, oL),
                trn("Plano de Frankfurt respecto de la línea bipupilar, °") to (tilt(oR, oL) - tilt(pr, pl)), pitch)
            out += AnnotLine(AnnotLayer.PLANES, fh, false, metrics = metrics(trn("Plano de Frankfurt"), f, sc))
            listOf(oR, oL, tR, tL).forEach { out += dot(it, 0.006f) }
            // bipupilar
            out += AnnotLine(AnnotLayer.PLANES, extend(pr, pl, 0.6f), false, metrics = metrics(trn("Línea bipupilar"),
                listOf(trn("Inclinación respecto de la horizontal de la foto, °") to tilt(pr, pl)), sc))
            // línea media: perpendicular a la bipupilar por el punto medio de los cantos internos
            val top = Pt(canthi.x + up.x * 1.3f * ipd, canthi.y + up.y * 1.3f * ipd); val bot = Pt(canthi.x - up.x * 2.4f * ipd, canthi.y - up.y * 2.4f * ipd)
            fun lateral(q: Pt) = ((q.x - canthi.x) * ex.x + (q.y - canthi.y) * ex.y).let { if (mm != null) it * mm else it / ipd * 100f }
            val unit = if (mm != null) "mm" else trn("% de la interpupilar")
            out += AnnotLine(AnnotLayer.PLANES, listOf(top, bot), false, metrics = metrics(trn("Línea media facial"), listOf(
                trn("Desviación de la punta nasal (+ hacia el lado izquierdo del paciente), %1\$s").replace("%1\$s", unit) to lateral(mesh[1]),
                trn("Desviación del labio superior, %1\$s").replace("%1\$s", unit) to lateral(mesh[0]),
                trn("Desviación del mentón, %1\$s").replace("%1\$s", unit) to lateral(mesh[152])), sc))
        } else {
            // oblicua: el lado visible es el de la oreja más alejada de la nariz; orbitale de la malla, tragion del modelo 3D
            val rightVisible = d(tR, mesh[1]) > d(tL, mesh[1])
            val o = if (rightVisible) oR else oL; val t = if (rightVisible) tR else tL
            // sin modelo 3D, la oreja fuera del encuadre deja sin tragion
            if (fit == null && (t.x < 0.01f || t.x > 0.99f || t.y < 0.01f)) return out
            val oFar = if (rightVisible) oL else oR
            // con la pose 3D y los dos ojos a la vista (giro < 50°): el plano en perspectiva, del tragion visible a los dos
            // orbitales (el tragion del otro lado queda tapado por la cabeza y no se dibuja)
            val whole = fit != null && abs(fit.yaw) < 50f
            val f = listOfNotNull(trn("Plano de Frankfurt respecto de la horizontal de la foto, °") to tilt(t, o),
                if (whole) trn("Plano de Frankfurt respecto de la línea bipupilar, °") to (tilt(oR, oL) - tilt(pr, pl)) else null, pitch)
            out += if (whole) AnnotLine(AnnotLayer.PLANES, listOf(t, o, oFar), false, metrics = metrics(trn("Plano de Frankfurt"), f, sc))
                else AnnotLine(AnnotLayer.PLANES, extend(t, o, 0.25f), false, metrics = metrics(trn("Plano de Frankfurt"), f, sc))
            out += dot(o, 0.006f); out += dot(t, 0.006f)
            if (whole) {
                out += dot(oFar, 0.006f)
                // bipupilar: las dos pupilas se ven
                out += AnnotLine(AnnotLayer.PLANES, extend(pr, pl, 0.6f), false, metrics = metrics(trn("Línea bipupilar"),
                    listOf(trn("Inclinación respecto de la horizontal de la foto, °") to tilt(pr, pl)), sc))
                // línea media: el perfil medio de la malla (frente, dorso y punta nasal, labios y mentón), que en oblicua
                // ya no es recta; sin desviaciones, que en perspectiva no son medibles en la foto
                out += AnnotLine(AnnotLayer.PLANES, MIDLINE.map { mesh[it] }, false)
            }
        }
        return out
    }

    private fun projectOn(p: Pt, a: Pt, b: Pt): Pt {
        val vx = b.x - a.x; val vy = b.y - a.y; val l2 = (vx * vx + vy * vy).coerceAtLeast(1e-12f)
        val t = ((p.x - a.x) * vx + (p.y - a.y) * vy) / l2
        return Pt(a.x + vx * t, a.y + vy * t)
    }

    private fun dot(c: Pt, r: Float) = AnnotLine(AnnotLayer.PLANES, (0 until 10).map { i -> val a = i * Math.PI * 2 / 10
        Pt(c.x + r * kotlin.math.cos(a).toFloat(), c.y + r * kotlin.math.sin(a).toFloat()) }, closed = true, filled = true)

    /** Punta nasal de la malla o de ML Kit (null sin ellas). */
    fun noseOf(mesh: List<Pt>?, points: Map<String, Pt>): Pt? = mesh?.takeIf { it.size >= 468 }?.get(1) ?: points[Landmarks.NOSE_BASE] ?: points[Landmarks.NOSE]

    /** ¿El perfil mira hacia la derecha de la foto? Por la malla o ML Kit (la nariz por delante de la oreja); null sin ellos. */
    fun facingRight(mesh: List<Pt>?, points: Map<String, Pt>): Boolean? {
        if (mesh != null && mesh.size >= 468) {
            val ear = listOf(mid(mesh[TRAGION_R[0]], mesh[TRAGION_R[1]]), mid(mesh[TRAGION_L[0]], mesh[TRAGION_L[1]])).maxBy { abs(it.x - mesh[1].x) }
            return mesh[1].x > ear.x
        }
        val nose = points[Landmarks.NOSE_BASE] ?: points[Landmarks.NOSE] ?: return null
        val ear = listOfNotNull(points[Landmarks.EAR_L], points[Landmarks.EAR_R]).maxByOrNull { abs(it.x - nose.x) } ?: return null
        return nose.x > ear.x
    }

    /**
     * Tragion, orbitale y ala nasal del lado visible de un perfil: de la malla (el tragion más alejado de la nariz es el
     * de la oreja que se ve) o, sin ella, de los puntos de ML Kit (oreja y ojo; el orbitale, bajo el ojo).
     */
    fun profileAnchors(p: Profile, mesh: List<Pt>?, points: Map<String, Pt>): Triple<Pt?, Pt?, Pt?> {
        if (mesh != null && mesh.size >= 468) {
            val (tR, tL) = poseOf(mesh)?.let { tragions(it) }
                ?: (mid(mesh[TRAGION_R[0]], mesh[TRAGION_R[1]]) to mid(mesh[TRAGION_L[0]], mesh[TRAGION_L[1]]))
            val right = d(tR, p.pronasale) >= d(tL, p.pronasale)
            return Triple(if (right) tR else tL, mesh[if (right) ORBITALE_R else ORBITALE_L], mesh[if (right) 129 else 358])
        }
        // ML Kit: la oreja que se ve (detrás de la nariz) y el ojo de ese lado
        val sides = listOf(Landmarks.EAR_L to Landmarks.EYE_L, Landmarks.EAR_R to Landmarks.EYE_R)
            .mapNotNull { (e, y) -> points[e]?.let { ear -> points[y]?.let { eye -> ear to eye } } }
        val (ear, eye) = sides.maxByOrNull { d(it.first, p.pronasale) } ?: return Triple(null, null, null)
        // orbitale: ≈ 0,12 de la distancia ojo–oreja por debajo del ojo (reborde orbitario inferior)
        val l = d(ear, eye); var nx = -(eye.y - ear.y) / l; var ny = (eye.x - ear.x) / l
        if (ny < 0) { nx = -nx; ny = -ny }
        return Triple(ear, Pt(eye.x + nx * 0.12f * l, eye.y + ny * 0.12f * l), null)
    }

    /** Puntos del perfil hallados en la silueta (unidades del ancho). Los de debajo del labio superior pueden faltar
     *  (foto cortada o ropa que tapa el mentón). */
    class Profile(val glabella: Pt, val nasion: Pt, val pronasale: Pt, val columella: Pt, val subnasale: Pt, val labraleSup: Pt,
                  val stomion: Pt?, val labraleInf: Pt?, val mentolabial: Pt?, val pogonion: Pt?, val faceRight: Boolean)

    @Volatile internal var why: String = ""

    /**
     * Puntos del perfil en la silueta del paciente ([mask], foto de [imgW]×[imgH]):
     * 1. hacia dónde mira: el borde con más relieve (nariz, labios, mentón) frente a la nuca, o [faceRightHint] si se sabe
     *    por la malla o por ML Kit;
     * 2. el borde anterior de la cabeza, fila a fila y sin saltos (la ropa o el pelo que sobresalen no lo desvían);
     * 3. sus salientes y entrantes con un relieve mínimo, y en ellos la secuencia glabela–nasion–punta nasal–subnasal–labio
     *    superior–estomion–labio inferior–surco mentolabial–pogonion; se elige la de nariz más marcada (la nariz no tiene que
     *    ser lo más saliente: con la cabeza levantada lo es a veces el labio).
     */
    fun profilePoints(mask: Mask, imgW: Int, imgH: Int, faceRightHint: Boolean? = null,
                      /** Punta nasal de la malla o de ML Kit (unidades del ancho): la secuencia tiene que estar en esa cara. */
                      noseHint: Pt? = null): Profile? {
        val mw = mask.width; val mh = mask.height; val ky = imgH / imgW.toFloat()
        // tramos de cada fila
        val runs = Array(mh) { y -> val r = ArrayList<IntArray>(); var x = 0
            while (x < mw) { if (mask[x, y]) { val a = x; while (x < mw && mask[x, y]) x++; if (x - a > 1) r += intArrayOf(a, x) } else x++ }; r }
        val rows = (0 until mh).filter { runs[it].isNotEmpty() }
        if (rows.size < mh / 4) { why = "silueta"; return null }
        val y0 = rows.first(); val y1 = rows.last()
        val mid = rows.filter { it in y0 + (y1 - y0) * 2 / 10..y0 + (y1 - y0) * 7 / 10 }
        if (mid.size < 5) { why = "silueta"; return null }
        // relieve de cada borde (segunda diferencia acumulada)
        val st = maxOf(2, mh / 80)
        fun tv(e: (Int) -> Float): Float { val v = mid.filterIndexed { i, _ -> i % st == 0 }.map(e); var t = 0f
            for (i in 1 until v.size - 1) t += abs(v[i + 1] - 2 * v[i] + v[i - 1]); return t }
        val faceRight = faceRightHint ?: (tv { runs[it].last()[1].toFloat() } >= tv { runs[it].first()[0].toFloat() })
        // extremos de tramo en «saliente» (mayor = más adelante)
        fun ends(y: Int) = runs[y].map { if (faceRight) it[1].toFloat() else -it[0].toFloat() }
        val start = rows.filter { it <= y0 + (y1 - y0) * 6 / 10 }.maxByOrNull { ends(it).max() } ?: run { why = "inicio"; return null }
        val edge = FloatArray(mh) { Float.NaN }; edge[start] = ends(start).max()
        val jump = 0.04f * mw
        for (dir in intArrayOf(1, -1)) {
            var prev = edge[start]; var y = start + dir
            while (y in 0 until mh && runs[y].isNotEmpty()) {
                val c = ends(y).minBy { abs(it - prev) }
                if (abs(c - prev) > jump) break
                edge[y] = c; prev = c; y += dir
            }
        }
        val k = maxOf(1, mh / 600)
        val m1 = FloatArray(mh) { y -> if (edge[y].isNaN()) Float.NaN else (maxOf(0, y - k)..minOf(mh - 1, y + k)).map { edge[it] }.filter { !it.isNaN() }.sorted().let { it[it.size / 2] } }
        val fx = FloatArray(mh) { y -> if (m1[y].isNaN()) Float.NaN else (maxOf(0, y - k)..minOf(mh - 1, y + k)).map { m1[it] }.filter { !it.isNaN() }.average().toFloat() }
        val ys = (0 until mh).filter { !fx[it].isNaN() }
        if (ys.size < 20) { why = "borde"; return null }
        // salientes (true) y entrantes (false) con un relieve mínimo; se prueban varios (de fino a grueso)
        fun extrema(prom: Float): List<Pair<Int, Boolean>> {
            val ext = ArrayList<Pair<Int, Boolean>>(); var cand = ys[0]; var mode: Boolean? = null
            for (y in ys.drop(1)) {
                val v = fx[y]
                when (mode) {
                    null -> if (v - fx[cand] >= prom) { mode = true; ext += cand to false; cand = y } else if (fx[cand] - v >= prom) { mode = false; ext += cand to true; cand = y }
                    true -> if (v > fx[cand]) cand = y else if (fx[cand] - v >= prom) { ext += cand to true; cand = y; mode = false }
                    false -> if (v < fx[cand]) cand = y else if (v - fx[cand] >= prom) { ext += cand to false; cand = y; mode = true }
                }
            }
            mode?.let { ext += cand to it }
            return ext
        }
        // secuencia desde la glabela (saliente); se exige hasta el labio superior, lo de abajo puede faltar. Proporciones
        // plausibles respecto de la longitud nasal L (nasion → punta, en filas) y nariz marcada; si nada cumple, nada
        var best: Pair<Float, List<Int>>? = null
        for (f in floatArrayOf(0.001f, 0.002f, 0.004f, 0.007f)) {
            val ext = extrema(maxOf(2f, f * mh))
            for (i in ext.indices) {
                if (!ext[i].second) continue
                val w = ext.subList(i, minOf(ext.size, i + 9))
                if (w.size < 5 || w.withIndex().any { (j, e) -> e.second != (j % 2 == 0) }) continue
                val y = w.map { it.first }
                val l = (y[2] - y[1]).toFloat(); if (l < 0.04f * mh) continue
                if (noseHint != null && abs((y[2] + 0.5f) / mh * ky - noseHint.y) * mh / ky > 0.6f * l) continue
                fun gap(a: Int, b: Int) = (y[b] - y[a]) / l
                if (gap(0, 1) !in 0.05f..1.2f || gap(2, 3) !in 0.12f..0.6f || gap(3, 4) !in 0.12f..0.8f) continue
                if (y.size >= 7 && gap(4, 6) !in 0.2f..1.0f) continue
                if (y.size >= 9 && gap(6, 8) !in 0.25f..1.4f) continue
                val nose = (fx[y[2]] - fx[y[3]]) / l; val bridge = (fx[y[2]] - fx[y[1]]) / l
                if (nose < 0.15f || bridge < 0.12f) continue
                val score = nose + bridge + 0.05f * y.size
                if (best == null || score > best.first) best = score to y
            }
        }
        val y = best?.second ?: run { why = "secuencia"; return null }
        fun pt(r: Int) = Pt((if (faceRight) fx[r] else -fx[r]) / mw, (r + 0.5f) / mh * ky)
        val col = y[3] - ((y[3] - y[2]) / 3f).toInt().coerceAtLeast(1)
        return Profile(pt(y[0]), pt(y[1]), pt(y[2]), pt(col), pt(y[3]), pt(y[4]),
            y.getOrNull(5)?.let(::pt), y.getOrNull(6)?.let(::pt), y.getOrNull(7)?.let(::pt), y.getOrNull(8)?.let(::pt), faceRight)
    }

    /**
     * De perfil: líneas E y S, ángulos nasolabial y nasofrontal y, con el tragion y el orbitale ([tragion], [orbitale], de la
     * malla o de los puntos del ojo y la oreja), Frankfurt, meridiano cero y Camper ([ala]: ala nasal, opcional).
     */
    fun profile(p: Profile, sc: Pair<Float, String>?, tragion: Pt? = null, orbitale: Pt? = null, ala: Pt? = null): List<AnnotLine> {
        val out = ArrayList<AnnotLine>()
        val mm = sc?.first
        val pog = p.pogonion
        // unidad sin escala: % de la distancia nasion–punta nasal (siempre presente)
        val ref = d(p.nasion, p.pronasale).coerceAtLeast(1e-6f)
        val unit = if (mm != null) "mm" else trn("% de la longitud nasal")
        fun lbl(es: String) = trn(es).replace("%1\$s", unit)
        fun len(v: Float) = if (mm != null) v * mm else v / ref * 100f
        // distancia de un labio a una recta: + por delante de ella, − por detrás
        fun ahead(q: Pt, a: Pt, b: Pt) = len(signedDist(q, a, b) * (if (p.faceRight) -1f else 1f) * (if (b.y >= a.y) 1f else -1f))
        if (pog != null) {
            out += AnnotLine(AnnotLayer.PLANES, extend(p.pronasale, pog, 0.12f), false, metrics = metrics(trn("Línea E (Ricketts)"), listOfNotNull(
                lbl("Labio superior respecto de la línea E (− por detrás), %1\$s") to ahead(p.labraleSup, p.pronasale, pog),
                p.labraleInf?.let { lbl("Labio inferior respecto de la línea E (− por detrás), %1\$s") to ahead(it, p.pronasale, pog) }), sc))
            out += AnnotLine(AnnotLayer.PLANES, extend(p.columella, pog, 0.1f), false, metrics = metrics(trn("Línea S (Steiner)"), listOfNotNull(
                lbl("Labio superior respecto de la línea S (− por detrás), %1\$s") to ahead(p.labraleSup, p.columella, pog),
                p.labraleInf?.let { lbl("Labio inferior respecto de la línea S (− por detrás), %1\$s") to ahead(it, p.columella, pog) }), sc))
        }
        angle(p.columella, p.subnasale, p.labraleSup)?.let { a ->
            out += AnnotLine(AnnotLayer.PLANES, listOf(p.columella, p.subnasale, p.labraleSup), false,
                metrics = metrics(trn("Ángulo nasolabial"), listOf(trn("Ángulo nasolabial (90–110° de referencia), °") to a), sc))
        }
        val dorsum = Pt((p.nasion.x + p.pronasale.x) / 2, (p.nasion.y + p.pronasale.y) / 2)
        angle(p.glabella, p.nasion, dorsum)?.let { a ->
            out += AnnotLine(AnnotLayer.PLANES, listOf(p.glabella, p.nasion, dorsum), false,
                metrics = metrics(trn("Ángulo nasofrontal"), listOf(trn("Ángulo nasofrontal (ideal ≈ 130°, 127–142°), °") to a), sc))
        }
        if (tragion != null && orbitale != null && d(tragion, orbitale) > 1e-4f) {
            val fhLen = d(tragion, orbitale)
            out += AnnotLine(AnnotLayer.PLANES, extend(tragion, orbitale, 0.35f), false, metrics = metrics(trn("Plano de Frankfurt"), listOf(
                trn("Plano de Frankfurt respecto de la horizontal de la foto, °") to tilt(tragion, orbitale)), sc))
            out += dot(tragion, 0.006f); out += dot(orbitale, 0.006f)
            // meridiano cero: perpendicular a Frankfurt por el nasion, hacia el mentón; el pogonion, por delante (+) o detrás (−)
            val ax = (orbitale.x - tragion.x) / fhLen; val ay = (orbitale.y - tragion.y) / fhLen   // hacia delante
            var vx = -ay; var vy = ax
            if (vy < 0) { vx = -vx; vy = -vy }
            val reach = (pog?.let { d(p.nasion, it) } ?: (d(p.nasion, p.labraleSup) * 1.6f)) * 1.15f
            out += AnnotLine(AnnotLayer.PLANES, listOf(Pt(p.nasion.x - vx * 0.25f * reach, p.nasion.y - vy * 0.25f * reach),
                Pt(p.nasion.x + vx * reach, p.nasion.y + vy * reach)), false, metrics = metrics(trn("Meridiano cero (González-Ulloa)"),
                listOfNotNull(pog?.let { lbl("Mentón (pogonion) respecto del meridiano cero (+ por delante), %1\$s") to
                    len((it.x - p.nasion.x) * ax + (it.y - p.nasion.y) * ay) }), sc))
            if (ala != null) angle(orbitale, tragion, ala)?.let { cam ->
                out += AnnotLine(AnnotLayer.PLANES, extend(tragion, ala, 0.1f), false, metrics = metrics(trn("Línea de Camper"), listOf(
                    trn("Ángulo Camper–Frankfurt (≈ 10° de referencia), °") to cam), sc))
            }
        }
        listOfNotNull(p.glabella, p.nasion, p.pronasale, p.subnasale, p.labraleSup, p.labraleInf, pog).forEach { out += dot(it, 0.005f) }
        return out
    }
}
