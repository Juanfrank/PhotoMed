package com.photomed.app.align

import com.photomed.app.BuildConfig

/**
 * Uso previsto (ver docs/USO_PREVISTO.md). Lo que interpreta la imagen (grados de arrugas y de alopecia, escalas
 * calculadas, «tipo probable» de ojeras, profundidad estimada por sombreado, hallazgos de la piel) está en un módulo
 * con interruptor de compilación (`CLINICAL_INTERPRETATION`). Encendido desde 2.77, siempre con el aviso de
 * resultado orientativo (`InterpretationNotice`, términos y pie de los informes).
 */
object IntendedUse {
    /** Módulo de interpretación clínica (orientativo). Variable solo para las pruebas. */
    @Volatile var interpretation: Boolean = BuildConfig.CLINICAL_INTERPRETATION

    /** Capas que solo existen con interpretación (detección de hallazgos de la piel). */
    val INTERPRETIVE_LAYERS = setOf(AnnotLayer.SPOTS, AnnotLayer.SPIDER_VEINS, AnnotLayer.VARICES, AnnotLayer.CELLULITE)

    /**
     * Medidas sin interpretación: se quitan el grado, el «tipo»/escala clínica y la profundidad estimada por sombreado
     * (la del relieve capturado se conserva: es una medida de la superficie). Quedan longitudes, anchos, áreas,
     * distancias, ángulos y color de la imagen.
     */
    fun metrics(m: LineMetrics?): LineMetrics? = if (m == null || interpretation) m else m.copy(
        grade = null, type = null,
        depthMm = m.depthMm.takeIf { m.depthSource == "relieve" },
    )

    fun lines(l: List<AnnotLine>): List<AnnotLine> = if (interpretation) l
        else l.filter { it.layer !in INTERPRETIVE_LAYERS }.map { a -> a.metrics?.let { a.copy(metrics = metrics(it)) } ?: a }
}
