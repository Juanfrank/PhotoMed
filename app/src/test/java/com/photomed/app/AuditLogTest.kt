package com.photomed.app

import com.photomed.app.data.AuditLog
import com.photomed.app.data.FilePhotoStore
import com.photomed.app.data.PhotoRepository
import com.photomed.app.data.Zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class AuditLogTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun chainDetectsTampering() {
        val d = tmp.newFolder("exp")
        AuditLog.append(d, "a", "x", mapOf("k" to "1"), at = 1)
        AuditLog.append(d, "b", "y", at = 2)
        AuditLog.append(d, "c", "z", at = 3)
        assertNull(AuditLog.verify(d))
        val f = File(d, AuditLog.FILE)
        val lines = f.readLines()
        f.writeText(lines[0].replace("\"1\"", "\"2\"") + "\n" + lines.drop(1).joinToString("\n") + "\n")
        assertEquals(0, AuditLog.verify(d))
        f.writeText(lines[0] + "\n" + lines[2] + "\n")
        assertEquals(1, AuditLog.verify(d))
    }

    @Test
    fun repositoryRecordsPhotoHashDateCorrectionAndDelete() {
        val gallery = File(tmp.root, "Pictures/PhotoMed")
        val r = PhotoRepository(File(tmp.root, "private"), FilePhotoStore(gallery), openStream = { uri -> File(uri.path!!).inputStream() })
        val exp = r.createExpediente("Ana", "5", "", consent = true)
        val cap = File(tmp.root, "c.jpg").also { it.writeBytes(javaClass.getResourceAsStream("/blank.jpg")!!.readBytes()) }
        val ph = r.savePhoto(exp, Zone.FACE_FRONTAL, cap, takenAt = 1_700_000_000_000L)
        var es = AuditLog.entries(exp.metaDir)
        val saved = AuditLog.recordedHash(es, ph.displayName)
        assertEquals(AuditLog.sha256(File(ph.uri.path!!)), saved)
        val moved = r.setCaptureDate(exp, ph, 1_690_000_000_000L)
        es = AuditLog.entries(exp.metaDir)
        assertEquals(1_700_000_000_000L, AuditLog.originalDate(es, moved.displayName))
        assertNotNull(AuditLog.recordedHash(es, moved.displayName))
        r.deletePhotos(listOf(moved))
        es = AuditLog.entries(exp.metaDir)
        assertTrue(es.any { it.action == AuditLog.PHOTO_DELETED && it.target == moved.displayName })
        assertEquals(listOf(AuditLog.RECORD_CREATED, AuditLog.PHOTO_SAVED, AuditLog.DATE_CORRECTED, AuditLog.PHOTO_DELETED), es.map { it.action })
        assertNull(AuditLog.verify(exp.metaDir))
    }
}
