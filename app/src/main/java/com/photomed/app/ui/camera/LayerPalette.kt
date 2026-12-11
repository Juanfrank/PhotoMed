package com.photomed.app.ui.camera

import com.photomed.app.align.AnnotLayer
import com.photomed.app.i18n.tr
import com.photomed.app.i18n.trn
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Paleta semántica de las capas (panel de expertos, recomendación 28): cada familia de significado con su gama
 * (estructura en fríos, arrugas y surcos en cálidos, volumen en malvas, hallazgos de la piel aparte), con tonos
 * claros sobre un halo oscuro ([HALO_ALPHA]) para que se lean igual sobre piel muy clara y muy oscura. Validada
 * (ver PaletteTest) con contraste ≥ 3:1 sobre los fototipos I–VI de Fitzpatrick y ΔE*ab ≥ 12 entre los colores
 * que se ven a la vez.
 */
object LayerPalette {
    enum class Family(private val es: String) {
        STRUCTURE(trn("Estructura")), LINES(trn("Arrugas y surcos")), VOLUME(trn("Volumen y ojeras")),
        HAIR(trn("Cabello")), BODY(trn("Cuerpo")), FINDINGS(trn("Hallazgos de la piel"));
        val label: String get() = tr(es)
    }

    /** Opacidad del halo oscuro bajo cada trazo. */
    const val HALO_ALPHA = 0.6f

    fun family(l: AnnotLayer): Family = when (l) {
        AnnotLayer.CONTOUR, AnnotLayer.EYES, AnnotLayer.NOSE, AnnotLayer.LIPS, AnnotLayer.JAWLINE, AnnotLayer.PLANES -> Family.STRUCTURE
        AnnotLayer.FOLDS, AnnotLayer.FOREHEAD, AnnotLayer.GLABELLA, AnnotLayer.CROWS_FEET, AnnotLayer.INFRAORBITAL, AnnotLayer.PERIORAL -> Family.LINES
        AnnotLayer.DARK_CIRCLES, AnnotLayer.EYE_BAGS, AnnotLayer.PAPADA -> Family.VOLUME
        AnnotLayer.HAIRLINE, AnnotLayer.SCALP_MAP, AnnotLayer.HAIR_PART -> Family.HAIR
        AnnotLayer.BODY_AXES, AnnotLayer.FINGERS, AnnotLayer.NAILS, AnnotLayer.BODY_POINTS, AnnotLayer.CALIBRATION -> Family.BODY
        AnnotLayer.SPOTS, AnnotLayer.SPIDER_VEINS, AnnotLayer.VARICES, AnnotLayer.CELLULITE -> Family.FINDINGS
    }

    fun argb(l: AnnotLayer): Int = (when (l) {
        // estructura: fríos y neutros
        AnnotLayer.CONTOUR -> 0xFF7CF5E4; AnnotLayer.EYES -> 0xFF80D8FF; AnnotLayer.NOSE -> 0xFFD1C4E9
        AnnotLayer.LIPS -> 0xFFF8BBD0; AnnotLayer.JAWLINE -> 0xFFE0F7FA; AnnotLayer.PLANES -> 0xFFB9F6CA
        // arrugas y surcos: amarillos y anaranjados
        AnnotLayer.FOREHEAD -> 0xFFFFF176; AnnotLayer.CROWS_FEET -> 0xFFFFCC80; AnnotLayer.GLABELLA -> 0xFFFFAB91
        AnnotLayer.FOLDS -> 0xFFFFAB40; AnnotLayer.INFRAORBITAL -> 0xFFFFF8E1; AnnotLayer.PERIORAL -> 0xFFFFC1B3
        // volumen: malvas y rosas
        AnnotLayer.DARK_CIRCLES -> 0xFFE0B0E0; AnnotLayer.EYE_BAGS -> 0xFFF48FFF; AnnotLayer.PAPADA -> 0xFFF48FB1
        // cabello
        AnnotLayer.HAIRLINE -> 0xFFFFD54F; AnnotLayer.SCALP_MAP -> 0xFFFF9E80; AnnotLayer.HAIR_PART -> 0xFF80D8FF
        // cuerpo
        AnnotLayer.CALIBRATION -> 0xFFFFD180; AnnotLayer.BODY_AXES -> 0xFFFFFFFF; AnnotLayer.FINGERS -> 0xFF80DEEA; AnnotLayer.NAILS -> 0xFFFFEB3B; AnnotLayer.BODY_POINTS -> 0xFFF48FFF
        // hallazgos: verdes y un rojo suave (no de alarma)
        AnnotLayer.SPOTS -> 0xFFB2FF59; AnnotLayer.SPIDER_VEINS -> 0xFFFF8F86; AnnotLayer.VARICES -> 0xFF82B1FF; AnnotLayer.CELLULITE -> 0xFF69F0AE
    }).toInt()

    /** Color propio de cada tipo de línea medida (prefijo del nombre), dentro de la gama de su familia. */
    val LINE_TYPES: List<Pair<String, Int>> = listOf(
        "Nasogeniano" to 0xFFF0A060, "Marioneta" to 0xFFF090D0, "Valle lagrimal" to 0xFFE0A0F0, "Frente" to 0xFFF0E040,
        "Ceño, raíz" to 0xFFE0B040, "Ceño" to 0xFFF0A0A0, "Pata de gallo" to 0xFF70C070, "Ojera" to 0xFFC0A0E0,
        "Labio inferior" to 0xFFD0B0C0, "Ceja" to 0xFF50D0E0,
    ).map { (k, v) -> k to v.toInt() }

    fun lineArgb(name: String): Int? = LINE_TYPES.firstOrNull { name.startsWith(it.first) }?.second

    /** Tonos de piel representativos de los fototipos I–VI (sRGB). */
    val PHOTOTYPES = listOf(0xF4E0D2, 0xE8C4AA, 0xD1A380, 0xAF7955, 0x7C5034, 0x4A2F21)

    private fun lin(c: Int): Double { val v = c / 255.0; return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) }
    private fun rgb(c: Int) = Triple((c shr 16) and 255, (c shr 8) and 255, c and 255)
    fun luminance(c: Int): Double { val (r, g, b) = rgb(c); return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b) }
    fun contrast(a: Int, b: Int): Double { val (x, y) = listOf(luminance(a), luminance(b)).sortedDescending(); return (x + 0.05) / (y + 0.05) }

    /** Contraste con el que se lee el trazo sobre la piel [skin]: con la piel o con su halo, el mayor. */
    fun legibility(color: Int, skin: Int): Double {
        val (r, g, b) = rgb(skin); val k = 1 - HALO_ALPHA
        val halo = ((r * k).toInt() shl 16) or ((g * k).toInt() shl 8) or (b * k).toInt()
        return maxOf(contrast(color, skin), contrast(color, halo))
    }

    fun lab(c: Int): DoubleArray {
        val (r0, g0, b0) = rgb(c); val r = lin(r0); val g = lin(g0); val b = lin(b0)
        val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047; val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
        val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
        fun f(t: Double) = if (t > 0.008856) t.pow(1.0 / 3) else 7.787 * t + 16.0 / 116
        return doubleArrayOf(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
    }

    fun deltaE(a: Int, b: Int): Double { val p = lab(a); val q = lab(b); return sqrt((p[0] - q[0]).pow(2) + (p[1] - q[1]).pow(2) + (p[2] - q[2]).pow(2)) }
}
