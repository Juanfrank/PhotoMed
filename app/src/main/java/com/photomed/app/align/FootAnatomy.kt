package com.photomed.app.align

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Esqueleto del pie (vista dorsal) construido con la anatomía, no entrenado: no hay un modelo abierto de puntos
 * de los dedos del pie como el de la mano, así que se parte de las longitudes medias de cada hueso y se ajusta al
 * contorno de cada pie.
 *
 * - **Huesos**: longitudes medias (entre centros articulares, mm; media de hombres y mujeres) de Patil et al.,
 *   «Radiological Biometric Study of Metatarsals and Phalanges», J Clin Diagn Res 2017;11(9):AC05–AC09
 *   (radiografías AP de 60 adultos sanos). El dedo gordo no tiene falange media.
 * - **Partes blandas y disposición** (aproximadas, no de ese estudio): pulpejo más allá de la falange distal,
 *   ancho del antepié a la altura de las cabezas metatarsianas, retroceso de cada cabeza respecto de la del 2.º
 *   (parábola metatarsal: la 2.ª es la más distal, la 5.ª la más proximal), posición de cada cabeza a lo ancho y
 *   abanico de los metatarsianos (divergen hacia los dedos).
 *
 * Ajuste ([fit]): la escala (mm → unidades de la foto) sale del ancho del antepié medido en el contorno; las cabezas
 * se colocan en la fila más ancha (la «bola» del pie); cada dedo va de su cabeza a su punta detectada (o, si no se
 * detectó, a la que da su longitud anatómica), y sus articulaciones se reparten por las longitudes de sus falanges.
 */
object FootAnatomy {
    /** Metatarsianos 1.º–5.º (mm). */
    val METATARSAL = floatArrayOf(53.3f, 65.0f, 63.4f, 63.7f, 61.3f)
    /** Falanges proximales (mm). */
    val PROXIMAL = floatArrayOf(26.9f, 25.3f, 23.6f, 21.9f, 20.3f)
    /** Falanges medias (mm); el dedo gordo no tiene. */
    val MIDDLE = floatArrayOf(0f, 10.2f, 8.6f, 6.7f, 5.5f)
    /** Falanges distales (mm). */
    val DISTAL = floatArrayOf(21.7f, 6.9f, 6.3f, 5.5f, 4.8f)
    /** Pulpejo más allá de la falange distal (mm, aprox.). */
    const val PAD = 4f
    /** Ancho del antepié a la altura de las cabezas metatarsianas (mm, adulto, aprox.). */
    const val BALL = 95f
    /** Retroceso de cada cabeza metatarsiana respecto de la del 2.º (mm, aprox.). */
    val HEAD_BACK = floatArrayOf(3f, 0f, 3f, 8f, 15f)
    /** Posición de cada cabeza a lo ancho del antepié, desde el borde del dedo gordo (fracción, aprox.). */
    val HEAD_ACROSS = floatArrayOf(0.13f, 0.36f, 0.55f, 0.73f, 0.9f)
    /** Abanico de cada metatarsiano respecto del eje del pie (°; + hacia el 5.º, aprox.). */
    val FAN = floatArrayOf(-8f, -3f, 0f, 3f, 8f)

    /** Largo del dedo de la articulación metatarsofalángica a la punta (mm). */
    fun toeLength(i: Int) = PROXIMAL[i] + MIDDLE[i] + DISTAL[i] + PAD

    /** Fracciones (de la MTF a la punta) de las articulaciones interfalángicas del dedo [i]: una en el gordo, dos en los demás. */
    fun jointFractions(i: Int): List<Float> {
        val l = toeLength(i)
        return if (i == 0) listOf(PROXIMAL[0] / l) else listOf(PROXIMAL[i] / l, (PROXIMAL[i] + MIDDLE[i]) / l)
    }

