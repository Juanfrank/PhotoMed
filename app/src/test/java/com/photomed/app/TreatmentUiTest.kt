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
import com.photomed.app.ui.expediente.InjectionMapOverlay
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

    @Test
    fun tapOnAPointRemovesIt() {
        var done: Treatment? = null
        val t = Treatment(at = 1L, product = "Toxina", zones = setOf(Zone.FOREHEAD), points = listOf(InjectionPoint(Zone.FOREHEAD, 0.5f, 0.5f, "4 U")))
        compose.setContent { InjectionMapOverlay(t) { done = it } }
        compose.onNodeWithContentDescription("Dibujo de Frente y glabela con 1 puntos").performTouchInput { click(center) }
        compose.onNodeWithText("Listo").performClick()
        assertEquals(0, done!!.points.size)
    }
}
