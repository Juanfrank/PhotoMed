package com.photomed.app

import com.photomed.app.align.AnnotLayer
import com.photomed.app.align.AnnotLine
import com.photomed.app.align.IntendedUse
import com.photomed.app.align.LineMetrics
import com.photomed.app.align.Pt
import com.photomed.app.ui.compare.metricRows
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Módulo de interpretación: encendido en la compilación publicada, con avisos; el interruptor sigue funcionando. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IntendedUseTest {
    private val default = IntendedUse.interpretation
    @After fun reset() { IntendedUse.interpretation = default }

    @Test fun publishedBuildHasInterpretationOn() = assertTrue(BuildConfig.CLINICAL_INTERPRETATION)

    @Test
    fun gradesTypesShadingDepthAndFindingsAreRemoved() {
        IntendedUse.interpretation = false
        val fold = AnnotLine(AnnotLayer.FOLDS, listOf(Pt(0f, 0f), Pt(1f, 1f)), false,
            metrics = LineMetrics("Nasogeniano derecho", lengthMm = 30f, widthMm = 2f, contrastL = 5f, depthMm = 1.1f, grade = 3, type = "x"))
        val relief = fold.copy(metrics = fold.metrics!!.copy(name = "r", depthSource = "relieve"))
        val spot = AnnotLine(AnnotLayer.SPOTS, listOf(Pt(0f, 0f), Pt(1f, 1f)), true)
        val out = IntendedUse.lines(listOf(fold, relief, spot))
        assertEquals(2, out.size)
        val m = out[0].metrics!!
        assertNull(m.grade); assertNull(m.type); assertNull(m.depthMm); assertEquals(30f, m.lengthMm!!, 0f)
        assertNotNull(out[1].metrics!!.depthMm)
        val labels = metricRows(m).map { it.first }
        assertTrue(labels.none { it.startsWith("Grado") || it.startsWith("Profundidad") })
    }

    @Test
    fun moduleCanBeSwitchedOnForTheDeviceRoute() {
        IntendedUse.interpretation = true
        val l = AnnotLine(AnnotLayer.SPOTS, listOf(Pt(0f, 0f), Pt(1f, 1f)), true, metrics = LineMetrics("a", grade = 2))
        assertEquals(2, IntendedUse.lines(listOf(l)).single().metrics!!.grade)
    }
}
