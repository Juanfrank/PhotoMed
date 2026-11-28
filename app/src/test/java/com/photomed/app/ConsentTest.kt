package com.photomed.app

import com.photomed.app.data.Consent
import com.photomed.app.data.ConsentMethod
import com.photomed.app.data.ConsentPurpose
import com.photomed.app.data.ConsentRecord
import com.photomed.app.data.FilePhotoStore
import com.photomed.app.data.PhotoMetadata
import com.photomed.app.data.PhotoRepository
import com.photomed.app.data.Zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConsentTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun repo() = PhotoRepository(File(tmp.root, "private"), FilePhotoStore(File(tmp.root, "Pictures/PhotoMed")),
        openStream = { uri -> File(uri.path!!).inputStream() })

    @Test
    fun recordRevokeAndHistory() {
        val r = repo()
        val exp = r.createExpediente("Ana", "9", "", consent = false)
        assertNull(r.consentOf(exp))
        val rec = ConsentRecord(setOf(ConsentPurpose.CLINICAL, ConsentPurpose.INTIMATE), ConsentMethod.SIGNATURE, 1000L,
            witness = "Dra. X", representative = "Madre")
        r.saveConsent(exp, rec, byteArrayOf(1, 2, 3))
        val back = r.consentOf(exp)!!
        assertEquals(rec.purposes, back.purposes); assertEquals("Madre", back.representative)
        assertTrue(back.hasSignature); assertTrue(File(exp.metaDir, Consent.SIGNATURE).exists())
        assertTrue(r.listExpedientes().first { it.id == exp.id }.consent)
        assertTrue(back.allows(ConsentPurpose.INTIMATE)); assertFalse(back.allows(ConsentPurpose.TEACHING_ID))

        r.saveConsent(exp, back.copy(revokedAt = 2000L))
        assertFalse(r.listExpedientes().first { it.id == exp.id }.consent)
        assertEquals(2, Consent.history(exp.metaDir).size)
        assertEquals("revocado", Consent.conditions(r.consentOf(exp))["Consent"])
    }

    @Test
    fun photoCarriesConsentPurposes() {
        val r = repo()
        val exp = r.createExpediente("Luis", "10", "", consent = false)
        r.saveConsent(exp, ConsentRecord(setOf(ConsentPurpose.CLINICAL, ConsentPurpose.TEACHING_ANON), ConsentMethod.PAPER, 5L))
        val cap = File(tmp.root, "c.jpg").also { it.writeBytes(javaClass.getResourceAsStream("/blank.jpg")!!.readBytes()) }
        val exp2 = r.listExpedientes().first { it.id == exp.id }
        val photo = r.savePhoto(exp2, Zone.FACE_FRONTAL, cap)
        val info = File(photo.uri.path!!).inputStream().use { PhotoMetadata.read(it) }!!
        assertEquals("clinico,docencia_anonima", info.conditions["Consent"])
        assertEquals(Consent.TEXT_VERSION, info.conditions["ConsentVersion"])
    }
}
