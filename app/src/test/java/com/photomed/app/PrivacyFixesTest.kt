package com.photomed.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.photomed.app.align.BodyPoints
import com.photomed.app.align.Deidentify
import com.photomed.app.align.InkStroke
import com.photomed.app.align.Pt
import com.photomed.app.align.TorsoMarks
import com.photomed.app.data.GuideType
import com.photomed.app.data.Zone
import com.photomed.app.ui.camera.PatientVoice
import com.photomed.app.ui.gallery.MarkLayers
import com.photomed.app.ui.privacy.AppPrivacy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivacyFixesTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun eyeBandIsOnTheEyesInPixels() {
        // el detector da fracciones del ancho: ojos a 0,35 y 0,65 del ancho, a 0,4 de alto (en anchos)
        val eye = { pre: String, cx: Float -> (0 until 8).associate { i -> val a = i * Math.PI / 4
            "$pre$i" to Pt(cx + 0.05f * Math.cos(a).toFloat(), 0.4f + 0.015f * Math.sin(a).toFloat()) } }
        val band = Deidentify.eyeBandPx(eye("eye_r_", 0.35f) + eye("eye_l_", 0.65f), 1000)!!
        val cx = band.map { it.x }.average(); val cy = band.map { it.y }.average()
        assertEquals(500.0, cx, 5.0); assertEquals(400.0, cy, 5.0)
        assertTrue(band.maxOf { it.x } - band.minOf { it.x } > 350f)
    }

    @Test
    fun intimateZonesIncludeTorsoAndThighs() {
        listOf(Zone.BREASTS, Zone.GLUTES, Zone.TORSO_FRONT, Zone.TORSO_SIDE, Zone.TORSO_SIDE_L, Zone.LEGS).forEach { assertTrue(it.name, it in AppPrivacy.INTIMATE) }
        assertFalse(Zone.FACE_FRONTAL in AppPrivacy.INTIMATE); assertFalse(Zone.HANDS_DORSAL in AppPrivacy.INTIMATE)
    }

    @Test
    fun nipplesOnlyOnTheBreastsShot() {
        assertTrue(TorsoMarks.NIPPLE_A in BodyPoints.keysFor(GuideType.BREASTS))
        assertFalse(TorsoMarks.NIPPLE_A in BodyPoints.keysFor(GuideType.TORSO_FRONT))
        assertTrue(TorsoMarks.NAVEL in BodyPoints.keysFor(GuideType.TORSO_FRONT))
    }

    @Test
    fun marksCanBeShownByKind() {
        fun st(mark: String?) = InkStroke(0, 0.01f, listOf(Pt(0.5f, 0.5f)), kind = InkStroke.SYMBOL, shape = "dot", mark = mark)
        val all = listOf(st(null), st(InkStroke.INJECTION), st(InkStroke.LESION))
        assertEquals(3, MarkLayers.filter(all, MarkLayers.ALL.toSet()).size)
        assertEquals(listOf(InkStroke.LESION), MarkLayers.filter(all, setOf(MarkLayers.LESION)).map { it.mark })
        MarkLayers.set(ctx, setOf(MarkLayers.INJECTION)); MarkLayers.load(ctx)
        assertEquals(setOf(MarkLayers.INJECTION), MarkLayers.visible)
        MarkLayers.set(ctx, MarkLayers.ALL.toSet())
    }

    @Test
    fun voiceFollowsTheAppLanguage() {
        val p = ctx.getSharedPreferences("photomed", Context.MODE_PRIVATE)
        p.edit().putString(com.photomed.app.i18n.AppLanguage.PREF, "EN").commit()
        assertEquals("en", PatientVoice.appLocale(ctx).language)
        p.edit().putString(com.photomed.app.i18n.AppLanguage.PREF, "ES").commit()
        assertEquals("es", PatientVoice.appLocale(ctx).language)
        p.edit().remove(com.photomed.app.i18n.AppLanguage.PREF).commit()
    }
}
