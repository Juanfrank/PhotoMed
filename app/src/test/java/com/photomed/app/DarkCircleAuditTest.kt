package com.photomed.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.photomed.app.align.AnnotLayer
import com.photomed.app.align.FaceCrop
import com.photomed.app.align.FaceLabels
import com.photomed.app.align.Pt
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Auditoría de las ojeras ([com.photomed.app.align.Periorbital]) con caras reales (FFHQ, carpeta local de
 * bench/wrinkles; uso no comercial, solo para evaluar): hojas de la zona de los ojos sin marcas (para valorarlas a
 * ciegas) y con la ojera trazada y sus cifras. Informe: build/reports/ojeras/.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DarkCircleAuditTest {
    /** Mi valoración a ciegas (0 sin ojera, 1 leve, 2 marcada; ausente = no valorable: gafas de sol, foto oscura). */
    private val CALIB = mapOf("00387" to 1, "00536" to 1, "00570" to 0, "00652" to 1, "01031" to 1, "01033" to 1, "01044" to 0, "01054" to 0,
        "01059" to 2, "01104" to 2, "01165" to 0, "01212" to 1, "01273" to 0, "01411" to 1, "01455" to 0, "01574" to 1, "01695" to 0,
        "01788" to 1, "01828" to 1, "03055" to 1, "03057" to 0, "03069" to 1, "03121" to 1, "03134" to 0, "03148" to 0, "03150" to 1,
        "03182" to 0, "03185" to 0, "03198" to 1, "04058" to 1, "04098" to 1, "04100" to 0, "04113" to 0, "04124" to 0, "04191" to 1)

    private fun labelsFile(dir: File): Map<String, Int>? = File(dir, "ojeras_gt.json").takeIf { it.exists() }?.let { f ->
        JSONObject(f.readText()).let { o -> o.keys().asSequence().associateWith { o.getInt(it) } } }

    /** Barrido de parámetros con la valoración a ciegas: PM_OJERAS_SWEEP=1. */
    @Test fun sweep() {
        assumeTrue(System.getenv("PM_OJERAS_SWEEP") != null)
        val dir = File(System.getenv("PM_OJERAS_DIR") ?: "src/test/resources/bench/wrinkles")
        val gt = labelsFile(dir) ?: CALIB
        val P = com.photomed.app.align.Periorbital
        val configs = (System.getenv("PM_OJERAS_CONF") ?: "0.012/4/0,0.025/4/0,0.035/4/0,0.025/6/0,0.025/8/0,0.025/6/0.18,0.035/6/0.18,0.035/8/0.18").split(',')
        val data = load(dir, gt.keys)
        for (cf in configs) {
            val (a, b, c) = cf.split('/').map { it.toFloat() }
            P.DC_T0 = a; P.DARK_DL = b; P.OPEN_MIN = c
            var tp = 0; var fn = 0; var fp = 0; var tn = 0; val de0 = ArrayList<Float>(); val de1 = ArrayList<Float>()
            for ((k, lines) in data.map { (k, f) -> k to f() }) {
                val dc = lines.filter { it.layer == AnnotLayer.DARK_CIRCLES }
                val y = gt.getValue(k) >= 1; val det = dc.isNotEmpty()
                when { y && det -> tp++; y -> fn++; det -> fp++; else -> tn++ }
                val de = dc.mapNotNull { it.metrics?.deltaE }.maxOrNull() ?: 0f
                if (y) de1 += de else de0 += de
            }
            println("OJERAS %s: detecta %d/%d con ojera, %d/%d sin ojera; ΔE mediano con %.1f / sin %.1f".format(cf, tp, tp + fn, fp, fp + tn,
                de1.sorted().getOrElse(de1.size / 2) { 0f }, de0.sorted().getOrElse(de0.size / 2) { 0f }))
        }
        P.DC_T0 = 0.025f; P.DARK_DL = 6f; P.OPEN_MIN = 0.18f
    }

    private fun load(dir: File, keys: Set<String>): List<Pair<String, () -> List<com.photomed.app.align.AnnotLine>>> {
        val o = JSONObject(File(dir, "mesh.json").readText())
        return o.keys().asSequence().filter { it in keys }.sorted().mapNotNull { k ->
            val arr = o.getJSONArray(k)
            val mesh = (0 until arr.length()).map { i -> arr.getJSONArray(i).let { Pt(it.getDouble(0).toFloat(), it.getDouble(1).toFloat()) } }
            val img = BitmapFactory.decodeFile(File(dir, "$k.jpg").path)?.copy(Bitmap.Config.ARGB_8888, true) ?: return@mapNotNull null
            val labBmp = BitmapFactory.decodeFile(File(dir, "${k}_labels.png").path) ?: return@mapNotNull null
            val w = img.width; val h = img.height
            val labPx = IntArray(labBmp.width * labBmp.height).also { labBmp.getPixels(it, 0, labBmp.width, 0, 0, labBmp.width, labBmp.height) }
            k to { FaceCrop.annotate(mesh, img, { b, c ->
                FaceLabels(b.width, b.height, ByteArray(b.width * b.height) { i ->
                    val x = ((c.x0 + (i % b.width) / c.scale) * labBmp.width / w).toInt().coerceIn(0, labBmp.width - 1)
                    val y = ((c.y0 + (i / b.width) / c.scale) * labBmp.height / h).toInt().coerceIn(0, labBmp.height - 1)
                    Color.red(labPx[y * labBmp.width + x]).toByte()
                }) }) }
        }.toList()
    }

    @Test fun audit() {
        val dir = File(System.getenv("PM_OJERAS_DIR") ?: "src/test/resources/bench/wrinkles")
        val meshFile = File(dir, "mesh.json"); assumeTrue("sin caras locales", meshFile.exists())
        val n = (System.getenv("PM_OJERAS_N") ?: "40").toInt()
        val o = JSONObject(meshFile.readText())
        val out = File("build/reports/ojeras").apply { mkdirs() }
        val rep = StringBuilder("id\tojo\tdetectada\tΔL\tΔE\ttipo\n")
        val plain = ArrayList<Bitmap>(); val marked = ArrayList<Bitmap>()
        for (k in o.keys().asSequence().sorted().take(n)) {
            val arr = o.getJSONArray(k)
            val mesh = (0 until arr.length()).map { i -> arr.getJSONArray(i).let { Pt(it.getDouble(0).toFloat(), it.getDouble(1).toFloat()) } }
            val img = BitmapFactory.decodeFile(File(dir, "$k.jpg").path)?.copy(Bitmap.Config.ARGB_8888, true) ?: continue
            val labBmp = BitmapFactory.decodeFile(File(dir, "${k}_labels.png").path) ?: continue
            val w = img.width; val h = img.height
            val labPx = IntArray(labBmp.width * labBmp.height).also { labBmp.getPixels(it, 0, labBmp.width, 0, 0, labBmp.width, labBmp.height) }
            val lines = FaceCrop.annotate(mesh, img, { b, c ->
                FaceLabels(b.width, b.height, ByteArray(b.width * b.height) { i ->
                    val x = ((c.x0 + (i % b.width) / c.scale) * labBmp.width / w).toInt().coerceIn(0, labBmp.width - 1)
                    val y = ((c.y0 + (i / b.width) / c.scale) * labBmp.height / h).toInt().coerceIn(0, labBmp.height - 1)
                    Color.red(labPx[y * labBmp.width + x]).toByte()
                })
            })
            val dc = lines.filter { it.layer == AnnotLayer.DARK_CIRCLES }
            // recorte: de las cejas a la mitad de la nariz, ancho de la cara
            val xs = listOf(mesh[234].x, mesh[454].x).map { it * w }; val y0 = minOf(mesh[105].y, mesh[334].y) * w; val y1 = mesh[4].y * w
            val cx0 = xs.min().toInt().coerceAtLeast(0); val cx1 = xs.max().toInt().coerceAtMost(w); val cy0 = y0.toInt().coerceAtLeast(0); val cy1 = y1.toInt().coerceAtMost(h)
            if (cx1 - cx0 < 50 || cy1 - cy0 < 30) continue
            val crop = Bitmap.createBitmap(img, cx0, cy0, cx1 - cx0, cy1 - cy0)
            val tw = 360; val th = tw * crop.height / crop.width
            fun label(b: Bitmap, t: String) = Canvas(b).drawText(t, 6f, 22f, Paint().apply { color = Color.YELLOW; textSize = 20f; isFakeBoldText = true; setShadowLayer(3f, 0f, 0f, Color.BLACK) })
            plain += Bitmap.createScaledBitmap(crop, tw, th, true).copy(Bitmap.Config.ARGB_8888, true).also { label(it, k) }
            val mk = crop.copy(Bitmap.Config.ARGB_8888, true); val cv = Canvas(mk)
            for (l in dc) {
                val p = Path(); l.points.forEachIndexed { i, q -> val x = q.x * w - cx0; val y = q.y * w - cy0; if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close()
                cv.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.MAGENTA; style = Paint.Style.STROKE; strokeWidth = 3f })
            }
            val ms = Bitmap.createScaledBitmap(mk, tw, th, true).copy(Bitmap.Config.ARGB_8888, true)
            label(ms, k + "  " + dc.joinToString("  ") { l -> l.metrics?.let { m -> "%s ΔE%.1f %s".format(if ((l.points.map { it.x }.average() * w) < (mesh[1].x * w)) "izq" else "der", m.deltaE ?: 0f, (m.type ?: "").substringBefore(" ·").take(11)) } ?: "?" })
            marked += ms
            for (side in listOf("izq", "der")) {
                val l = dc.firstOrNull { (it.points.map { q -> q.x }.average() < mesh[1].x) == (side == "izq") }
                rep.append("$k\t$side\t${if (l != null) "sí" else "no"}\t${l?.metrics?.deltaL?.let { "%.1f".format(it) } ?: ""}\t${l?.metrics?.deltaE?.let { "%.1f".format(it) } ?: ""}\t${l?.metrics?.type ?: ""}\n")
            }
        }
        fun sheet(tiles: List<Bitmap>, name: String) {
            val cols = 4; val th = tiles.maxOf { it.height }
            for (s in tiles.indices step 16) {
                val part = tiles.subList(s, minOf(tiles.size, s + 16)); val rows = (part.size + cols - 1) / cols
                val b = Bitmap.createBitmap(360 * cols, th * rows, Bitmap.Config.ARGB_8888)
                Canvas(b).apply { drawColor(Color.BLACK); part.forEachIndexed { i, t -> drawBitmap(t, (i % cols) * 360f, (i / cols) * th.toFloat(), null) } }
                File(out, "${name}_${s / 16 + 1}.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            }
        }
        sheet(plain, "sin_marcas"); sheet(marked, "con_ojeras")
        File(out, "ojeras.tsv").writeText(rep.toString())
    }
}
