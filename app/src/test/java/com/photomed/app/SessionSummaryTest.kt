package com.photomed.app

import com.photomed.app.data.Protocol
import com.photomed.app.data.ProtocolStep
import com.photomed.app.data.Zone
import com.photomed.app.ui.camera.SessionSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionSummaryTest {
    @Test
    fun protocolRowsCountMissingAndBelowThreshold() {
        val p = Protocol(name = "Toxina", steps = listOf(ProtocolStep(zone = Zone.FACE_FRONTAL, count = 2),
            ProtocolStep(zone = Zone.FOREHEAD), ProtocolStep(zone = Zone.FACE_FRONTAL)))
        val exp = SessionSummary.expected(p, emptyList())
        assertEquals(listOf(Zone.FACE_FRONTAL to 3, Zone.FOREHEAD to 1), exp)
        val rows = SessionSummary.rows(exp, listOf(Zone.FACE_FRONTAL to "MATCH", Zone.FACE_FRONTAL to "CLOSE", Zone.NECK to null))
        val front = rows.first { it.zone == Zone.FACE_FRONTAL }
        assertEquals(2, front.taken); assertEquals(1, front.missing); assertEquals(1, front.belowThreshold)
        val fh = rows.first { it.zone == Zone.FOREHEAD }
        assertEquals(0, fh.taken); assertEquals(1, fh.missing)
        val extra = rows.last()
        assertEquals(Zone.NECK, extra.zone); assertEquals(0, extra.expected); assertEquals(0, extra.belowThreshold)
    }

    @Test
    fun sequenceExpectsOneEach() {
        assertEquals(listOf(Zone.LEGS to 1, Zone.BACK to 1), SessionSummary.expected(null, listOf(Zone.LEGS, Zone.BACK, Zone.LEGS)))
    }
}
