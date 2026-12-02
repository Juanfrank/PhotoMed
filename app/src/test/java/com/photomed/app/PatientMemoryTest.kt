package com.photomed.app

import androidx.test.core.app.ApplicationProvider
import com.photomed.app.align.AnnotLayer
import com.photomed.app.align.AnnotLine
import com.photomed.app.align.ConfirmedTraces
import com.photomed.app.align.FaceAnnotations
import com.photomed.app.align.FaceFrame
import com.photomed.app.align.FreehandTrace
import com.photomed.app.align.LineMemory
import com.photomed.app.align.LineMetrics
import com.photomed.app.align.Pt
import com.photomed.app.align.StoredTrace
import com.photomed.app.align.TraceJson
import com.photomed.app.align.TraceSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Memoria del paciente con las correcciones del usuario, y el trazo a mano frente al ajuste automático. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PatientMemoryTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun mesh(mirror: Boolean = false) = MutableList(478) { Pt(0.5f, 0.5f) }.apply {
        fun put(i: Int, x: Float, y: Float) { this[i] = Pt(if (mirror) 1f - x else x, y) }
        put(468, 0.4f, 0.4f); put(473, 0.6f, 0.4f); put(1, 0.5f, 0.55f); put(234, 0.3f, 0.5f); put(454, 0.7f, 0.5f)
    }
    private fun line(name: String, vararg p: Pt) = AnnotLine(AnnotLayer.FOLDS, p.toList(), false, metrics = LineMetrics(name))
    private fun trace(name: String, vararg p: Pt) = StoredTrace(AnnotLayer.FOLDS, p.toList(), false, false, false, LineMetrics(name), origin = "añadido")

    @Test fun faceFrameIsTheSameInAMirroredPhoto() {
        val p = listOf(Pt(0.42f, 0.6f), Pt(0.45f, 0.7f))
        val a = FaceFrame.toFace(mesh(), p)!!; val b = FaceFrame.toFace(mesh(mirror = true), p.map { Pt(1f - it.x, it.y) })!!
        a.zip(b).forEach { (u, v) -> assertEquals(u.x, v.x, 1e-4f); assertEquals(u.y, v.y, 1e-4f) }
    }

    @Test fun correctionsWeighOnTheNextPhoto() {
        val uri = "content://test/foto1"; val m = mesh()
        val auto = line("Nasogeniano derecho", Pt(0.42f, 0.6f), Pt(0.43f, 0.7f))
        // análisis de la foto 1 (aquí la vista es la original: alto / ancho 1)
        LineMemory.save(ctx, uri, m, listOf(auto), FaceFrame.pupils(m), 1f)
        // el usuario elimina el nasogeniano (falso positivo) y dibuja un surco
        val set = TraceSet(1f, listOf(trace("Surco añadido 1", Pt(0.55f, 0.6f), Pt(0.56f, 0.7f))),
            removed = listOf(trace("Nasogeniano derecho", Pt(0.42f, 0.6f), Pt(0.43f, 0.7f))))
        LineMemory.saveConfirmed(ctx, uri, set)
        val pr = LineMemory.priors(ctx, listOf(uri))
        assertTrue(pr.any { it.name == "Surco añadido 1" && it.confirmed })
        assertTrue(pr.any { it.name == "Nasogeniano derecho" && it.removed })
        assertFalse(pr.any { it.name == "Nasogeniano derecho" && !it.removed })
        // foto 2: lo detectado donde se eliminó no se vuelve a proponer; lo demás, sí
        val other = line("Marioneta derecha", Pt(0.45f, 0.75f), Pt(0.45f, 0.85f))
        val kept = FaceAnnotations.withoutRemoved(m, listOf(auto, other), pr)
        assertEquals(listOf("Marioneta derecha"), kept.map { it.metrics!!.name })
        // un nuevo análisis de la foto 1 no borra lo revisado
        LineMemory.save(ctx, uri, m, listOf(auto))
        assertTrue(LineMemory.priors(ctx, listOf(uri)).any { it.name == "Surco añadido 1" && it.confirmed })
    }

    @Test fun userStrokeAndAutomaticAdjustmentCanBeSwapped() {
        val auto = listOf(Pt(0.1f, 0.1f), Pt(0.2f, 0.2f)); val mine = listOf(Pt(0.1f, 0.12f), Pt(0.2f, 0.22f))
        val t = trace("Surco añadido 1", *auto.toTypedArray()).copy(alt = mine, altMetrics = LineMetrics("Surco añadido 1", lengthMm = 9f))
        var s = TraceSet(1f, listOf(t))
        assertEquals(mapOf("Surco añadido 1" to false), s.strokeChoice)
        s = ConfirmedTraces.toggleStroke(s, "Surco añadido 1")
        assertEquals(mine, s.traces[0].points); assertEquals(9f, s.traces[0].metrics!!.lengthMm!!, 0f); assertTrue(s.traces[0].userStroke)
        // se guarda y se lee igual
        val back = TraceJson.read(TraceJson.write(s))!!
        assertEquals(true, back.strokeChoice["Surco añadido 1"]); assertEquals(auto.size, back.traces[0].alt!!.size)
        s = ConfirmedTraces.toggleStroke(back, "Surco añadido 1")
        assertFalse(s.traces[0].userStroke)
    }

    @Test fun redrawingAnAreaKeepsItAZone() {
        val sq = listOf(Pt(0.1f, 0.1f), Pt(0.2f, 0.1f), Pt(0.2f, 0.2f), Pt(0.1f, 0.2f))
        val zone = StoredTrace(AnnotLayer.DARK_CIRCLES, sq, true, true, false, LineMetrics("Ojera derecha", areaMm2 = 100f))
        val big = listOf(Pt(0.1f, 0.1f), Pt(0.3f, 0.1f), Pt(0.3f, 0.2f), Pt(0.1f, 0.2f))
        val s = ConfirmedTraces.replace(TraceSet(1f, listOf(zone)), "Ojera derecha", big, null)
        val t = s.traces[0]
        assertTrue(t.closed && t.filled); assertEquals(200f, t.metrics!!.areaMm2!!, 0.5f); assertTrue("Ojera derecha" in s.editedNames)
    }

    @Test fun theUserStrokeDirectionWeighs() {
        val a = listOf(Pt(0f, 0f), Pt(0f, 1f)); val b = listOf(Pt(0f, 0f), Pt(0.05f, 1f)); val c = listOf(Pt(0f, 0f), Pt(1f, 0.2f))
        assertTrue(FreehandTrace.agree(a, b) >= FreehandTrace.SNAP_MIN_AGREE)
        assertTrue(FreehandTrace.agree(a, c) < FreehandTrace.SNAP_MIN_AGREE)
    }
}
