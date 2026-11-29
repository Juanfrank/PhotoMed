package com.photomed.app.ui.expediente

import com.photomed.app.data.Treatment
import com.photomed.app.i18n.tr

/**
 * Puntos de inyección y su recuento por zona, para el informe (recomendación 34). Los puntos se marcan sobre la foto en
 * el modo anotación (herramienta «Punto de inyección») y [com.photomed.app.data.MarkSync] los lleva al tratamiento.
 */
fun injectionSummary(t: Treatment): String =
    t.points.groupBy { it.zone }.entries.joinToString("; ") { (z, ps) -> "${z.label}: " + tr("%1\$d puntos", ps.size) +
        ps.mapNotNull { it.dose.takeIf { d -> d.isNotBlank() } }.takeIf { it.isNotEmpty() }?.let { " (${it.joinToString(", ")})" }.orEmpty() }
