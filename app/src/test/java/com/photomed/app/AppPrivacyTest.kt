package com.photomed.app

import androidx.test.core.app.ApplicationProvider
import com.photomed.app.data.Zone
import com.photomed.app.ui.privacy.AppPrivacy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Privacidad: bloqueo solo con bloqueo de pantalla del dispositivo, rebloqueo tras 30 s fuera, miniaturas discretas. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppPrivacyTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun lockNeedsADeviceLockAndRelocksAfterBeingAway() {
        AppPrivacy.load(ctx)
        val shadow = org.robolectric.Shadows.shadowOf(ctx.getSystemService(android.app.KeyguardManager::class.java))
        shadow.setIsDeviceSecure(false)
        assertFalse(AppPrivacy.setLock(ctx, true))
        shadow.setIsDeviceSecure(true)
        assertTrue(AppPrivacy.setLock(ctx, true))
        AppPrivacy.locked = false
        AppPrivacy.onStop(1_000L); AppPrivacy.onStart(1_000L + 10_000L)
        assertFalse("10 s fuera: sigue desbloqueada", AppPrivacy.locked)
        AppPrivacy.onStop(50_000L); AppPrivacy.onStart(50_000L + AppPrivacy.RELOCK_MS + 1)
        assertTrue("más de 30 s fuera: se bloquea", AppPrivacy.locked)
        AppPrivacy.setLock(ctx, false); AppPrivacy.locked = false
    }

    @Test fun intimateZonesAreDiscreetByDefault() {
        AppPrivacy.load(ctx)
        assertTrue(AppPrivacy.secureScreen)
        assertTrue(AppPrivacy.discreet(Zone.BREASTS) && AppPrivacy.discreet(Zone.GLUTES))
        assertFalse(AppPrivacy.discreet(Zone.FACE_FRONTAL))
        AppPrivacy.setDiscreet(ctx, false); assertFalse(AppPrivacy.discreet(Zone.BREASTS)); AppPrivacy.setDiscreet(ctx, true)
    }
}

/** Preparación y pudor por zona (recomendación 16). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrepChecklistTest {
    @Test fun sensitiveZonesAskForModestyAndConsent() {
        val p = com.photomed.app.ui.camera.PrepChecklist
        assertTrue(p.sensitive(Zone.BREASTS) && p.sensitive(Zone.GLUTES) && p.sensitive(Zone.TORSO_FRONT))
        assertFalse(p.sensitive(Zone.FACE_FRONTAL))
        assertTrue(p.items(Zone.BREASTS).any { "bata" in it })
        assertTrue(p.items(Zone.FACE_FRONTAL).any { "maquillaje" in it })
        assertTrue("Glúteos" in p.explanation(Zone.GLUTES))
        assertTrue(p.shouldShow("e:z")); p.markShown("e:z"); assertFalse(p.shouldShow("e:z"))
    }
}
