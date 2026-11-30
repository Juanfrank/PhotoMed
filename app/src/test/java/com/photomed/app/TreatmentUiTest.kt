package com.photomed.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.photomed.app.data.InjectionPoint
import com.photomed.app.data.Treatment
import com.photomed.app.data.Zone
import com.photomed.app.ui.expediente.TreatmentsCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Interfaz de tratamientos. Los diálogos con campos de texto (registro y dosis) no llegan a reposo en Robolectric
 * (cursor animado en otra ventana): su lógica se prueba en TreatmentTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w400dp-h900dp")
class TreatmentUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun cardShowsProductDoseAndControl() {
        var added = false
        val t = Treatment(at = 1_700_000_000_000L, product = "Toxina", dose = "20", unit = "U", lot = "L9", controlAt = 1_701_209_600_000L)
        compose.setContent { TreatmentsCard(listOf(t), onAdd = { added = true }, onOpen = {}) }
        compose.onNodeWithText("Toxina", substring = true).assertExists()
        compose.onNodeWithText("control:", substring = true).assertExists()
        compose.onNodeWithText("Registrar", substring = true).performClick()
        assertTrue(added)
    }

}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w400dp-h900dp")
class LesionMapTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun marksOnAPhotoFeedTheRecords() {
        val tmp = java.nio.file.Files.createTempDirectory("marcas").toFile()
        val r = com.photomed.app.data.PhotoRepository(java.io.File(tmp, "p"), com.photomed.app.data.FilePhotoStore(java.io.File(tmp, "g")))
        val e = r.createExpediente("Ana", "1", "", consent = true)
        val t = Treatment(at = 1_700_000_000_000L, product = "Toxina", zones = setOf(Zone.FOREHEAD))
        r.saveTreatment(e, t)
        val ph = com.photomed.app.data.Photo(android.net.Uri.parse("file:///f.jpg"), "tercio_superior_x.jpg", Zone.FOREHEAD, 1_700_000_100_000L)
        fun ink(vararg s: com.photomed.app.align.InkStroke) = com.photomed.app.align.InkSet(1.33f, s.toList())
        val inj = com.photomed.app.align.InkStroke(0, 0.004f, listOf(com.photomed.app.align.Pt(0.4f, 0.3f)), kind = com.photomed.app.align.InkStroke.SYMBOL,
            shape = com.photomed.app.align.InkRenderer.SYRINGE, mark = com.photomed.app.align.InkStroke.INJECTION, ref = t.id, value = "4 U")
        val les = com.photomed.app.align.InkStroke(0, 0.004f, listOf(com.photomed.app.align.Pt(0.6f, 0.5f)), kind = com.photomed.app.align.InkStroke.SYMBOL,
            shape = com.photomed.app.align.InkRenderer.LESION_MARK, text = "L1 · 3 mm", mark = com.photomed.app.align.InkStroke.LESION, ref = "1", value = "3")
        com.photomed.app.data.MarkSync.sync(r, e, ph, ink(inj, les))
        assertEquals("4 U", r.treatments(e).single().points.single().dose)
        val l1 = r.lesions(e).single()
        assertEquals(1, l1.number); assertEquals("3", l1.observations.single().diameterMm)
        // otra vez lo mismo: no cambia nada; borrar las marcas las quita de los registros (la lesión queda, sin esa observación)
        com.photomed.app.data.MarkSync.sync(r, e, ph, ink(inj, les))
        assertEquals(1, r.treatments(e).single().points.size)
        com.photomed.app.data.MarkSync.sync(r, e, ph, ink())
        assertTrue(r.treatments(e).single().points.isEmpty())
        assertTrue(r.lesions(e).single().observations.isEmpty())
        // lesión como zona: el registro toma el centro del contorno; el contorno se cierra para borrar y seleccionar
        val zona = com.photomed.app.align.InkStroke(0, 0.004f, listOf(com.photomed.app.align.Pt(0.2f, 0.2f), com.photomed.app.align.Pt(0.4f, 0.2f), com.photomed.app.align.Pt(0.3f, 0.5f)),
            kind = com.photomed.app.align.InkStroke.SYMBOL, shape = com.photomed.app.align.InkRenderer.LESION_AREA, mark = com.photomed.app.align.InkStroke.LESION, ref = "2")
        com.photomed.app.data.MarkSync.sync(r, e, ph, ink(zona))
        val l2 = r.lesions(e).first { it.number == 2 }
        assertEquals(0.3f, l2.x, 1e-4f); assertEquals(0.3f, l2.y, 1e-4f)
        val outline = com.photomed.app.align.InkRenderer.outline(zona)
        assertEquals(outline.first(), outline.last())
        // las marcas se guardan con la foto (ida y vuelta del JSON)
        val back = com.photomed.app.align.Annotations.read(com.photomed.app.align.Annotations.write(ink(inj, les)))!!
        assertEquals(listOf("4 U", "3"), back.strokes.map { it.value })
        assertEquals(listOf(com.photomed.app.align.InkStroke.INJECTION, com.photomed.app.align.InkStroke.LESION), back.strokes.map { it.mark })
    }

    @Test
    fun storedAndAudited() {
        val tmp = java.nio.file.Files.createTempDirectory("les").toFile()
        val r = com.photomed.app.data.PhotoRepository(java.io.File(tmp, "p"), com.photomed.app.data.FilePhotoStore(java.io.File(tmp, "g")))
        val e = r.createExpediente("Ana", "1", "", consent = true)
        val l = com.photomed.app.data.Lesion(1, Zone.LEGS, 0.3f, 0.6f, "nevus", 5L, listOf(com.photomed.app.data.LesionObservation(5L, "3,5", "borde regular")))
        r.saveLesions(e, listOf(l), "L1 creada")
        assertEquals(listOf(l), r.lesions(e))
        assertTrue(com.photomed.app.data.AuditLog.entries(e.metaDir).any { it.action == com.photomed.app.data.AuditLog.LESIONS })
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProductCatalogTest {
    private val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun catalogIsReusableAndMarksCreateTheDayTreatment() {
        val tox = com.photomed.app.data.Product(name = "Toxina A", unit = "U", dosePerPoint = "4", lot = "C1")
        com.photomed.app.data.ProductCatalog.upsert(ctx, tox)
        assertEquals(listOf(tox), com.photomed.app.data.ProductCatalog.read(ctx))
        val tmp = java.nio.file.Files.createTempDirectory("cat").toFile()
        val r = com.photomed.app.data.PhotoRepository(java.io.File(tmp, "p"), com.photomed.app.data.FilePhotoStore(java.io.File(tmp, "g")))
        val e = r.createExpediente("Ana", "1", "", consent = true)
        val ph = com.photomed.app.data.Photo(android.net.Uri.parse("file:///f.jpg"), "tercio_superior_x.jpg", Zone.FOREHEAD, 1_700_000_100_000L)
        val t = com.photomed.app.data.MarkSync.treatmentFor(r, e, ph, tox)
        assertEquals("Toxina A", t.product); assertEquals("C1", t.lot); assertEquals(setOf(Zone.FOREHEAD), t.zones)
        // la misma foto otra vez: el mismo tratamiento (no se duplica)
        assertEquals(t.id, com.photomed.app.data.MarkSync.treatmentFor(r, e, ph, tox).id)
        fun pt(x: Float, d: String) = com.photomed.app.align.InkStroke(0, 0.004f, listOf(com.photomed.app.align.Pt(x, 0.3f)), kind = com.photomed.app.align.InkStroke.SYMBOL,
            shape = "dot", mark = com.photomed.app.align.InkStroke.INJECTION, ref = t.id, value = d)
        com.photomed.app.data.MarkSync.sync(r, e, ph, com.photomed.app.align.InkSet(1.33f, listOf(pt(0.3f, "4 U"), pt(0.5f, "4 U"), pt(0.7f, "6 U"))))
        val after = r.treatments(e).single()
        assertEquals(3, after.points.size); assertEquals("14", after.dose)
        com.photomed.app.data.ProductCatalog.delete(ctx, tox.id)
        assertTrue(com.photomed.app.data.ProductCatalog.read(ctx).isEmpty())
    }
}
