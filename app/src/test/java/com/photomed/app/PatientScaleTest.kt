package com.photomed.app

import com.photomed.app.align.AnnotLayer
import com.photomed.app.align.AnnotLine
import com.photomed.app.align.LineMeasure
import com.photomed.app.align.LineMetrics
import com.photomed.app.align.Pt
import com.photomed.app.data.FilePhotoStore
import com.photomed.app.data.PhotoRepository
import com.photomed.app.ui.compare.scaleNotComparable
import com.photomed.app.ui.compare.yawNotComparable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PatientScaleTest {
    @get:Rule val tmp = TemporaryFolder()
    @After fun reset() { LineMeasure.patientHvidMm = null }

    /** Malla mínima con iris (469–471, 474–476) y pupilas (468, 473). */
    private fun mesh(irisW: Float, ipd: Float): List<Pt> = MutableList(478) { Pt(0.5f, 0.5f) }.apply {
        this[468] = Pt(0.5f - ipd / 2, 0.4f); this[473] = Pt(0.5f + ipd / 2, 0.4f)
        this[469] = Pt(0.5f - ipd / 2 - irisW / 2, 0.4f); this[471] = Pt(0.5f - ipd / 2 + irisW / 2, 0.4f)
        this[474] = Pt(0.5f + ipd / 2 - irisW / 2, 0.4f); this[476] = Pt(0.5f + ipd / 2 + irisW / 2, 0.4f)
    }

    @Test
    fun calibratedIrisScalesMillimetres() {
        val m = mesh(0.04f, 0.2f)
        val (avg, src) = LineMeasure.scale(m)!!
        assertEquals("iris", src); assertEquals(11.7f / 0.04f, avg, 0.01f)
        LineMeasure.patientHvidMm = 12.5f
        val (pat, src2) = LineMeasure.scale(m)!!
        assertEquals("iris_paciente", src2); assertEquals(12.5f / 0.04f, pat, 0.01f)
    }

    @Test
    fun hvidStoredInRecordAndSurvivesEdits() {
        val r = PhotoRepository(File(tmp.root, "p"), FilePhotoStore(File(tmp.root, "g")), openStream = { File(it.path!!).inputStream() })
        val e = r.createExpediente("Ana", "1", "", consent = true)
        assertNull(r.hvidOf(e.id))
        r.setHvid(e, 12.1f)
        r.updateExpediente(r.getExpediente(e.id)!!, "Ana María", "1", "nota", true)
        assertEquals(12.1f, r.hvidOf(e.id)!!, 1e-4f)
        assertEquals(12.1f, r.getExpediente(e.id)!!.hvidMm!!, 1e-4f)
        r.setHvid(e, null)
        assertNull(r.hvidOf(e.id))
    }

    @Test
    fun notComparableByYawOrScale() {
        assertNull(yawNotComparable(mapOf("HeadYaw" to "2"), mapOf("HeadYaw" to "9")))
        assertNotNull(yawNotComparable(mapOf("HeadYaw" to "-3"), mapOf("HeadYaw" to "9")))
        fun l(scale: String) = listOf(AnnotLine(AnnotLayer.FOLDS, listOf(Pt(0f, 0f), Pt(1f, 1f)), false, metrics = LineMetrics("x", scale = scale)))
        assertNull(scaleNotComparable(listOf(l("iris"), l("iris"))))
        assertNotNull(scaleNotComparable(listOf(l("iris"), l("interpupilar"))))
    }
}
