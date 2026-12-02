package com.photomed.app.align

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Sistema de coordenadas de la cara (independiente del encuadre, del recorte y del tamaño de la foto):
 * origen en el punto medio entre las pupilas, eje x por las pupilas, unidad = distancia interpupilar.
 * Sirve para llevar las líneas de una foto a otra del mismo paciente.
 */
object FaceFrame {
    private class F(val o: Pt, val ex: Pt, val ey: Pt, val s: Float)

    private fun frame(mesh: List<Pt>): F? {
        if (mesh.size < 468) return null
        val r = if (mesh.size > 473) mesh[468] else Pt((mesh[33].x + mesh[133].x) / 2, (mesh[33].y + mesh[133].y) / 2)
        val l = if (mesh.size > 473) mesh[473] else Pt((mesh[263].x + mesh[362].x) / 2, (mesh[263].y + mesh[362].y) / 2)
        val s = hypot(l.x - r.x, l.y - r.y).takeIf { it > 1e-5f } ?: return null
        val ex = Pt((l.x - r.x) / s, (l.y - r.y) / s)
        val o = Pt((r.x + l.x) / 2, (r.y + l.y) / 2)
        // el eje y apunta siempre hacia la nariz (igual en la foto original, girada o en espejo)
        val ey = Pt(-ex.y, ex.x).let { e -> if ((mesh[1].x - o.x) * e.x + (mesh[1].y - o.y) * e.y < 0) Pt(-e.x, -e.y) else e }
        return F(o, ex, ey, s)
    }

    fun toFace(mesh: List<Pt>, pts: List<Pt>): List<Pt>? = frame(mesh)?.let { f ->
        pts.map { p -> val dx = p.x - f.o.x; val dy = p.y - f.o.y; Pt((dx * f.ex.x + dy * f.ex.y) / f.s, (dx * f.ey.x + dy * f.ey.y) / f.s) }
    }

    /** Como [toFace], con solo las dos pupilas (derecha del paciente [r], izquierda [l]) y la punta de la nariz [nose]. */
    fun toFaceByPupils(r: Pt, l: Pt, nose: Pt, pts: List<Pt>): List<Pt>? {
        val s = hypot(l.x - r.x, l.y - r.y).takeIf { it > 1e-5f } ?: return null
        val ex = Pt((l.x - r.x) / s, (l.y - r.y) / s); val o = Pt((r.x + l.x) / 2, (r.y + l.y) / 2)
        val ey = Pt(-ex.y, ex.x).let { e -> if ((nose.x - o.x) * e.x + (nose.y - o.y) * e.y < 0) Pt(-e.x, -e.y) else e }
        return pts.map { p -> val dx = p.x - o.x; val dy = p.y - o.y; Pt((dx * ex.x + dy * ex.y) / s, (dx * ey.x + dy * ey.y) / s) }
    }

    /** Pupilas de la malla (derecha del paciente, izquierda) y punta de la nariz: los puntos de [frame]. */
    fun pupils(mesh: List<Pt>): List<Pt>? {
        if (mesh.size < 468) return null
        val r = if (mesh.size > 473) mesh[468] else Pt((mesh[33].x + mesh[133].x) / 2, (mesh[33].y + mesh[133].y) / 2)
        val l = if (mesh.size > 473) mesh[473] else Pt((mesh[263].x + mesh[362].x) / 2, (mesh[263].y + mesh[362].y) / 2)
        return listOf(r, l, mesh[1])
    }

    fun fromFace(mesh: List<Pt>, pts: List<Pt>): List<Pt>? = frame(mesh)?.let { f ->
        pts.map { q -> Pt(f.o.x + (q.x * f.ex.x + q.y * f.ey.x) * f.s, f.o.y + (q.x * f.ex.y + q.y * f.ey.y) * f.s) }
    }
}

/**
 * Línea de una foto anterior, en coordenadas de la cara ([FaceFrame]). [confirmed]: revisada por el usuario (trazos
 * confirmados, redibujados o añadidos a mano: pesan más en la foto siguiente); [removed]: eliminada por el usuario
 * como falso positivo (en la foto siguiente no se vuelve a proponer ahí).
 */
