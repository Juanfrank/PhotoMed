package com.photomed.app

import com.photomed.app.align.FootAnatomy
import com.photomed.app.align.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Esqueleto del pie construido con la anatomía (longitudes medias de los huesos) y ajustado al antepié. */
class FootAnatomyTest {
    // pie recto, dedos hacia abajo (eje del mediopié a la punta), antepié de 95 unidades de ancho → 1 unidad = 1 mm
    private val from = Pt(0f, 0f); private val tip = Pt(0f, 100f)

    @Test fun boneProportionsAndScale() {
        // el gordo, el más largo y con una sola interfalángica; los demás, dos
        assertTrue((1..4).all { FootAnatomy.toeLength(0) > FootAnatomy.toeLength(it) })
        assertEquals(1, FootAnatomy.jointFractions(0).size); assertEquals(2, FootAnatomy.jointFractions(3).size)
        val f = FootAnatomy.fit(from, tip, -50f, -47.5f, 47.5f, bigAtMin = true, tips = emptyList())!!
        assertEquals(1f, f.unitsPerMm, 1e-4f)
        assertTrue(f.estimatedTips.all { it })
        // sin puntas detectadas: cada dedo mide lo que da la anatomía
        for (i in 0 until 5) assertEquals(FootAnatomy.toeLength(i), hypot(f.tips[i].x - f.heads[i].x, f.tips[i].y - f.heads[i].y), 0.01f)
        // la 2.ª cabeza metatarsiana es la más distal y la 5.ª la más proximal (parábola metatarsal)
        assertEquals(1, f.heads.indices.maxBy { f.heads[it].y }); assertEquals(4, f.heads.indices.minBy { f.heads[it].y })
        // el gordo del lado pedido, y los metatarsianos con su longitud media
        // con el eje hacia abajo, «través» crece hacia la izquierda de la imagen: el lado mínimo es la derecha
        assertTrue(f.heads[0].x > f.heads[4].x)
        for (i in 0 until 5) assertEquals(FootAnatomy.METATARSAL[i], hypot(f.heads[i].x - f.bases[i].x, f.heads[i].y - f.bases[i].y), 0.01f)
    }

    @Test fun detectedTipsGoToTheirToe() {
        val f0 = FootAnatomy.fit(from, tip, -50f, -47.5f, 47.5f, bigAtMin = false, tips = emptyList())!!
        // dos puntas detectadas (algo desplazadas): la del 3.º y la del gordo; el resto, estimadas
        val t3 = Pt(f0.tips[2].x + 2f, f0.tips[2].y - 3f); val t1 = Pt(f0.tips[0].x - 1f, f0.tips[0].y + 2f)
        val f = FootAnatomy.fit(from, tip, -50f, -47.5f, 47.5f, bigAtMin = false, tips = listOf(t3, t1))!!
        assertEquals(t1, f.tips[0]); assertEquals(t3, f.tips[2])
        assertFalse(f.estimatedTips[0]); assertFalse(f.estimatedTips[2]); assertTrue(f.estimatedTips[1])
        // las interfalángicas, sobre el segmento cabeza → punta detectada
        val j = f.joints[2][0]; val h = f.heads[2]
        val cross = (t3.x - h.x) * (j.y - h.y) - (t3.y - h.y) * (j.x - h.x)
        assertEquals(0f, cross, 1e-3f)
        // una punta lejos de cualquier dedo no se usa
        val far = FootAnatomy.fit(from, tip, -50f, -47.5f, 47.5f, bigAtMin = false, tips = listOf(Pt(300f, 300f)))!!
        assertTrue(far.estimatedTips.all { it })
    }
}
