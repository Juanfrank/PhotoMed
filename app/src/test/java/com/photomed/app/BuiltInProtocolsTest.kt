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
