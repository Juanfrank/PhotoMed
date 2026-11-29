package com.photomed.app.align

import com.photomed.app.BuildConfig

/**
 * Uso previsto (panel de expertos, recomendación 36; ver docs/USO_PREVISTO.md). PhotoMed se publica como herramienta
 * de documentación fotográfica: toma, ordena, compara y mide la imagen, pero no valora la piel ni detecta lesiones.
 * Lo que interpretaría (grados de arrugas y de alopecia, escalas clínicas, «tipo probable» de ojeras, profundidad
 * estimada por sombreado, hallazgos de la piel) queda en un módulo apagado en la compilación
 * (`CLINICAL_INTERPRETATION`), sin borrarlo, por si algún día se sigue la vía de software médico.
 */
object IntendedUse {
    /** Módulo de interpretación clínica: apagado en esta vía. Variable solo para las pruebas. */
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
