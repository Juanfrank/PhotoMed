package com.photomed.app.align

import android.content.Context
import com.photomed.app.i18n.tr

/**
 * Calidad de la detección según las revisiones del usuario: en cada foto con trazos confirmados, lo que el análisis
 * propuso y se conservó (acierto), lo que se volvió a trazar (acierto con otra forma), lo eliminado como falso positivo
 * y lo añadido a mano (lo que el análisis no encontró). Son anotaciones de un profesional sobre sus propias fotos:
 * sirven para medir la app con datos reales y para sugerir la sensibilidad.
 *
 * Limitación: confirmar sin revisar cuenta todo como acierto.
 */
object CorrectionStats {
    /** Capas que se cuentan (arrugas, surcos, ojeras y bolsas). */
    val LAYERS = LineMemory.LAYERS + setOf(AnnotLayer.INFRAORBITAL, AnnotLayer.PERIORAL, AnnotLayer.DARK_CIRCLES, AnnotLayer.EYE_BAGS)

    class Row(val layer: AnnotLayer, var kept: Int = 0, var edited: Int = 0, var removed: Int = 0, var added: Int = 0) {
        val proposed get() = kept + edited + removed
        /** De lo propuesto por el análisis, lo que el usuario conservó (tal cual o redibujado). */
        val precision: Float? get() = proposed.takeIf { it > 0 }?.let { (kept + edited).toFloat() / it }
        /** De lo que había (conservado + añadido a mano), lo que encontró el análisis. */
        val recall: Float? get() = (kept + edited + added).takeIf { it > 0 }?.let { (kept + edited).toFloat() / it }
    }

    class Summary(val photos: Int, val rows: List<Row>) {
        val total: Row get() = Row(AnnotLayer.FOLDS, rows.sumOf { it.kept }, rows.sumOf { it.edited }, rows.sumOf { it.removed }, rows.sumOf { it.added })
        /** Sensibilidad sugerida (con al menos [MIN_LINES] líneas revisadas); null = la actual va bien o faltan datos. */
        fun suggestion(): WrinkleTuning.Level? {
            val t = total; if (t.kept + t.edited + t.removed + t.added < MIN_LINES) return null
            val p = t.precision ?: return null; val r = t.recall ?: return null
            return when {
                p < 0.6f && r >= 0.6f -> WrinkleTuning.Level.CONSERVATIVE
                r < 0.6f && p >= 0.75f -> WrinkleTuning.Level.EXHAUSTIVE
                else -> null
            }
        }
    }

    const val MIN_LINES = 20

    fun of(sets: List<TraceSet>): Summary {
        val rows = LinkedHashMap<AnnotLayer, Row>()
        fun row(l: AnnotLayer) = rows.getOrPut(l) { Row(l) }
        var photos = 0
        for (s in sets) {
            val ts = s.traces.filter { it.layer in LAYERS }; val rm = s.removed.filter { it.layer in LAYERS }
            if (ts.isEmpty() && rm.isEmpty()) continue
            photos++
            for (t in ts) when {
                t.origin == "añadido" -> row(t.layer).added++
                t.origin == "editado" && (t.previous?.origin ?: "auto") == "auto" -> row(t.layer).edited++
                t.origin == "editado" -> row(t.layer).added++
                else -> row(t.layer).kept++
            }
            for (t in rm) if (t.origin == "auto" || (t.origin == "editado" && t.previous?.origin == "auto")) row(t.layer).removed++
        }
        return Summary(photos, rows.values.sortedBy { it.layer.ordinal })
    }

    fun collect(context: Context): Summary = of(ConfirmedTraces.all(context))

    /** Tabla para exportar (CSV con punto y coma): una fila por capa y el total. */
    fun csv(s: Summary): String = buildString {
        append(tr("capa;conservadas;redibujadas;eliminadas;añadidas;acierto %;encontradas %")).append('\n')
        fun pct(v: Float?) = v?.let { "%.0f".format(java.util.Locale.US, it * 100) }.orEmpty()
        fun line(name: String, r: Row) = append(listOf(name, r.kept, r.edited, r.removed, r.added, pct(r.precision), pct(r.recall)).joinToString(";")).append('\n')
        s.rows.forEach { line(it.layer.label, it) }
        line(tr("Total"), s.total)
    }
}