data class PriorLine(val name: String, val layer: AnnotLayer, val points: List<Pt>, val confirmed: Boolean = false, val removed: Boolean = false)

/**
 * Memoria de las arrugas y surcos de cada foto (en coordenadas de la cara), para que el análisis de
 * una foto posterior del mismo paciente los busque donde estaban.
 */
object LineMemory {
    /** Capas que se recuerdan (arrugas y surcos). */
    val LAYERS = setOf(AnnotLayer.FOLDS, AnnotLayer.FOREHEAD, AnnotLayer.GLABELLA, AnnotLayer.CROWS_FEET)

    private fun dir(context: Context) = File(context.filesDir, "lineas").apply { mkdirs() }
    private fun key(uri: String) = MessageDigest.getInstance("SHA-1").digest(uri.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun file(context: Context, uri: String) = File(dir(context), key(uri) + ".json")

    private fun linesJson(lines: List<Pair<String, Pair<AnnotLayer, List<Pt>>>>) = JSONArray().apply {
        for ((name, lp) in lines) {
            val f = lp.second.filter { it.x.isFinite() && it.y.isFinite() }.takeIf { it.size >= 2 } ?: continue
            put(JSONObject().put("name", name).put("layer", lp.first.name).put("pts", JSONArray(f.map { JSONArray(listOf(it.x.toDouble(), it.y.toDouble())) })))
        }
    }

    private fun linesOf(a: JSONArray?, confirmed: Boolean = false, removed: Boolean = false): List<PriorLine> = if (a == null) emptyList() else
        (0 until a.length()).mapNotNull { i -> runCatching { val o = a.getJSONObject(i); val p = o.getJSONArray("pts")
            PriorLine(o.getString("name"), AnnotLayer.valueOf(o.getString("layer")),
                (0 until p.length()).map { j -> p.getJSONArray(j).let { Pt(it.getDouble(0).toFloat(), it.getDouble(1).toFloat()) } }, confirmed, removed) }.getOrNull() }

    /**
     * Guarda las líneas del análisis (coordenadas de la cara). [pupilsOriginal]: las dos pupilas y la punta de la nariz
     * ([FaceFrame.pupils]) en la foto **original**
     * (x, y normalizados por su ancho y su alto) y [aspect0] su alto / ancho: con ellas, los trazos que el usuario
     * confirme después ([saveConfirmed], en esas coordenadas) se llevan también a coordenadas de la cara.
     */
    fun save(context: Context, uri: String, mesh: List<Pt>, lines: List<AnnotLine>, pupilsOriginal: List<Pt>? = null, aspect0: Float = 0f) {
        val auto = lines.filter { it.layer in LAYERS && !it.estimated && it.metrics?.name != null }.mapNotNull { l ->
            FaceFrame.toFace(mesh, l.points)?.let { l.metrics!!.name to (l.layer to it) } }
        val old = read(context, uri)
        val o = JSONObject().put("v", 2).put("lines", linesJson(auto))
        // las correcciones ya guardadas se conservan (un nuevo análisis no borra lo revisado)
        old?.optJSONArray("confirmed")?.let { o.put("confirmed", it) }; old?.optJSONArray("removed")?.let { o.put("removed", it) }
        val pup = pupilsOriginal ?: old?.optJSONArray("pupils")?.takeIf { it.length() == 6 }?.let { a -> (0 until 3).map { Pt(a.getDouble(2 * it).toFloat(), a.getDouble(2 * it + 1).toFloat()) } }
        val asp = if (pupilsOriginal != null) aspect0 else old?.optDouble("aspect0", 0.0)?.toFloat() ?: 0f
        if (pup != null && pup.size == 3 && asp > 0f) o.put("pupils", JSONArray(pup.flatMap { listOf(it.x.toDouble(), it.y.toDouble()) })).put("aspect0", asp.toDouble())
        runCatching { AtomicFile.write(file(context, uri), o.toString()) }
    }

    private fun read(context: Context, uri: String): JSONObject? = runCatching {
        val f = file(context, uri); if (!f.exists()) return null
        val t = f.readText().trim()
        if (t.startsWith("[")) JSONObject().put("lines", JSONArray(t)) else JSONObject(t)
    }.getOrNull()

    /**
     * Trazos revisados por el usuario en la foto [uri] (confirmados, redibujados, añadidos y eliminados, en coordenadas
     * de la foto original): se guardan en la memoria, para que la foto siguiente del paciente los busque con más peso
     * y no vuelva a proponer lo eliminado. Sin las pupilas de un análisis anterior no se puede (se ignora).
     */
    fun saveConfirmed(context: Context, uri: String, set: TraceSet) {
        val o = read(context, uri) ?: return
        val pa = o.optJSONArray("pupils")?.takeIf { it.length() == 6 } ?: return
        val a0 = o.optDouble("aspect0", 0.0).toFloat(); if (a0 <= 0f) return
        // original normalizada → unidades del ancho de la original; las pupilas hacen de malla mínima
        fun w(p: Pt) = Pt(p.x, p.y * a0)
        val (pr, pl, pn) = (0 until 3).map { w(Pt(pa.getDouble(2 * it).toFloat(), pa.getDouble(2 * it + 1).toFloat())) }
        fun face(pts: List<Pt>) = FaceFrame.toFaceByPupils(pr, pl, pn, pts.map(::w))
        fun list(ts: List<StoredTrace>) = ts.filter { it.layer in LAYERS && !it.estimated && it.name != null }.mapNotNull { t -> face(t.points)?.let { t.name!! to (t.layer to it) } }
        o.put("confirmed", linesJson(list(set.traces))).put("removed", linesJson(list(set.removed)))
        runCatching { AtomicFile.write(file(context, uri), o.toString()) }
    }

    fun of(context: Context, uri: String): List<PriorLine> {
        val o = read(context, uri) ?: return emptyList()
        val confirmed = linesOf(o.optJSONArray("confirmed"), confirmed = true)
        // revisada: manda lo confirmado (lo que el usuario dio por bueno); si no, lo del análisis
        return (if (o.has("confirmed")) confirmed else linesOf(o.optJSONArray("lines"))) + linesOf(o.optJSONArray("removed"), removed = true)
    }

    /** Líneas de las fotos [previous] (la más reciente primero manda por nombre). */
    fun priors(context: Context, previous: List<String>): List<PriorLine> {
        val byName = LinkedHashMap<String, PriorLine>()
        for (u in previous) for (p in of(context, u)) byName.putIfAbsent((if (p.removed) "-" else "+") + p.name, p)
        return byName.values.toList()
    }

    /** Etiqueta para la clave de caché (cambia si cambian las referencias disponibles). */
    fun tag(context: Context, previous: List<String>): String =
        previous.joinToString(",") { u -> val f = file(context, u); if (f.exists()) "${f.length()}" else "-" }.hashCode().toString()

    fun delete(context: Context, uri: String) { file(context, uri).delete() }
}

/** Correcciones del usuario sobre las líneas de una foto: eliminadas (falsos positivos) y añadidas a mano. */
data class AnnotUserEdit(val dismissed: Set<String> = emptySet(), val added: List<List<Pt>> = emptyList(), val editHash: Int = 0,
                         /** Alto / ancho de la foto completa editada donde se trazaron los añadidos. */
                         val aspect: Float = 4f / 3f) {
    /**
     * Los trazos añadidos llevados al encuadre 3:4 centrado (el de Comparar), en unidades de su ancho.
     */
    fun addedIn34(): List<List<Pt>> {
        val a = aspect
        return added.map { l -> l.map { p ->
            if (a >= 4f / 3f) Pt(p.x, p.y - (a - 4f / 3f) / 2)                 // se recorta arriba y abajo
            else { val cw = a * 0.75f; Pt((p.x - (1 - cw) / 2) / cw, p.y / cw) } // se recorta a los lados
        } }
    }
    val isEmpty get() = dismissed.isEmpty() && added.isEmpty()
}

/**
 * Almacén de [AnnotUserEdit] por foto. Los trazos añadidos van en coordenadas de la foto completa con su
 * edición (giro, espejo, recorte) en el momento de añadirlos; si la edición cambia, se descartan.
 */
object AnnotUserEdits {
    private const val PREFS = "annot_user"

