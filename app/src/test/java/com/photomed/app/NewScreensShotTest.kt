package com.photomed.app

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.photomed.app.data.Expediente
import com.photomed.app.data.InjectionPoint
import com.photomed.app.data.Lesion
import com.photomed.app.data.LesionObservation
import com.photomed.app.data.Treatment
import com.photomed.app.data.Zone
import com.photomed.app.ui.theme.PhotoMedTheme
import org.junit.Rule
import org.junit.Test
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

/** Capturas de lo nuevo en 2.69–2.70 (se copian a build/reports/nuevas). */
class NewScreensShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, useDeviceResolution = false)
    private val day = 86_400_000L
    private val now = 1_763_400_000_000L
    private val exp = Expediente("0012", "María José Peña", "0012", "Toxina botulínica tercio superior", true, now - 90 * day, File("."), 14, now - 2 * day, hvidMm = 12.1f)
    private val tox = Treatment(at = now - 16 * day, product = "Toxina botulínica A", dose = "24", unit = "U", lot = "C3412",
        zones = setOf(Zone.FOREHEAD, Zone.PERIOCULAR), controlAt = now - 2 * day,
        points = listOf(InjectionPoint(Zone.FOREHEAD, 0.38f, 0.42f, "4 U"), InjectionPoint(Zone.FOREHEAD, 0.5f, 0.4f, "4 U"), InjectionPoint(Zone.FOREHEAD, 0.62f, 0.42f, "4 U"),
            InjectionPoint(Zone.FOREHEAD, 0.44f, 0.6f, "6 U"), InjectionPoint(Zone.FOREHEAD, 0.56f, 0.6f, "6 U")),
        scales = mapOf("GAIS" to "2", "Satisfacción del paciente" to "5"))
    private val filler = Treatment(at = now - 60 * day, product = "Ácido hialurónico", dose = "1", unit = "ml", lot = "HA-77", zones = setOf(Zone.LIPS))
    private val lesions = listOf(
        Lesion(1, Zone.BACK, 0.35f, 0.3f, "nevus", now - 300 * day, listOf(LesionObservation(now - 300 * day, "4"), LesionObservation(now - 10 * day, "4,2"))),
        Lesion(2, Zone.BACK, 0.62f, 0.55f, "", now - 120 * day, listOf(LesionObservation(now - 120 * day, "3"))))

    private fun shot(name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) { PhotoMedTheme(darkTheme = false) { content() } }

    @Test fun expedienteConTratamientos() = shot("expediente_tratamientos") {
        com.photomed.app.ui.expediente.ExpedienteContent(exp, emptyList(), SnackbarHostState(), {}, {}, {}, {}, {},
            treatments = listOf(filler, tox), lesions = lesions,
            skin = com.photomed.app.data.SkinRecord(phototype = 3, glogau = 2, skinType = "mixta"))
    }
    /** Modo anotación con las marcas clínicas: foto (relleno de piel), marcas dibujadas, barra de herramientas y opciones. */
    private fun anotacion(tool: com.photomed.app.ui.gallery.InkTool) = shot(if (tool == com.photomed.app.ui.gallery.InkTool.INJECTION) "anotacion_inyeccion" else "anotacion_lesion") {
        val strokes = listOf(0.38f to 0.30f, 0.5f to 0.28f, 0.62f to 0.30f).map { (x, y) ->
            com.photomed.app.align.InkStroke(0xFFFFD54F.toInt(), 0.004f, listOf(com.photomed.app.align.Pt(x, y)), kind = com.photomed.app.align.InkStroke.SYMBOL,
                shape = com.photomed.app.align.InkRenderer.SYRINGE, text = "4 U", side = "auto", size = 0.045f, mark = com.photomed.app.align.InkStroke.INJECTION)
        } + listOf("plus" to (0.5f to 0.45f), "dot" to (0.6f to 0.48f)).map { (sh, xy) ->
            com.photomed.app.align.InkStroke(0xFFFFD54F.toInt(), 0.004f, listOf(com.photomed.app.align.Pt(xy.first, xy.second)), kind = com.photomed.app.align.InkStroke.SYMBOL,
                shape = sh, text = "2 U", side = "auto", size = 0.036f, mark = com.photomed.app.align.InkStroke.INJECTION)
        } + com.photomed.app.align.InkStroke(0xFFFF9E80.toInt(), 0.004f, listOf(com.photomed.app.align.Pt(0.3f, 0.75f)), kind = com.photomed.app.align.InkStroke.SYMBOL,
            shape = com.photomed.app.align.InkRenderer.LESION_MARK, text = "L1 · 4 mm", side = "auto", size = 0.045f, mark = com.photomed.app.align.InkStroke.LESION) +
            com.photomed.app.align.InkStroke(0xFFFF9E80.toInt(), 0.004f, (0 until 24).map { k -> val a = 2 * Math.PI * k / 24
                com.photomed.app.align.Pt(0.62f + 0.09f * Math.cos(a).toFloat() * (1 + 0.15f * Math.sin(3 * a).toFloat()), 0.95f + 0.06f * Math.sin(a).toFloat()) },
                kind = com.photomed.app.align.InkStroke.SYMBOL, shape = com.photomed.app.align.InkRenderer.LESION_AREA, text = "L2", side = "auto", size = 0.036f,
                mark = com.photomed.app.align.InkStroke.LESION)
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
            androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFC9967A))) {
                drawIntoCanvas { c -> com.photomed.app.align.InkRenderer.draw(c.nativeCanvas, strokes, size.width, { p -> android.graphics.PointF(p.x * size.width, p.y * size.width) }, density) }
            }
            com.photomed.app.ui.gallery.InkRail(com.photomed.app.ui.gallery.InkStyle(tool = tool), {}, true, {}, {}, {},
                androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.CenterEnd).padding(8.dp))
            com.photomed.app.ui.gallery.InkOptions(com.photomed.app.ui.gallery.InkStyle(tool = tool, color = 0xFFFFEA00.toInt(), markRef = if (tool == com.photomed.app.ui.gallery.InkTool.INJECTION) "p1" else "", markValue = if (tool == com.photomed.app.ui.gallery.InkTool.INJECTION) "4 U" else "", lesionArea = tool == com.photomed.app.ui.gallery.InkTool.LESION), {},
                androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth(),
                marks = com.photomed.app.ui.gallery.MarkChoices(listOf(com.photomed.app.data.Product(id = "p1", name = "Toxina botulínica A", dosePerPoint = "4", lot = "C3412")),
                    listOf(1 to "nevus", 2 to ""), 3))
        }
    }
    @Test fun anotacionInyeccion() = anotacion(com.photomed.app.ui.gallery.InkTool.INJECTION)
    @Test fun anotacionLesion() = anotacion(com.photomed.app.ui.gallery.InkTool.LESION)
    @Test fun pestanaTratamientos() = shot("pestana_tratamientos") {
        com.photomed.app.ui.expediente.ExpedienteContent(exp, emptyList(), SnackbarHostState(), {}, {}, {}, {}, {},
            treatments = listOf(filler, tox), initialTab = 1)
    }
    @Test fun pestanaLesiones() = shot("pestana_lesiones") {
        com.photomed.app.ui.expediente.ExpedienteContent(exp, emptyList(), SnackbarHostState(), {}, {}, {}, {}, {},
            treatments = listOf(filler, tox), lesions = lesions + Lesion(3, Zone.LEGS, 0.4f, 0.6f, "queratosis", now - 200 * day, removedAt = now - 30 * day), initialTab = 2)
    }
    @Test fun registrarTratamiento() = shot("registrar_tratamiento") {
        com.photomed.app.ui.expediente.TreatmentDialog(tox, listOf("Toxina botulínica A"), {}, {}) {}
    }
    @Test fun fichaDermatologica() = shot("ficha_dermatologica") {
        com.photomed.app.ui.expediente.SkinRecordDialog(com.photomed.app.data.SkinRecord(phototype = 3, glogau = 2, skinType = "mixta",
            flags = setOf("anticoagulantes"), allergies = "lidocaína"), {}) {}
    }
    @Test fun catalogoProductos() = shot("catalogo_productos") {
        com.photomed.app.ui.gallery.ProductCatalogDialog(listOf(com.photomed.app.data.Product(id = "p1", name = "Toxina botulínica A", dosePerPoint = "4", lot = "C3412"),
            com.photomed.app.data.Product(id = "p2", name = "Ácido hialurónico 20 mg/ml", unit = "ml", dosePerPoint = "0,1", lot = "HA-77"),
            com.photomed.app.data.Product(id = "p3", name = "Bioestimulador", unit = "ml")), "p1", {}, {}, {}, {})
    }
    @Test fun elegirLesion() = shot("elegir_lesion") {
        com.photomed.app.ui.gallery.LesionPickerDialog(lesions, 3, 1, {}, {}, {}) { _, _ -> }
    }
    @Test fun consentimiento() = shot("consentimiento") {
        com.photomed.app.ui.expediente.ConsentDialog(exp, null, {}) { _, _ -> }
    }
    @Test fun avisoIdentificable() = shot("aviso_identificable") { com.photomed.app.ui.gallery.IdentifiableNotice({}) {} }
    @Test fun presentacion() = shot("presentacion") {
        val a = android.graphics.Bitmap.createBitmap(300, 400, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFC9967A.toInt()) }
        val b = android.graphics.Bitmap.createBitmap(300, 400, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFD9AC92.toInt()) }
        com.photomed.app.ui.compare.PresentationMode(listOf(a to "Antes · 2 sep", b to "Después · día 14 (Toxina)")) {}
    }
}