    /** Un pie ajustado: por dedo (del gordo al 5.º) la base del metatarsiano, la cabeza (MTF), las interfalángicas y la punta. */
    class Fit(val bases: List<Pt>, val heads: List<Pt>, val joints: List<List<Pt>>, val tips: List<Pt>,
              /** Puntas que no se detectaron (se pusieron por la longitud anatómica). */
              val estimatedTips: BooleanArray,
              /** Unidades de la foto por milímetro (de la escala del antepié). */
              val unitsPerMm: Float)

    /**
     * Ajusta el esqueleto a un pie: [axisFrom] → [axisTo] el eje (del mediopié a la punta), [ballAlong] la posición a
     * lo largo del eje (desde la punta, negativa hacia el talón) de la fila más ancha, [ballMin]/[ballMax] sus bordes de
     * través, [bigAtMin] si el dedo gordo está del lado de [ballMin], y [tips] las puntas detectadas (cualquier número;
     * se asigna a cada dedo la más cercana a su recorrido, sin repetir).
     */
    fun fit(axisFrom: Pt, axisTo: Pt, ballAlong: Float, ballMin: Float, ballMax: Float, bigAtMin: Boolean, tips: List<Pt>): Fit? {
        val len = hypot(axisTo.x - axisFrom.x, axisTo.y - axisFrom.y); if (len < 1e-4f) return null
        val ux = (axisTo.x - axisFrom.x) / len; val uy = (axisTo.y - axisFrom.y) / len
        val vx = -uy; val vy = ux
        fun at(a: Float, b: Float) = Pt(axisTo.x + ux * a + vx * b, axisTo.y + uy * a + vy * b)
        fun along(p: Pt) = (p.x - axisTo.x) * ux + (p.y - axisTo.y) * uy
        fun across(p: Pt) = (p.x - axisTo.x) * vx + (p.y - axisTo.y) * vy
        val width = ballMax - ballMin; if (width <= 0f) return null
        val k = width / BALL
        val meanBack = HEAD_BACK.average().toFloat()
        val heads = (0 until 5).map { i ->
            val ac = if (bigAtMin) ballMin + HEAD_ACROSS[i] * width else ballMax - HEAD_ACROSS[i] * width
            at(ballAlong + (meanBack - HEAD_BACK[i]) * k, ac)
        }
        // puntas: la detectada más cercana a la prevista por la anatomía (si está a menos de medio dedo), sin repetir
        val predicted = (0 until 5).map { i -> at(along(heads[i]) + toeLength(i) * k, across(heads[i])) }
        val free = tips.toMutableList(); val est = BooleanArray(5)
        val tipsOut = (0 until 5).sortedBy { i -> free.minOfOrNull { hypot(it.x - predicted[i].x, it.y - predicted[i].y) } ?: Float.MAX_VALUE }
            .associateWith { i ->
                val best = free.minByOrNull { hypot(it.x - predicted[i].x, it.y - predicted[i].y) }
                if (best != null && hypot(best.x - predicted[i].x, best.y - predicted[i].y) < 0.5f * toeLength(i) * k
                    && along(best) > along(heads[i])) { free.remove(best); best } else { est[i] = true; predicted[i] }
            }.toSortedMap().values.toList()
        val joints = (0 until 5).map { i -> val h = heads[i]; val t = tipsOut[i]
            jointFractions(i).map { f -> Pt(h.x + (t.x - h.x) * f, h.y + (t.y - h.y) * f) } }
        val sgn = if (bigAtMin) 1f else -1f
        val bases = (0 until 5).map { i ->
            // el metatarsiano va de la cabeza hacia el talón, abierto en abanico (los del borde, más)
            val a = Math.toRadians((sgn * FAN[i]).toDouble()); val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
            val dx = ux * ca + vx * sa; val dy = uy * ca + vy * sa
            Pt(heads[i].x - dx * METATARSAL[i] * k, heads[i].y - dy * METATARSAL[i] * k)
        }
        return Fit(bases, heads, joints, tipsOut, est, k)
    }
}
