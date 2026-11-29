package com.photomed.app

import android.graphics.Bitmap
import com.photomed.app.align.AnnotLayer
import com.photomed.app.align.AnnotLine
import com.photomed.app.align.LineMetrics
import com.photomed.app.align.Pt
import com.photomed.app.export.Report
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class ReportTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun fold(depth: Float, grade: Int) = AnnotLine(AnnotLayer.FOLDS, listOf(Pt(0f, 0f), Pt(1f, 1f)), false,
        metrics = LineMetrics("Surco nasogeniano derecho", lengthMm = 30f, widthMm = 2f, contrastL = 5f, depthMm = depth, grade = grade))

    @Test
    fun rowsAndCsvWithDifference() {
        val rows = Report.rows(listOf(listOf(fold(1.2f, 3)), listOf(fold(0.8f, 2))), setOf(AnnotLayer.FOLDS))
        val depth = rows.first { it.label == "Profundidad, mm" }
        assertEquals(-0.4f, depth.delta!!, 1e-4f)
        // las capas ocultas no entran
        assertTrue(Report.rows(listOf(listOf(fold(1f, 2))), setOf(AnnotLayer.LIPS)).isEmpty())
        val csv = Report.csv(listOf("1 ene", "1 mar"), rows).lines()
        assertTrue(csv[0].startsWith("Medida;Magnitud;1 ene;1 mar;Diferencia"))
        assertTrue(csv.any { it.startsWith("Surco nasogeniano derecho;Profundidad, mm;1.20;0.80;-0.40") })
        assertEquals("se ve más suave", Report.plain(rows))
    }

    @Test
    fun pdfIsWritten() {
        val rows = Report.rows(listOf(listOf(fold(1.2f, 3)), listOf(fold(1.2f, 3))), setOf(AnnotLayer.FOLDS))
        val img = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFD9A88A.toInt()) }
        for (patient in listOf(false, true)) {
            val pages = mutableListOf<Bitmap>()
            val n = Report.render(Report.Content("Informe", "Ana · Exp. 9", "Rostro frontal", listOf(img to "1 ene", img to "1 mar"),
                listOf("1 ene", "1 mar"), rows, listOf("Surcos" to 0xFF00FF00.toInt()), listOf("PhotoMed"), patient), object : Report.Pages {
                override fun start(n: Int, w: Int, h: Int) = android.graphics.Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { pages += it })
                override fun finish() {}
            })
            assertEquals(1, n); assertEquals(1, pages.size)
            System.getenv("REPORT_PNG")?.let { d -> java.io.File(d, "report_$patient.png").outputStream().use { pages[0].compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        // muchas filas: varias páginas
        val many = (1..120).map { Report.Row("Medida $it", "Longitud, mm", listOf(1f, 2f)) }
        val n = Report.render(Report.Content("Informe", null, "x", emptyList(), listOf("a", "b"), many, emptyList(), emptyList(), false),
            object : Report.Pages {
                override fun start(n: Int, w: Int, h: Int) = android.graphics.Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))
                override fun finish() {}
            })
        assertTrue(n >= 3)
        assertEquals("sin cambios apreciables", Report.plain(rows))
    }
}

class RepeatabilityTest {
    @Test
    fun meanSdAndCv() {
        val r = com.photomed.app.export.Report.repeatability(listOf(
            com.photomed.app.export.Report.Row("Surco", "Longitud, mm", listOf(30f, 31f, 29f)),
            com.photomed.app.export.Report.Row("Surco", "Ancho, mm", listOf(2f, null, 2.2f))))
        assertEquals(1, r.size)
        assertEquals(30.0, r[0].mean, 1e-6); assertEquals(1.0, r[0].sd, 1e-6); assertEquals(3.333, r[0].cv!!, 1e-3)
    }
}
