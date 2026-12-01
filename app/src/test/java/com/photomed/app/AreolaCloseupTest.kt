package com.photomed.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.photomed.app.align.LandmarkDetector
import com.photomed.app.align.TorsoMarks
import com.photomed.app.align.ZoneCriteria
import com.photomed.app.data.GuideType
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.hypot

/**
 * Areolas en la toma de mamas ([TorsoMarks], guía BREASTS) con fotos clínicas de tórax de frente (Wikimedia Commons,
 * licencias libres; carpeta local `stock/zones/eval_mamas_f`, fuera del repositorio, con `gt.json`: el centro de cada
 * areola visible marcado a mano, en % del ancho). Acierto: el punto cae dentro de la areola (a menos del 12 % de la
 * distancia entre las dos, ≈ su radio). Informe:
 * build/reports/areolas_mamas.md y .jpg.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AreolaCloseupTest {
    private val dir = File("src/test/resources/stock/zones/eval_mamas_f")

    @Test fun areolasOnClinicalChestPhotos() {
        assumeTrue("sin fotos locales", File(dir, "gt.json").exists() && File(dir, "landmarks.json").exists())
        val gt = JSONObject(File(dir, "gt.json").readText()); val lm = JSONObject(File(dir, "landmarks.json").readText())
        var hit = 0; var wrong = 0; var miss = 0; var pairs = 0; var near5 = 0
        val rep = StringBuilder("# Areolas en primeros planos clínicos\n\n| foto | resultado |\n|---|---|\n")
        val tiles = ArrayList<Bitmap>()
        for (name in gt.keys().asSequence().sorted()) {
            val e = lm.optJSONObject(name) ?: continue
            val marks = gt.getJSONArray(name).let { a -> (0 until a.length()).map { a.getJSONArray(it).let { p -> p.getDouble(0).toFloat() to p.getDouble(1).toFloat() } } }
            val str = e.optString("classes", "").takeIf { it.length == 96 * 128 } ?: continue
            val src = BitmapFactory.decodeFile(File(dir, name).path) ?: continue
            val w = e.getInt("w"); val h = e.getInt("h")
            val pose = e.optJSONArray("pose")?.let { pa -> LandmarkDetector.poseKeys((0 until pa.length()).associateWith { i -> pa.getJSONArray(i).let {
                Triple(it.getDouble(0).toFloat(), it.getDouble(1).toFloat() * h / w, it.getDouble(2).toFloat()) } }) }.orEmpty()
            val hh = (96f * h / w).toInt().coerceAtLeast(1)
            val classes = ZoneCriteria.Classes(96, hh, ByteArray(96 * hh) { i -> (str[((i / 96) * 128 / hh) * 96 + i % 96] - '0').toByte() })
            val iw = minOf(src.width, 1400); val ih = iw * src.height / src.width
            val img = Bitmap.createScaledBitmap(src, iw, ih, true).copy(Bitmap.Config.ARGB_8888, true)
            val m = TorsoMarks.of(GuideType.BREASTS, classes, pose, ZoneCriteria.Hi(IntArray(iw * ih).also { img.getPixels(it, 0, iw, 0, 0, iw, ih) }, iw, ih))
            val found = listOfNotNull(m[TorsoMarks.NIPPLE_A], m[TorsoMarks.NIPPLE_B])
            fun err(p: com.photomed.app.align.Pt, q: Pair<Float, Float>) = hypot(p.x * 100 - q.first, p.y * 100 - q.second)
            val res = when {
                marks.size < 2 -> if (found.isEmpty()) "(una o ninguna visible)" else if (found.all { p -> marks.any { err(p, it) < 5f } }) "(una visible) sí" else { wrong++; "falso" }
                found.isEmpty() -> { miss++; "—" }
                // dentro de la areola: a menos del 12 % de la distancia entre las dos (≈ su radio)
                marks.all { q -> found.any { err(it, q) < 0.12f * hypot(marks[0].first - marks[1].first, marks[0].second - marks[1].second) } } ->
                    { hit++; if (marks.all { q -> found.any { err(it, q) < 5f } }) { near5++; "sí" } else "sí (dentro de la areola)" }
                else -> { wrong++; "no: " + found.joinToString { "(%.0f, %.0f)".format(it.x * 100, it.y * 100) } }
            }
            if (marks.size >= 2) pairs++
            val sc = com.photomed.app.align.AreolaCloseup.scored(classes, ZoneCriteria.Hi(IntArray(iw * ih).also { img.getPixels(it, 0, iw, 0, 0, iw, ih) }, iw, ih))?.third
            rep.append("| $name | $res | ${"%.1f".format(sc ?: 0f)} |\n")
            val c = Canvas(img); val k = iw.toFloat()
            marks.forEach { (x, y) -> c.drawCircle(x / 100 * k, y / 100 * k, k / 60, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.GREEN; style = Paint.Style.STROKE; strokeWidth = k / 200 }) }
            found.forEach { p -> c.drawCircle(p.x * k, p.y * k, k / 45, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.MAGENTA; style = Paint.Style.STROKE; strokeWidth = k / 150 }) }
            c.drawText(name, 10f, k / 20, Paint().apply { color = Color.RED; textSize = k / 22 })
            tiles += Bitmap.createScaledBitmap(img, 240, 240 * ih / iw, true)
        }
        rep.append("\nCon las dos areolas visibles: $pairs. Aciertos (dentro de la areola) $hit (a menos del 5 % del ancho: $near5), erróneos $wrong, no halladas $miss.\n")
        File("build/reports").mkdirs(); File("build/reports/areolas_mamas.md").writeText(rep.toString())
        if (tiles.isNotEmpty()) {
            val th = tiles.maxOf { it.height }.coerceAtMost(360); val cols = 6
            val sheet = Bitmap.createBitmap(240 * cols, th * ((tiles.size + cols - 1) / cols), Bitmap.Config.ARGB_8888)
            Canvas(sheet).apply { drawColor(Color.WHITE); tiles.forEachIndexed { i, t -> drawBitmap(t, (i % cols) * 240f, (i / cols) * th.toFloat(), null) } }
            File("build/reports/areolas_mamas.jpg").outputStream().use { sheet.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        }
        assumeTrue(pairs > 0)
        assertTrue("areolas: $hit aciertos, $wrong erróneos de $pairs", hit >= 0.6 * pairs)
    }

    /** Con el pecho tapado (bikini, sujetador) no debe inventar areolas. */
    @Test fun noAreolasWhenCovered() {
        val root = File("src/test/resources/stock/zones")
        val covered = listOf("torax/c11.jpg", "torax/c15.jpg", "torax/c16.jpg", "torax/c22.jpg", "torax/c30.jpg", "abdomen_frontal/c36.jpg")
        assumeTrue("sin fotos locales", File(root, "torax/landmarks.json").exists())
        var falsePairs = 0; var n = 0; val scores = ArrayList<String>()
        for (key in covered) {
            val (d, name) = key.split('/')
            val e = JSONObject(File(root, "$d/landmarks.json").readText()).optJSONObject(name) ?: continue
            val str = e.optString("classes", "").takeIf { it.length == 96 * 128 } ?: continue
            val src = BitmapFactory.decodeFile(File(root, key).path) ?: continue
            val w = e.getInt("w"); val h = e.getInt("h"); val hh = (96f * h / w).toInt().coerceAtLeast(1)
            val classes = ZoneCriteria.Classes(96, hh, ByteArray(96 * hh) { i -> (str[((i / 96) * 128 / hh) * 96 + i % 96] - '0').toByte() })
            val iw = minOf(src.width, 1400); val ih = iw * src.height / src.width
            val img = Bitmap.createScaledBitmap(src, iw, ih, true)
            val pair = com.photomed.app.align.AreolaCloseup.scored(classes, ZoneCriteria.Hi(IntArray(iw * ih).also { img.getPixels(it, 0, iw, 0, 0, iw, ih) }, iw, ih))
            n++; if (pair != null && pair.third >= com.photomed.app.align.AreolaCloseup.MIN) falsePairs++
            scores += "$key %.1f".format(pair?.third ?: 0f) + (pair?.let { " (%.0f, %.0f) (%.0f, %.0f)".format(it.first.x * 100, it.first.y * 100, it.second.x * 100, it.second.y * 100) } ?: "")
        }
        File("build/reports").mkdirs(); File("build/reports/areolas_tapadas.md").writeText("Pecho tapado: $falsePairs parejas falsas de $n fotos (puntuaciones: ${scores.joinToString()})\n")
        assumeTrue(n > 0)
        assertTrue("parejas falsas con el pecho tapado: $falsePairs de $n", falsePairs <= n / 3)
    }
}
