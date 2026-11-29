package com.photomed.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.photomed.app.data.BuiltInProtocols
import com.photomed.app.data.Protocols
import com.photomed.app.data.Zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BuiltInProtocolsTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun bodyMappingProtocolsAlsoReachExistingInstalls() {
        // instalación anterior: ya sembrada la primera versión, con los siete originales
        ctx.getSharedPreferences("photomed", 0).edit().putBoolean("protocols_builtin_v1", true).commit()
        BuiltInProtocols.seed(ctx)
        val total = Protocols.get(ctx, "predefinido-8")
        assertNotNull(total)
        assertTrue(total!!.steps.map { it.zone }.containsAll(listOf(Zone.BACK, Zone.LEGS, Zone.FEET_PLANTAR)))
        assertEquals(listOf(Zone.LEGS, Zone.GLUTES, Zone.FEET_DORSAL), Protocols.get(ctx, "predefinido-9")!!.steps.map { it.zone })
        // borrado por el usuario: no vuelve
        Protocols.delete(ctx, "predefinido-9"); BuiltInProtocols.seed(ctx)
        assertEquals(null, Protocols.get(ctx, "predefinido-9"))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SkinRecordAndCelluliteTest {
    @org.junit.Rule @JvmField val tmp = org.junit.rules.TemporaryFolder()
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun celluliteProtocolHasRestAndContraction() {
        BuiltInProtocols.seed(ctx)
        val p = Protocols.get(ctx, BuiltInProtocols.CELLULITE_ID)!!
        assertEquals(listOf(Zone.GLUTES, Zone.GLUTES, Zone.LEGS, Zone.LEGS), p.steps.map { it.zone })
        assertTrue(p.steps[1].label!!.contains("contraídos"))
    }

    @Test
    fun skinRecordRoundTripAndSummary() {
        val r = com.photomed.app.data.PhotoRepository(java.io.File(tmp.root, "p"), com.photomed.app.data.FilePhotoStore(java.io.File(tmp.root, "g")))
        val e = r.createExpediente("Ana", "1", "", consent = true)
        assertTrue(r.skinRecord(e).empty)
        r.saveSkinRecord(e, com.photomed.app.data.SkinRecord(phototype = 3, glogau = 2, skinType = "mixta", flags = setOf("embarazo o lactancia")))
        val back = r.skinRecord(e)
        assertEquals(3, back.phototype); assertEquals("Fototipo III · Glogau II · mixta · embarazo o lactancia", back.summary())
    }
}
