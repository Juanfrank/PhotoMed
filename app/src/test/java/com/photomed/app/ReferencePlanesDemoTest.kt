package com.photomed.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.photomed.app.align.AnnotLine
import com.photomed.app.align.LandmarkDetector
import com.photomed.app.align.Landmarks
import com.photomed.app.align.Mask
import com.photomed.app.align.Pt
import com.photomed.app.align.ReferencePlanes
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Planos de referencia ([ReferencePlanes]) en caras reales (locales, no versionadas): de frente, oblicuas y de perfil.
 * Hojas: build/reports/planos/{frente,oblicua,perfil}.jpg y medidas en planos.txt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReferencePlanesDemoTest {
    private val root = File("src/test/resources/stock/zones")
    private val out = File("build/reports/planos").apply { mkdirs() }
    private val rep = StringBuilder()

    private val colors = mapOf("Plano de Frankfurt" to Color.rgb(0, 230, 118), "Línea bipupilar" to Color.rgb(64, 196, 255),
        "Línea media facial" to Color.rgb(255, 215, 64), "Línea E (Ricketts)" to Color.rgb(255, 82, 82), "Línea S (Steiner)" to Color.rgb(255, 160, 0),
        "Meridiano cero (González-Ulloa)" to Color.rgb(224, 64, 251), "Ángulo nasolabial" to Color.rgb(0, 229, 255),
        "Ángulo nasofrontal" to Color.rgb(178, 255, 89), "Línea de Camper" to Color.rgb(255, 255, 255))

    private fun draw(img: Bitmap, lines: List<AnnotLine>, title: String): Bitmap {
        val b = img.copy(Bitmap.Config.ARGB_8888, true); val c = Canvas(b); val w = b.width.toFloat(); val s = w / 600f
        for (l in lines) {
            val col = colors[l.metrics?.name] ?: Color.WHITE
            val p = Path(); l.points.forEachIndexed { i, q -> if (i == 0) p.moveTo(q.x * w, q.y * w) else p.lineTo(q.x * w, q.y * w) }
            if (l.closed) { p.close(); c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }); continue }
            c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 5f * s })
            c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; style = Paint.Style.STROKE; strokeWidth = 2.6f * s })
        }
        // leyenda con la cifra principal de cada línea
        var y = 26f * s
        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 17f * s; isFakeBoldText = true; setShadowLayer(4f, 0f, 0f, Color.BLACK) }
        txt.color = Color.WHITE; c.drawText(title, 10f * s, y, txt); y += 22f * s
        for (l in lines.filter { !it.closed && it.metrics != null }) {
            val m = l.metrics!!; val f = m.features.firstOrNull() ?: continue
            txt.color = colors[m.name] ?: Color.WHITE
            c.drawText("${m.name}: ${"%.1f".format(f.second)}" + (m.features.getOrNull(1)?.let { " / %.1f".format(it.second) } ?: ""), 10f * s, y, txt); y += 20f * s
            rep.append("$title · ${m.name}: " + m.features.joinToString("; ") { "${it.first} = ${"%.1f".format(it.second)}" } + "\n")
        }
        return b
    }

    private fun sheet(tiles: List<Bitmap>, name: String, cols: Int = 3) {
        if (tiles.isEmpty()) return
        val tw = 600; val th = tiles.maxOf { it.height * tw / it.width }.coerceAtMost(900)
        val rows = (tiles.size + cols - 1) / cols
        val sh = Bitmap.createBitmap(tw * cols, th * rows, Bitmap.Config.ARGB_8888)
        Canvas(sh).apply { drawColor(Color.BLACK); tiles.forEachIndexed { i, t -> drawBitmap(Bitmap.createScaledBitmap(t, tw, t.height * tw / t.width, true), (i % cols) * tw.toFloat(), (i / cols) * th.toFloat(), null) } }
        File(out, "$name.jpg").outputStream().use { sh.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    private fun meshOf(e: JSONObject): List<Pt>? {
        val w = e.getInt("w"); val h = e.getInt("h")
        val m = e.optJSONObject("face")?.optJSONArray("mesh") ?: return null
        return (0 until m.length()).map { i -> m.getJSONArray(i).let { Pt(it.getDouble(0).toFloat(), it.getDouble(1).toFloat() * h / w) } }
    }

    private fun load(dir: String, name: String): Bitmap? = BitmapFactory.decodeFile(File(root, "$dir/$name").path)

    @Test fun planesOnRealFaces() {
        assumeTrue("sin fotos locales", File(root, "rostro_frontal/landmarks.json").exists())
        // escala por el iris medio (11,7 mm) para las cifras en mm de frente
        fun scale(mesh: List<Pt>): Pair<Float, String>? = if (mesh.size > 477) {
            val r = kotlin.math.hypot(mesh[469].x - mesh[471].x, mesh[469].y - mesh[471].y); val l = kotlin.math.hypot(mesh[474].x - mesh[476].x, mesh[474].y - mesh[476].y)
            ((r + l) / 2).takeIf { it > 1e-4f }?.let { 11.7f / it to "iris" } } else null
        var frontN = 0; var oblN = 0; var profN = 0
        for ((dir, label) in listOf("rostro_frontal" to "frente", "rostro_oblicuo" to "oblicua")) {
            val js = JSONObject(File(root, "$dir/landmarks.json").readText())
            val tiles = ArrayList<Bitmap>()
            for (k in js.keys().asSequence().sorted().filter { !it.startsWith("m_") && !it.startsWith("pm_") }) {
                val e = js.getJSONObject(k); val mesh = meshOf(e) ?: continue
                val img = load(dir, e.optString("image", k)) ?: continue
                val lines = ReferencePlanes.fromMesh(mesh, scale(mesh))
                println("POSE $dir/$k: " + runCatching { com.photomed.app.align.HeadPose.fit(com.photomed.app.align.FaceAnnotations.keysFromMesh(mesh)) }.getOrNull()?.let { "rms=%.2f yaw=%.1f pitch=%.1f".format(it.rms, it.yaw, it.pitch) })
                if (lines.isEmpty()) continue
                tiles += draw(img, lines, "$label · $k")
                if (dir == "rostro_frontal") frontN++ else oblN++
                if (tiles.size >= 9) break
            }
            sheet(tiles, label)
        }
        // perfil: silueta en alta resolución y, para Frankfurt, la malla o el ojo y la oreja de la pose
        val pj = JSONObject(File(root, "rostro_perfil/landmarks.json").readText())
        val tiles = ArrayList<Bitmap>()
        for (k in pj.keys().asSequence().sorted()) {
            val img = load("rostro_perfil", k) ?: continue
            val mf = File(root, "rostro_perfil_masks/${k.removeSuffix(".jpg")}_mask.png"); if (!mf.exists()) continue
            val mb = BitmapFactory.decodeFile(mf.path) ?: continue
            val mw = mb.width; val mh = mb.height; val px = IntArray(mw * mh).also { mb.getPixels(it, 0, mw, 0, 0, mw, mh) }
            val mask = Mask(mw, mh, BooleanArray(mw * mh) { Color.red(px[it]) > 127 })
            val e = pj.getJSONObject(k)
            val points = e.optJSONArray("pose")?.let { pa -> val w = e.getInt("w"); val h = e.getInt("h")
                LandmarkDetector.poseKeys((0 until pa.length()).associateWith { i -> pa.getJSONArray(i).let { Triple(it.getDouble(0).toFloat(), it.getDouble(1).toFloat() * h / w, it.getDouble(2).toFloat()) } }) }.orEmpty()
            val p = ReferencePlanes.profilePoints(mask, img.width, img.height, ReferencePlanes.facingRight(meshOf(e), points), ReferencePlanes.noseOf(meshOf(e), points))
                ?: run { println("PERFIL FALLA $k: ${ReferencePlanes.why}"); null } ?: continue
            val (t, o, a) = ReferencePlanes.profileAnchors(p, meshOf(e), points.filterKeys { it in setOf(Landmarks.EAR_L, Landmarks.EAR_R, Landmarks.EYE_L, Landmarks.EYE_R) })
            tiles += draw(img, ReferencePlanes.profile(p, null, t, o, a), "perfil · $k")
            profN++
            if (tiles.size >= 12) break
        }
        sheet(tiles, "perfil", cols = 4)
        File(out, "planos.txt").writeText(rep.toString())
        println("PLANOS: frente $frontN, oblicua $oblN, perfil $profN")
        assumeTrue(frontN > 0)
        assertTrue(frontN >= 5)
    }
}
