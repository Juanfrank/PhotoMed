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
    @Test fun mapaInyeccion() = shot("mapa_inyeccion") { com.photomed.app.ui.expediente.InjectionMapOverlay(tox) {} }
    @Test fun mapaLesiones() = shot("mapa_lesiones") { com.photomed.app.ui.expediente.LesionMapOverlay(lesions) { _, _ -> } }
    @Test fun registrarTratamiento() = shot("registrar_tratamiento") {
        com.photomed.app.ui.expediente.TreatmentDialog(tox, listOf("Toxina botulínica A"), {}, {}, onEditPoints = {}) {}
    }
    @Test fun fichaDermatologica() = shot("ficha_dermatologica") {
        com.photomed.app.ui.expediente.SkinRecordDialog(com.photomed.app.data.SkinRecord(phototype = 3, glogau = 2, skinType = "mixta",
            flags = setOf("anticoagulantes"), allergies = "lidocaína"), {}) {}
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
