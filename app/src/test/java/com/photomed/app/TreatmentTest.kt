package com.photomed.app

import android.net.Uri
import com.photomed.app.data.AuditLog
import com.photomed.app.data.ControlReminder
import com.photomed.app.data.FilePhotoStore
import com.photomed.app.data.InjectionPoint
import com.photomed.app.data.Photo
import com.photomed.app.data.PhotoRepository
import com.photomed.app.data.Treatment
import com.photomed.app.data.Treatments
import com.photomed.app.data.Zone
import com.photomed.app.ui.compare.stampLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TreatmentTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun day(d: Int, h: Int = 10) = Calendar.getInstance().apply { set(2026, 2, d, h, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

    @Test
    fun storedWithPointsScalesAndAudit() {
        val r = PhotoRepository(File(tmp.root, "p"), FilePhotoStore(File(tmp.root, "g")), openStream = { File(it.path!!).inputStream() })
        val e = r.createExpediente("Ana", "3", "", consent = true)
        val t = Treatment(at = day(1), product = "Toxina A", dose = "20", unit = "U", lot = "L123", zones = setOf(Zone.FOREHEAD),
            controlAt = day(15), points = listOf(InjectionPoint(Zone.FOREHEAD, 0.4f, 0.3f, "4 U")), scales = mapOf("GAIS" to "2"))
        r.saveTreatment(e, t)
        val back = r.treatments(e).single()
        assertEquals(t, back)
        assertEquals(1, r.upcomingControls(day(2)).size)
        r.deleteTreatment(e, t.id)
        assertTrue(r.treatments(e).isEmpty())
        assertEquals(listOf("registrado", "borrado"), AuditLog.entries(e.metaDir).filter { it.action == AuditLog.TREATMENT }.map { it.details["accion"] })
    }

    @Test
    fun dayNLabelsUseLastTreatmentOfTheZone() {
        val tox = Treatment(at = day(1, 18), product = "Toxina", zones = setOf(Zone.FOREHEAD))
        val filler = Treatment(at = day(5), product = "Relleno", zones = setOf(Zone.LIPS))
        val list = listOf(tox, filler)
        assertEquals(14, Treatments.dayN(tox, day(15, 8)))
        assertEquals(tox, Treatments.lastBefore(list, day(20), Zone.FOREHEAD))
        assertNull(Treatments.lastBefore(list, day(20), Zone.NECK))
        fun ph(z: Zone, t: Long) = Photo(Uri.parse("file:///x$t"), "x$t.jpg", z, t)
        val labels = stampLabels(listOf(ph(Zone.FOREHEAD, day(1, 9)), ph(Zone.FOREHEAD, day(15))), list)
        assertTrue(labels[0], labels[0].endsWith("día 0 (Toxina)"))
        assertTrue(labels[1], labels[1].endsWith("día 14 (Toxina)"))
        // antes de cualquier tratamiento: solo la fecha
        assertTrue(!stampLabels(listOf(ph(Zone.LIPS, day(1))), list)[0].contains("día"))
    }

    @Test
    fun reminderAtNineOnControlDay() {
        val c = Calendar.getInstance().apply { timeInMillis = ControlReminder.alertAt(day(15, 17)) }
        assertEquals(9, c.get(Calendar.HOUR_OF_DAY)); assertEquals(15, c.get(Calendar.DAY_OF_MONTH))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TreatmentReportTest {
    @Test
    fun reportLinesIncludePointsAndScalesOnlyForClinician() {
        val t = Treatment(at = 1_700_000_000_000L, product = "Toxina", dose = "20", unit = "U", lot = "L1", zones = setOf(Zone.FOREHEAD),
            points = listOf(InjectionPoint(Zone.FOREHEAD, 0.4f, 0.3f, "4 U"), InjectionPoint(Zone.FOREHEAD, 0.6f, 0.3f, "4 U")),
            scales = mapOf("GAIS" to "2"))
        val seq = listOf(Photo(android.net.Uri.parse("file:///a"), "a.jpg", Zone.FOREHEAD, 1_701_000_000_000L))
        val clin = com.photomed.app.ui.compare.CompareExport.treatmentLines(listOf(t), seq, patient = false).single()
        org.junit.Assert.assertTrue(clin, clin.contains("lote L1") && clin.contains("2 puntos") && clin.contains("GAIS 2"))
        val pat = com.photomed.app.ui.compare.CompareExport.treatmentLines(listOf(t), seq, patient = true).single()
        org.junit.Assert.assertTrue(pat, !pat.contains("lote") && pat.contains("Toxina"))
        // de otra zona, no entra
        org.junit.Assert.assertTrue(com.photomed.app.ui.compare.CompareExport.treatmentLines(listOf(t.copy(zones = setOf(Zone.LIPS))), seq, false).isEmpty())
    }
}
