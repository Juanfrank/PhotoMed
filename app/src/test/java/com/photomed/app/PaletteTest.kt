package com.photomed.app

import com.photomed.app.align.AnnotLayer
import com.photomed.app.ui.camera.LayerPalette
import org.junit.Assert.assertTrue
import org.junit.Test

/** Recomendación 28: la paleta de capas se lee sobre todos los fototipos y no confunde capas que se ven a la vez. */
class PaletteTest {
    private val face = listOf(AnnotLayer.CONTOUR, AnnotLayer.HAIRLINE, AnnotLayer.EYES, AnnotLayer.NOSE, AnnotLayer.LIPS, AnnotLayer.FOLDS,
        AnnotLayer.FOREHEAD, AnnotLayer.GLABELLA, AnnotLayer.CROWS_FEET, AnnotLayer.DARK_CIRCLES, AnnotLayer.EYE_BAGS, AnnotLayer.JAWLINE,
        AnnotLayer.PAPADA, AnnotLayer.INFRAORBITAL, AnnotLayer.PERIORAL, AnnotLayer.SPOTS, AnnotLayer.SPIDER_VEINS)
    private val body = listOf(AnnotLayer.CONTOUR, AnnotLayer.BODY_AXES, AnnotLayer.FINGERS, AnnotLayer.NAILS, AnnotLayer.BODY_POINTS,
        AnnotLayer.SPOTS, AnnotLayer.SPIDER_VEINS, AnnotLayer.VARICES, AnnotLayer.CELLULITE)
    private val scalp = listOf(AnnotLayer.SCALP_MAP, AnnotLayer.HAIR_PART, AnnotLayer.HAIRLINE)

    @Test
    fun legibleOnAllPhototypes() {
        val colors = AnnotLayer.entries.map { it.name to LayerPalette.argb(it) } + LayerPalette.LINE_TYPES
        val bad = colors.flatMap { (n, c) -> LayerPalette.PHOTOTYPES.mapIndexedNotNull { i, skin ->
            LayerPalette.legibility(c and 0xFFFFFF, skin).takeIf { it < 3.0 }?.let { "$n sobre fototipo ${i + 1}: %.2f".format(it) } } }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun distinguishableWhenShownTogether() {
        fun check(set: List<Int>, names: List<String>): List<String> = set.indices.flatMap { i -> (i + 1 until set.size).mapNotNull { j ->
            LayerPalette.deltaE(set[i] and 0xFFFFFF, set[j] and 0xFFFFFF).takeIf { it < 12.0 }?.let { "${names[i]} / ${names[j]}: %.1f".format(it) } } }
        val bad = listOf(face, body, scalp).flatMap { g -> check(g.map { LayerPalette.argb(it) }, g.map { it.name }) } +
            // tipos de línea: entre sí y frente a las capas del rostro
            check(face.map { LayerPalette.argb(it) } + LayerPalette.LINE_TYPES.map { it.second }, face.map { it.name } + LayerPalette.LINE_TYPES.map { it.first })
                .filter { p -> LayerPalette.LINE_TYPES.any { p.contains(it.first) } }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun everyLayerHasAFamily() {
        AnnotLayer.entries.forEach { LayerPalette.family(it) }
    }
}