    fun of(context: Context, uri: String): AnnotUserEdit = runCatching {
        val s = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(uri, null) ?: return AnnotUserEdit()
        val o = JSONObject(s)
        val d = o.optJSONArray("dismissed")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
        val ad = o.optJSONArray("added")?.let { a -> (0 until a.length()).map { i -> val p = a.getJSONArray(i)
            (0 until p.length()).map { j -> p.getJSONArray(j).let { Pt(it.getDouble(0).toFloat(), it.getDouble(1).toFloat()) } } } } ?: emptyList()
        AnnotUserEdit(d, ad, o.optInt("edit"), o.optDouble("aspect", 4.0 / 3).toFloat())
    }.getOrDefault(AnnotUserEdit())

    private fun save(context: Context, uri: String, e: AnnotUserEdit) {
        val o = JSONObject().put("dismissed", JSONArray(e.dismissed.sorted()))
            .put("added", JSONArray(e.added.map { l -> JSONArray(l.map { JSONArray(listOf(it.x.toDouble(), it.y.toDouble())) }) }))
            .put("edit", e.editHash).put("aspect", e.aspect.toDouble())
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(uri, o.toString()).apply()
    }

    /** Elimina la línea [name] (falso positivo). Idempotente. */
    fun dismiss(context: Context, uri: String, name: String) { val e = of(context, uri); save(context, uri, e.copy(dismissed = e.dismissed + name)) }

