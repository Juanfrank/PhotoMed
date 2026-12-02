package com.photomed.app

import androidx.test.core.app.ApplicationProvider
import com.photomed.app.align.AnnotLayer
import com.photomed.app.align.AnnotLine
import com.photomed.app.align.CorrectionStats
import com.photomed.app.align.FaceAnnotations
import com.photomed.app.align.FaceFrame
import com.photomed.app.align.LineMemory
import com.photomed.app.align.LineMetrics
import com.photomed.app.align.PhotoKeys
import com.photomed.app.align.PriorLine
import com.photomed.app.align.Pt
import com.photomed.app.align.StoredTrace
import com.photomed.app.align.TraceSet
import com.photomed.app.align.WrinkleTuning
import com.photomed.app.ui.compare.changeSummary
import com.photomed.app.ui.compare.lightConditionsDiffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Lo que la app aprende de las revisiones del usuario y lo que muestra al comparar visitas. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReviewLearningTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun t(layer: AnnotLayer, name: String, origin: String = "auto", prev: StoredTrace? = null) =
        StoredTrace(layer, listOf(Pt(0.1f, 0.1f), Pt(0.2f, 0.2f)), false, false, false, LineMetrics(name), origin, prev)

    @Test fun statsFromReviewsAndSuggestedSensitivity() {
        // 10 fotos: de cada 3 surcos propuestos se elimina 2 (la app propone de más)
        val sets = (1..10).map { TraceSet(1f, listOf(t(AnnotLayer.FOLDS, "a"), t(AnnotLayer.FOREHEAD, "b", "editado", t(AnnotLayer.FOREHEAD, "b"))),
            removed = listOf(t(AnnotLayer.FOLDS, "c"), t(AnnotLayer.FOLDS, "d"))) }
        val s = CorrectionStats.of(sets)
        assertEquals(10, s.photos)
        val folds = s.rows.first { it.layer == AnnotLayer.FOLDS }
        assertEquals(10, folds.kept); assertEquals(20, folds.removed); assertEquals(1f / 3f, folds.precision!!, 1e-4f)
        assertEquals(WrinkleTuning.Level.CONSERVATIVE, s.suggestion())
        // la app encuentra poco (todo lo que propone se queda, pero el usuario añade mucho)
        val few = CorrectionStats.of((1..10).map { TraceSet(1f, listOf(t(AnnotLayer.FOLDS, "a"), t(AnnotLayer.FOLDS, "x", "añadido"), t(AnnotLayer.FOLDS, "y", "añadido"))) })
        assertEquals(WrinkleTuning.Level.EXHAUSTIVE, few.suggestion())
        assertTrue(CorrectionStats.csv(s).lines().size >= 3)
        assertNull(CorrectionStats.of(sets.take(1)).suggestion())     // pocos datos: sin sugerencia
    }

    @Test fun stricterInAZoneWhereThePatientRemovesProposals() {
        val m = MutableList(478) { Pt(0.5f, 0.5f) }.apply { this[468] = Pt(0.4f, 0.4f); this[473] = Pt(0.6f, 0.4f); this[1] = Pt(0.5f, 0.55f); this[234] = Pt(0.3f, 0.5f); this[454] = Pt(0.7f, 0.5f) }
        fun face(vararg p: Pt) = FaceFrame.toFace(m, p.toList())!!
        val priors = listOf(
            PriorLine("Ceño 1", AnnotLayer.GLABELLA, face(Pt(0.49f, 0.35f), Pt(0.49f, 0.3f)), removed = true),
            PriorLine("Ceño 2", AnnotLayer.GLABELLA, face(Pt(0.51f, 0.35f), Pt(0.51f, 0.3f)), removed = true))
        fun line(layer: AnnotLayer, x: Float, c: Float) = AnnotLine(layer, listOf(Pt(x, 0.36f), Pt(x, 0.31f)), false, metrics = LineMetrics("l$x", contrastL = c))
        val out = FaceAnnotations.withoutRemoved(m, listOf(line(AnnotLayer.GLABELLA, 0.53f, 3f), line(AnnotLayer.GLABELLA, 0.535f, 9f),
            line(AnnotLayer.FOREHEAD, 0.53f, 3f)), priors)
        // en el ceño solo queda la marcada; en otra capa, sin cambio
        assertEquals(listOf(9f, 3f), out.map { it.metrics!!.contrastL })
        assertEquals(listOf(AnnotLayer.GLABELLA, AnnotLayer.FOREHEAD), out.map { it.layer })
    }

    @Test fun changeSummaryBetweenVisits() {
        val rows = listOf("Nasogeniano derecho" to listOf(LineMetrics("n", lengthMm = 30f, widthMm = 2f), null, LineMetrics("n", lengthMm = 24f, widthMm = 2f)),
            "Ojera derecha" to listOf(LineMetrics("o", areaMm2 = 100f, deltaE = 9f), LineMetrics("o", areaMm2 = 90f, deltaE = 6f)),
            "Solo una vez" to listOf(LineMetrics("s", lengthMm = 10f), null))
        val s = changeSummary(rows)!!
        assertEquals(2, s.size)
        assertTrue(s.any { it.contains("largo -20 %") })
        assertTrue(s.any { it.contains("área -10 %") && it.contains("9.0 → 6.0") || it.contains("9,0 → 6,0") })
    }

    @Test fun lightChangeIsDetected() {
        assertTrue(lightConditionsDiffer(mapOf("LightFace" to "0.50"), mapOf("LightFace" to "0.75")))
        assertTrue(lightConditionsDiffer(mapOf("FlashFired" to "true"), mapOf("FlashFired" to "false")))
        assertFalse(lightConditionsDiffer(mapOf("LightFace" to "0.50", "LightAsymmetry" to "0.1"), mapOf("LightFace" to "0.55", "LightAsymmetry" to "0.15")))
    }

    @Test fun patientMemoryWithCorrectionsSurvivesBackup() {
        val m = MutableList(478) { Pt(0.5f, 0.5f) }.apply { this[468] = Pt(0.4f, 0.4f); this[473] = Pt(0.6f, 0.4f); this[1] = Pt(0.5f, 0.55f) }
        val uri = "content://test/original"
        LineMemory.save(ctx, uri, m, emptyList(), FaceFrame.pupils(m), 1f)
        LineMemory.saveConfirmed(ctx, uri, TraceSet(1f, listOf(t(AnnotLayer.FOLDS, "Surco añadido 1", "añadido")), removed = listOf(t(AnnotLayer.FOLDS, "Marioneta derecha"))))
        // copia: los datos de la foto viajan con ella y se restauran con la URI nueva
        val data = PhotoKeys.export(ctx, uri)
        PhotoKeys.import(ctx, "content://test/restaurada", data)
        val p = LineMemory.priors(ctx, listOf("content://test/restaurada"))
        assertTrue(p.any { it.name == "Surco añadido 1" && it.confirmed })
        assertTrue(p.any { it.name == "Marioneta derecha" && it.removed })
    }
}
