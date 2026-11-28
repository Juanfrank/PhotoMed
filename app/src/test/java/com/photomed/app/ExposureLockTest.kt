package com.photomed.app

import android.hardware.camera2.CaptureRequest
import com.photomed.app.data.Protocol
import com.photomed.app.data.ProtocolJson
import com.photomed.app.data.ProtocolStep
import com.photomed.app.data.WhiteBalance
import com.photomed.app.data.Zone
import com.photomed.app.ui.camera.ExposureLock
import com.photomed.app.ui.compare.captureConditionsWarning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExposureLockTest {
    @Test
    fun optionsLockAndFixedWhiteBalance() {
        assertTrue(ExposureLock.options(false, WhiteBalance.AUTO).isEmpty())
        val locked = ExposureLock.options(true, WhiteBalance.AUTO)
        assertEquals(true, locked[CaptureRequest.CONTROL_AE_LOCK]); assertEquals(true, locked[CaptureRequest.CONTROL_AWB_LOCK])
        assertNull(locked[CaptureRequest.CONTROL_AWB_MODE])
        val fixed = ExposureLock.options(false, WhiteBalance.DAYLIGHT)
        assertEquals(CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT, fixed[CaptureRequest.CONTROL_AWB_MODE])
        assertNull(fixed[CaptureRequest.CONTROL_AE_LOCK])
    }

    @Test
    fun protocolKeepsWhiteBalance() {
        val p = Protocol(name = "Control", steps = listOf(ProtocolStep(zone = Zone.FACE_FRONTAL)), whiteBalance = WhiteBalance.FLUORESCENT)
        assertEquals(WhiteBalance.FLUORESCENT, ProtocolJson.read(ProtocolJson.write(p)).whiteBalance)
        val auto = p.copy(whiteBalance = WhiteBalance.AUTO)
        assertTrue("whiteBalance" !in ProtocolJson.write(auto))
        assertEquals(WhiteBalance.AUTO, ProtocolJson.read(ProtocolJson.write(auto)).whiteBalance)
    }

    @Test
    fun compareWarnsOnWhiteBalanceChange() {
        val w = captureConditionsWarning(mapOf("WhiteBalanceMode" to "auto"), mapOf("WhiteBalanceMode" to "luz_dia"))
        assertTrue(w!!.contains("balance de blancos"))
        assertNull(captureConditionsWarning(mapOf("WhiteBalanceMode" to "auto"), mapOf("WhiteBalanceMode" to "auto")))
    }
}