    /** Restaura las líneas eliminadas. */
    fun restore(context: Context, uri: String) { val e = of(context, uri); save(context, uri, e.copy(dismissed = emptySet())) }

    /** Añade un trazo hecho a mano (coordenadas de la foto completa con la edición [editHash]). */
    fun add(context: Context, uri: String, pts: List<Pt>, editHash: Int, aspect: Float) {
        val e = of(context, uri).let { if (it.editHash != editHash) it.copy(added = emptyList()) else it }
        save(context, uri, e.copy(added = e.added + listOf(pts), editHash = editHash, aspect = aspect))
    }

    /** Quita el último trazo añadido. */
    fun removeAdded(context: Context, uri: String, index: Int) {
        val e = of(context, uri); if (index !in e.added.indices) return
        save(context, uri, e.copy(added = e.added.filterIndexed { i, _ -> i != index }))
    }

    /** Etiqueta para la clave de caché. */
    fun tag(context: Context, uri: String): String = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(uri, "")!!.hashCode().toString()

    fun delete(context: Context, uri: String) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(uri).apply()
}

/**
 * Trazado de un surco en una zona elegida por el usuario (reintento con umbral más concesivo): se busca
 * la cresta de valle más fuerte dentro del rectángulo en 12 orientaciones (cada 15°), con
 * [RidgeTracker] y umbrales bajos.
 */
object RegionTrace {
    /** Quita los extremos que se doblan bruscamente (> 35°) respecto al tramo siguiente. */
    fun trimHooks(p: List<Pt>): List<Pt> {
        var a = 0; var b = p.size - 1
        fun bend(i: Int, j: Int, k: Int): Double {
            val ux = p[j].x - p[i].x; val uy = p[j].y - p[i].y; val vx = p[k].x - p[j].x; val vy = p[k].y - p[j].y
            val n = hypot(ux, uy) * hypot(vx, vy); if (n < 1e-12f) return 0.0
            return Math.toDegrees(kotlin.math.acos(((ux * vx + uy * vy) / n).coerceIn(-1f, 1f).toDouble()))
        }
        while (b - a >= 4 && bend(a, a + 1, a + 2) > 35.0) a++
        while (b - a >= 4 && bend(b - 2, b - 1, b) > 35.0) b--
        return p.subList(a, b + 1)
    }

    // la zona ya la eligió el usuario: basta un valle claramente más marcado que su entorno, aunque tenue
    const val MIN_STRENGTH = 0.003f
    const val MIN_CONTRAST = 1.6f

