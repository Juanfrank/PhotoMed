package com.photomed.app.ui.gallery

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.photomed.app.align.InkStroke
import com.photomed.app.i18n.tr
import com.photomed.app.i18n.trn

/**
 * Qué marcas del modo anotación se ven (visor, Comparar y exportación): anotaciones libres, puntos de inyección y
 * lesiones, para comparar las mismas marcas entre fotos. Se recuerda entre sesiones.
 */
object MarkLayers {
    const val FREE = "libres"; const val INJECTION = InkStroke.INJECTION; const val LESION = InkStroke.LESION
    val ALL = listOf(FREE, INJECTION, LESION)
    private val LABELS = mapOf(FREE to trn("Anotaciones libres"), INJECTION to trn("Puntos de inyección"), LESION to trn("Lesiones"))
    fun label(k: String) = tr(LABELS[k] ?: k)
    private const val PREF = "ink_marks_visible"

    var visible by mutableStateOf(ALL.toSet()); private set

    fun load(context: Context) {
        visible = context.getSharedPreferences("photomed", Context.MODE_PRIVATE).getString(PREF, null)
            ?.split(',')?.filter { it in ALL }?.toSet() ?: ALL.toSet()
    }

    fun set(context: Context, v: Set<String>) {
        visible = v
        context.getSharedPreferences("photomed", Context.MODE_PRIVATE).edit().putString(PREF, v.joinToString(",")).apply()
    }

    /** Tipo de una marca: inyección, lesión o anotación libre (los trazos de goma van con las libres). */
    fun kindOf(s: InkStroke) = when (s.mark) { InkStroke.INJECTION -> INJECTION; InkStroke.LESION -> LESION; else -> FREE }

    fun filter(strokes: List<InkStroke>, v: Set<String> = visible): List<InkStroke> =
        if (v.size == ALL.size) strokes else strokes.filter { kindOf(it) in v }
}