    /** [rect]: x0, y0, x1, y1 en unidades del ancho de [bmp]. Devuelve los puntos (mismas unidades) o null. */
    fun trace(bmp: Bitmap, rect: FloatArray): List<Pt>? {
        val w = bmp.width.toFloat()
        val x0 = minOf(rect[0], rect[2]) * w; val x1 = maxOf(rect[0], rect[2]) * w
        val y0 = minOf(rect[1], rect[3]) * w; val y1 = maxOf(rect[1], rect[3]) * w
        val side = maxOf(x1 - x0, y1 - y0)
        if (side < 6f) return null
        // recorte con margen, a ~320 px de lado para los filtros
        val m = side * 0.25f
        val cx0 = (x0 - m).coerceAtLeast(0f); val cy0 = (y0 - m).coerceAtLeast(0f)
        val cx1 = (x1 + m).coerceAtMost(w); val cy1 = (y1 + m).coerceAtMost(bmp.height.toFloat())
        val cw = (cx1 - cx0).toInt().coerceAtLeast(2); val ch = (cy1 - cy0).toInt().coerceAtLeast(2)
        val sc = (320f / maxOf(cw, ch)).coerceIn(0.25f, 4f)
        val crop = Bitmap.createBitmap(bmp, cx0.toInt(), cy0.toInt(), cw, ch, android.graphics.Matrix().apply { postScale(sc, sc) }, true)
        val lum = FaceCrop.lum(crop)
        val cwF = crop.width.toFloat()
        fun toC(x: Float, y: Float) = Pt((x - cx0) * sc / cwF, (y - cy0) * sc / cwF)
        val c = toC((x0 + x1) / 2, (y0 + y1) / 2)
        val halfW = (x1 - x0) / 2 * sc / cwF; val halfH = (y1 - y0) / 2 * sc / cwF
        var best: RidgeTracker.Result? = null; var bestScore = 0f
        // 12 direcciones, una por núcleo; se elige como en serie (la primera con la mejor puntuación)
        Par.map((0 until 12).toList()) { k -> run dirOne@{
            val a = Math.toRadians(k * 15.0)
            val dx = kotlin.math.cos(a).toFloat(); val dy = kotlin.math.sin(a).toFloat()
            // semilongitud dentro del rectángulo en esa dirección y semiancho del pasillo perpendicular
            val len = minOf(if (kotlin.math.abs(dx) > 1e-3f) halfW / kotlin.math.abs(dx) else Float.MAX_VALUE,
                if (kotlin.math.abs(dy) > 1e-3f) halfH / kotlin.math.abs(dy) else Float.MAX_VALUE)
            val across = minOf(if (kotlin.math.abs(dy) > 1e-3f) halfW / kotlin.math.abs(dy) else Float.MAX_VALUE,
                if (kotlin.math.abs(dx) > 1e-3f) halfH / kotlin.math.abs(dx) else Float.MAX_VALUE).coerceAtMost(len)
            if (len < 3f / cwF) return@dirOne null
            val axis = listOf(Pt(c.x - dx * len, c.y - dy * len), c, Pt(c.x + dx * len, c.y + dy * len))
            // resolución lateral fina (~2,5 px por posición): con un pasillo tan ancho como la zona, pocas
            // posiciones permitían saltos laterales grandes de una estación a otra
            val acrossPx = across * cwF
            val r = RidgeTracker.track(lum, axis, across.coerceAtLeast(2f / cwF), stations = 30,
                offsets = (acrossPx / 2.5f).toInt().coerceIn(8, 40),
                minStrength = MIN_STRENGTH, minContrast = MIN_CONTRAST) ?: return@dirOne null
            r
        } }.forEach { r ->
            if (r == null) return@forEach
            val score = r.strength * LineMeasure.length(r.points)
            if (score > bestScore) { bestScore = score; best = r }
        }
        crop.recycle()
        val r = best ?: return null
        // dentro de la zona elegida (margen del 5 % de su lado): lo de fuera no es lo que se pidió
        val mg = side * 0.05f
        val pts = r.points.map { p -> Pt((p.x * cwF / sc + cx0) / w, (p.y * cwF / sc + cy0) / w) }
            .filter { p -> p.x * w in (x0 - mg)..(x1 + mg) && p.y * w in (y0 - mg)..(y1 + mg) }
        return trimHooks(pts).takeIf { it.size >= 3 }
    }
}
